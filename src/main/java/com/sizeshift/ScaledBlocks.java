package com.sizeshift;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import virtuoel.pehkui.api.ScaleTypes;

import java.util.List;

/**
 * When you are not normal size, placing a block spawns a ScaledBlockEntity
 * sized to you instead of a real block. Sizes snap to powers of two
 * (1/8, 1/4, 1/2, 2, 4...) so everything lines up with the normal grid.
 */
public final class ScaledBlocks {
	private ScaledBlocks() {
	}

	public static void init() {
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (player.isSpectator()) {
				return ActionResult.PASS;
			}
			ItemStack stack = player.getStackInHand(hand);
			if (!(stack.getItem() instanceof BlockItem blockItem)) {
				return ActionResult.PASS;
			}
			Block block = blockItem.getBlock();
			if (!canScale(block)) {
				return ActionResult.PASS;
			}
			float size = placementSize(player);
			if (size == 1.0f) {
				return ActionResult.PASS; // normal size = normal vanilla placement
			}
			if (world.isClient) {
				return ActionResult.SUCCESS;
			}
			Vec3d normal = Vec3d.of(hitResult.getSide().getVector());
			place((ServerWorld) world, player, stack, block, hitResult.getPos(), normal, size);
			return ActionResult.SUCCESS;
		});
	}

	/** Almost every block can be scaled. Blocks with inventories/two-part blocks/fluids still place normally. */
	public static boolean canScale(Block block) {
		BlockState state = block.getDefaultState();
		return !state.isAir()
			&& !(block instanceof BlockEntityProvider)
			&& !(block instanceof FluidBlock)
			&& !(block instanceof DoorBlock)
			&& !(block instanceof BedBlock)
			&& !(block instanceof TallPlantBlock)
			&& state.getRenderType() == BlockRenderType.MODEL;
	}

	/** Block size for this player: 1.0 means "just place a normal block". */
	public static float placementSize(PlayerEntity player) {
		float scale = ScaleTypes.BASE.getScaleData(player).getScale();
		if (scale <= 0.0f) {
			return 1.0f;
		}
		double exponent = Math.round(Math.log(scale) / Math.log(2.0));
		return (float) Math.pow(2.0, exponent);
	}

	/** Picks facing / half / axis so stairs, slabs, logs, furnaces etc. face the right way. */
	private static BlockState stateFor(Block block, PlayerEntity player, Vec3d hit, Vec3d normal, double cellY, double size) {
		BlockState s = block.getDefaultState();
		Direction side = Direction.getFacing(normal.x, normal.y, normal.z);

		if (s.contains(Properties.HORIZONTAL_FACING)) {
			s = s.with(Properties.HORIZONTAL_FACING, player.getHorizontalFacing().getOpposite());
		} else if (s.contains(Properties.FACING)) {
			s = s.with(Properties.FACING, Direction.getEntityFacingOrder(player)[0].getOpposite());
		}
		if (s.contains(Properties.AXIS)) {
			s = s.with(Properties.AXIS, side.getAxis());
		}

		boolean upper;
		if (normal.y > 0.5) {
			upper = false;
		} else if (normal.y < -0.5) {
			upper = true;
		} else {
			upper = (hit.y - cellY) / size >= 0.5;
		}
		if (s.contains(Properties.BLOCK_HALF)) {
			s = s.with(Properties.BLOCK_HALF, upper ? BlockHalf.TOP : BlockHalf.BOTTOM);
		}
		if (s.contains(Properties.SLAB_TYPE)) {
			s = s.with(Properties.SLAB_TYPE, upper ? SlabType.TOP : SlabType.BOTTOM);
		}
		return s;
	}

	public static ScaledBlockEntity spawn(ServerWorld world, BlockState state, double minX, double minY, double minZ, float size) {
		ScaledBlockEntity e = new ScaledBlockEntity(ModEntities.SCALED_BLOCK, world);
		e.setBlockState(state);
		e.setSize(size);
		e.refreshPositionAndAngles(minX + size / 2.0, minY, minZ + size / 2.0, 0.0f, 0.0f);
		world.spawnEntity(e);
		return e;
	}

	public static void place(ServerWorld world, PlayerEntity player, ItemStack stack, Block block,
							 Vec3d hit, Vec3d normal, float size) {
		// Point just outside the face we clicked, then snap to the grid
		double px = hit.x + normal.x * size * 0.5;
		double py = hit.y + normal.y * size * 0.5;
		double pz = hit.z + normal.z * size * 0.5;
		double cx = (Math.floor(px / size) + 0.5) * size;
		double cy = Math.floor(py / size) * size;
		double cz = (Math.floor(pz / size) + 0.5) * size;

		double half = size / 2.0;
		Box box = new Box(cx - half, cy, cz - half, cx + half, cy + size, cz + half);
		Box shrunk = box.contract(size * 0.05);

		// Don't place on top of another scaled block in the same spot
		List<ScaledBlockEntity> existing = world.getEntitiesByType(ModEntities.SCALED_BLOCK, shrunk, e -> true);
		if (!existing.isEmpty()) {
			return;
		}
		// Don't place inside a player
		List<PlayerEntity> players = world.getEntitiesByClass(PlayerEntity.class, shrunk, p -> !p.isSpectator());
		if (!players.isEmpty()) {
			return;
		}

		if (!player.isCreative()) {
			double volume = (double) size * size * size;
			if (!VolumeBank.pay(player, block, volume, stack)) {
				player.sendMessage(Text.literal("Not enough blocks for that size"), true);
				return;
			}
		}

		BlockState state = stateFor(block, player, hit, normal, cy, size);
		spawn(world, state, cx - half, cy, cz - half, size);

		BlockSoundGroup group = state.getSoundGroup();
		world.playSound(null, cx, cy, cz, group.getPlaceSound(), SoundCategory.BLOCKS, 1.0f, group.getPitch() * 0.8f);
	}
}
