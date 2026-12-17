package com.sizeshift;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EmptyBlockView;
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

	/** Only plain full-cube blocks (stone, dirt, planks, glass...) get scaled. */
	public static boolean canScale(Block block) {
		BlockState state = block.getDefaultState();
		return !state.isAir()
			&& !(block instanceof BlockEntityProvider)
			&& state.getRenderType() == BlockRenderType.MODEL
			&& state.isFullCube(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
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

		BlockState state = block.getDefaultState();
		ScaledBlockEntity entity = new ScaledBlockEntity(ModEntities.SCALED_BLOCK, world);
		entity.setBlockState(state);
		entity.setSize(size);
		entity.refreshPositionAndAngles(cx, cy, cz, 0.0f, 0.0f);
		world.spawnEntity(entity);

		BlockSoundGroup group = state.getSoundGroup();
		world.playSound(null, cx, cy, cz, group.getPlaceSound(), SoundCategory.BLOCKS, 1.0f, group.getPitch() * 0.8f);

		if (!player.isCreative()) {
			stack.decrement(1);
		}
	}
}
