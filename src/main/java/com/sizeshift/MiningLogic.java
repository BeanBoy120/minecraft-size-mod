package com.sizeshift;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EmptyBlockView;
import net.minecraft.world.World;
import virtuoel.pehkui.api.ScaleTypes;

/**
 * Decides what breaking means at your current size.
 *  - Size 2 or more: break an NxN cube of real blocks (N = your size rounded DOWN, max 16).
 *  - Smaller than a block: chisel a piece off (piece size = your snapped size).
 *  - Otherwise: normal Minecraft breaking.
 */
public final class MiningLogic {
	private MiningLogic() {
	}

	public enum Kind { AREA, CHISEL_BLOCK, CHISEL_ENTITY, ENTITY_WHOLE }

	public record Cube(double x, double y, double z, double size) {
		public Box box() {
			return new Box(x, y, z, x + size, y + size, z + size);
		}

		public Vec3d center() {
			return new Vec3d(x + size / 2.0, y + size / 2.0, z + size / 2.0);
		}
	}

	public record Target(Kind kind, Cube cube, BlockPos pos, ScaledBlockEntity entity, BlockState state) {
		public String key() {
			return kind + ":" + cube.x() + "," + cube.y() + "," + cube.z() + "," + cube.size();
		}

		public BlockPos refPos() {
			return pos != null ? pos : BlockPos.ofFloored(cube.center());
		}
	}

	/** 2..16 when you are big, otherwise 1. Rounds DOWN (4.8 -> 4). */
	public static int giantSize(PlayerEntity player) {
		float s = ScaleTypes.BASE.getScaleData(player).getScale();
		int n = (int) Math.floor(s + 1e-4);
		return n >= 2 ? Math.min(n, 16) : 1;
	}

	/** Chisel piece size when you are small (0.5, 0.25, 0.125...), otherwise 1. */
	public static float tinySize(PlayerEntity player) {
		float s = ScaledBlocks.placementSize(player);
		return s < 1.0f ? s : 1.0f;
	}

	/** Blocks that can be split into smaller pieces: plain solid cubes only. */
	public static boolean canChisel(BlockState state) {
		return !state.isAir()
			&& !state.hasBlockEntity()
			&& state.getRenderType() == BlockRenderType.MODEL
			&& state.isFullCube(EmptyBlockView.INSTANCE, BlockPos.ORIGIN)
			&& state.getHardness(EmptyBlockView.INSTANCE, BlockPos.ORIGIN) >= 0.0f;
	}

	/** True when our mining system (not vanilla) should handle left-clicking this real block. */
	public static boolean overridesBlock(World world, PlayerEntity player, BlockPos pos) {
		BlockState st = world.getBlockState(pos);
		if (st.isAir()) {
			return false;
		}
		if (giantSize(player) >= 2) {
			return true;
		}
		return tinySize(player) < 1.0f && canChisel(st);
	}

	private static Cube piece(double ox, double oy, double oz, double size, double piece, Vec3d hit) {
		Vec3d center = new Vec3d(ox + size / 2.0, oy + size / 2.0, oz + size / 2.0);
		Vec3d p = hit.add(center.subtract(hit).multiply(0.001)); // nudge slightly inside
		int cells = Math.max(1, (int) Math.round(size / piece));
		int ix = Math.max(0, Math.min(cells - 1, (int) Math.floor((p.x - ox) / piece)));
		int iy = Math.max(0, Math.min(cells - 1, (int) Math.floor((p.y - oy) / piece)));
		int iz = Math.max(0, Math.min(cells - 1, (int) Math.floor((p.z - oz) / piece)));
		return new Cube(ox + ix * piece, oy + iy * piece, oz + iz * piece, piece);
	}

	/** Works out what is being broken. Exactly one of pos/entity should be non-null. */
	public static Target compute(World world, PlayerEntity player, BlockPos pos, ScaledBlockEntity entity, Vec3d hit) {
		int giant = giantSize(player);
		float tiny = tinySize(player);

		if (entity != null) {
			BlockState st = entity.getBlockState();
			Box b = entity.getBoundingBox();
			double es = entity.getSize();
			if (giant < 2 && tiny < es - 1e-6 && canChisel(st)) {
				Cube p = piece(b.minX, b.minY, b.minZ, es, tiny, hit);
				return new Target(Kind.CHISEL_ENTITY, p, null, entity, st);
			}
			return new Target(Kind.ENTITY_WHOLE, new Cube(b.minX, b.minY, b.minZ, es), null, entity, st);
		}

		if (pos == null) {
			return null;
		}
		BlockState st = world.getBlockState(pos);
		if (st.isAir()) {
			return null;
		}
		if (giant >= 2) {
			int mx = Math.floorDiv(pos.getX(), giant) * giant;
			int my = Math.floorDiv(pos.getY(), giant) * giant;
			int mz = Math.floorDiv(pos.getZ(), giant) * giant;
			return new Target(Kind.AREA, new Cube(mx, my, mz, giant), pos, null, st);
		}
		if (tiny < 1.0f && canChisel(st)) {
			Cube p = piece(pos.getX(), pos.getY(), pos.getZ(), 1.0, tiny, hit);
			return new Target(Kind.CHISEL_BLOCK, p, pos, null, st);
		}
		return null;
	}

	/** Mining progress per tick (1.0 = done). Uses the real block's hardness, tool, enchantments, effects. */
	public static float rate(Target t, World world, PlayerEntity player) {
		if (player.isCreative()) {
			return 1.0f;
		}
		float delta = t.state().calcBlockBreakingDelta(player, world, t.refPos());
		double s = t.cube().size();
		if (t.kind() != Kind.AREA && s < 1.0) {
			return delta / (float) s; // smaller pieces break faster
		}
		return delta;
	}
}
