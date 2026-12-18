package com.sizeshift;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldEvents;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server side of the custom mining system: progress, cracks, and the actual breaking/chiseling. */
public final class MiningServer {
	private MiningServer() {
	}

	private static final class State {
		String key = null;
		float progress = 0.0f;
		int cooldown = 0;
		int lastStage = -1;
	}

	private static final Map<UUID, State> STATES = new HashMap<>();

	public static void handle(ServerPlayerEntity player, MiningPayload p) {
		State st = STATES.computeIfAbsent(player.getUuid(), k -> new State());
		if (p.kind() == MiningPayload.STOP) {
			stop(player, st);
			return;
		}
		if (player.isSpectator() || !player.getAbilities().allowModifyWorld) {
			return;
		}

		ServerWorld world = player.getServerWorld();
		Vec3d hit = new Vec3d(p.hx(), p.hy(), p.hz());
		MiningLogic.Target t = null;

		if (p.kind() == MiningPayload.BLOCK) {
			BlockPos pos = p.pos();
			if (player.canInteractWithBlockAt(pos, 1.0)) {
				t = MiningLogic.compute(world, player, pos, null, hit);
			}
		} else if (p.kind() == MiningPayload.ENTITY) {
			Entity e = world.getEntityById(p.entityId());
			if (e instanceof ScaledBlockEntity se && !se.isRemoved() && player.canInteractWithEntity(se, 1.0)) {
				t = MiningLogic.compute(world, player, null, se, hit);
			}
		}

		if (t == null) {
			stop(player, st);
			return;
		}

		String key = t.key();
		if (!key.equals(st.key)) {
			st.key = key;
			st.progress = 0.0f;
			st.lastStage = -2;
		}
		if (st.cooldown > 0) {
			st.cooldown--;
			return;
		}

		st.progress += MiningLogic.rate(t, world, player);
		if (st.progress >= 1.0f) {
			execute(world, player, t);
			st.progress = 0.0f;
			st.cooldown = 5;
			st.key = null;
			st.lastStage = -1;
			sendCrack(player, null, -1);
			return;
		}

		int stage = Math.min(9, (int) (st.progress * 10.0f));
		if (stage != st.lastStage) {
			st.lastStage = stage;
			sendCrack(player, t.cube(), stage);
		}
	}

	private static void stop(ServerPlayerEntity player, State st) {
		if (st.key != null || st.lastStage != -1) {
			sendCrack(player, null, -1);
		}
		st.key = null;
		st.progress = 0.0f;
		st.lastStage = -1;
	}

	private static void sendCrack(ServerPlayerEntity player, MiningLogic.Cube c, int stage) {
		CrackPayload payload = (c == null)
			? new CrackPayload(0, 0, 0, 1.0f, -1)
			: new CrackPayload(c.x(), c.y(), c.z(), (float) c.size(), stage);
		ServerPlayNetworking.send(player, payload);
	}

	// ---------------------------------------------------------------- breaking

	private static void execute(ServerWorld world, ServerPlayerEntity player, MiningLogic.Target t) {
		BlockState state = t.state();
		MiningLogic.Cube c = t.cube();

		switch (t.kind()) {
			case AREA -> breakArea(world, player, t);
			case CHISEL_BLOCK -> {
				MiningLogic.Cube origin = new MiningLogic.Cube(t.pos().getX(), t.pos().getY(), t.pos().getZ(), 1.0);
				split(world, state, origin, c);
				world.setBlockState(t.pos(), state.getFluidState().getBlockState(), Block.NOTIFY_ALL);
				reward(world, player, state, c);
			}
			case CHISEL_ENTITY -> {
				ScaledBlockEntity e = t.entity();
				net.minecraft.util.math.Box b = e.getBoundingBox();
				MiningLogic.Cube origin = new MiningLogic.Cube(b.minX, b.minY, b.minZ, e.getSize());
				split(world, state, origin, c);
				e.discard();
				reward(world, player, state, c);
			}
			case ENTITY_WHOLE -> {
				t.entity().discard();
				reward(world, player, state, c);
			}
		}

		world.syncWorldEvent(WorldEvents.BLOCK_BROKEN, BlockPos.ofFloored(c.center()), Block.getRawIdFromState(state));

		ItemStack tool = player.getMainHandStack();
		if (!player.isCreative() && !tool.isEmpty()) {
			tool.damage(1, player, EquipmentSlot.MAINHAND);
		}
	}

	/** Break every real block inside the cube. Drops are the real loot (tool, silk touch, fortune all count). */
	private static void breakArea(ServerWorld world, ServerPlayerEntity player, MiningLogic.Target t) {
		MiningLogic.Cube c = t.cube();
		int n = (int) Math.round(c.size());
		BlockPos min = BlockPos.ofFloored(c.x(), c.y(), c.z());
		BlockPos max = min.add(n - 1, n - 1, n - 1);
		ItemStack tool = player.getMainHandStack();
		boolean creative = player.isCreative();

		for (BlockPos p0 : BlockPos.iterate(min, max)) {
			BlockPos pos = p0.toImmutable();
			BlockState st = world.getBlockState(pos);
			if (st.isAir() || st.getBlock() instanceof FluidBlock) {
				continue;
			}
			if (!creative && st.getHardness(world, pos) < 0.0f) {
				continue;
			}
			if (!world.canPlayerModifyAt(player, pos)) {
				continue;
			}
			if (!creative && player.canHarvest(st)) {
				BlockEntity be = world.getBlockEntity(pos);
				Block.dropStacks(st, world, pos, be, player, tool);
			}
			world.setBlockState(pos, st.getFluidState().getBlockState(), Block.NOTIFY_ALL);
		}
	}

	/**
	 * Splits a cube into halves again and again until we reach the target piece.
	 * Everything except the target piece becomes scaled-block entities.
	 */
	private static void split(ServerWorld world, BlockState state, MiningLogic.Cube origin, MiningLogic.Cube target) {
		double cx = origin.x();
		double cy = origin.y();
		double cz = origin.z();
		double s = origin.size();
		double ts = target.size();
		Vec3d p = target.center();

		while (s > ts + 1e-9) {
			double h = s / 2.0;
			int ix = p.x >= cx + h ? 1 : 0;
			int iy = p.y >= cy + h ? 1 : 0;
			int iz = p.z >= cz + h ? 1 : 0;
			for (int dx = 0; dx <= 1; dx++) {
				for (int dy = 0; dy <= 1; dy++) {
					for (int dz = 0; dz <= 1; dz++) {
						if (dx == ix && dy == iy && dz == iz) {
							continue;
						}
						ScaledBlocks.spawn(world, state, cx + dx * h, cy + dy * h, cz + dz * h, (float) h);
					}
				}
			}
			cx += ix * h;
			cy += iy * h;
			cz += iz * h;
			s = h;
		}
	}

	/** Bank the broken volume and drop whole items' worth of real loot. */
	private static void reward(ServerWorld world, ServerPlayerEntity player, BlockState state, MiningLogic.Cube piece) {
		if (player.isCreative()) {
			return;
		}
		double volume = piece.size() * piece.size() * piece.size();
		int whole = VolumeBank.collect(player, state.getBlock(), volume);
		if (whole <= 0 || !player.canHarvest(state)) {
			return;
		}
		BlockPos pos = BlockPos.ofFloored(piece.center());
		ItemStack tool = player.getMainHandStack();
		for (int i = 0; i < Math.min(whole, 512); i++) {
			Block.dropStacks(state, world, pos, null, player, tool);
		}
	}
}
