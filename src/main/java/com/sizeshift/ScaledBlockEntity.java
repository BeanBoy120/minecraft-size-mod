package com.sizeshift;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Optional;

/**
 * A block that can be any size. Looks like a block, has solid collision
 * (like a boat), can be punched to break, and you can build on its faces.
 */
public class ScaledBlockEntity extends Entity {
	private static final TrackedData<BlockState> BLOCK_STATE =
		DataTracker.registerData(ScaledBlockEntity.class, TrackedDataHandlerRegistry.BLOCK_STATE);
	private static final TrackedData<Float> SIZE =
		DataTracker.registerData(ScaledBlockEntity.class, TrackedDataHandlerRegistry.FLOAT);

	public ScaledBlockEntity(EntityType<?> type, World world) {
		super(type, world);
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(BLOCK_STATE, Blocks.STONE.getDefaultState());
		builder.add(SIZE, 1.0f);
	}

	public BlockState getBlockState() {
		return this.dataTracker.get(BLOCK_STATE);
	}

	public void setBlockState(BlockState state) {
		this.dataTracker.set(BLOCK_STATE, state);
	}

	public float getSize() {
		return this.dataTracker.get(SIZE);
	}

	public void setSize(float size) {
		this.dataTracker.set(SIZE, size);
		this.calculateDimensions();
	}

	@Override
	public void onTrackedDataSet(TrackedData<?> data) {
		if (SIZE.equals(data)) {
			this.calculateDimensions();
		}
		super.onTrackedDataSet(data);
	}

	@Override
	public EntityDimensions getDimensions(EntityPose pose) {
		float s = this.getSize();
		return EntityDimensions.fixed(s, s);
	}

	// ----- Solid + punchable -----

	@Override
	public boolean isCollidable() {
		return true;
	}

	@Override
	public boolean canHit() {
		return !this.isRemoved();
	}

	@Override
	public boolean damage(DamageSource source, float amount) {
		if (this.getWorld().isClient || this.isRemoved()) {
			return false;
		}
		// Only breaks when a player hits it directly (not arrows, explosions, etc.)
		if (source.getSource() instanceof PlayerEntity player) {
			BlockState state = this.getBlockState();
			if (!player.isCreative()) {
				this.dropStack(new ItemStack(state.getBlock()));
			}
			BlockSoundGroup group = state.getSoundGroup();
			this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(),
				group.getBreakSound(), SoundCategory.BLOCKS, 1.0f, group.getPitch() * 0.8f);
			this.discard();
			return true;
		}
		return false;
	}

	// ----- Building on its faces -----

	@Override
	public ActionResult interact(PlayerEntity player, Hand hand) {
		ItemStack stack = player.getStackInHand(hand);
		if (!(stack.getItem() instanceof BlockItem blockItem)) {
			return ActionResult.PASS;
		}
		Block block = blockItem.getBlock();
		if (!ScaledBlocks.canScale(block)) {
			return ActionResult.PASS;
		}
		float size = ScaledBlocks.placementSize(player);
		if (size == 1.0f) {
			return ActionResult.PASS;
		}
		if (this.getWorld().isClient) {
			return ActionResult.SUCCESS;
		}

		// Work out which face the player is looking at
		Vec3d start = player.getEyePos();
		Vec3d end = start.add(player.getRotationVec(1.0f).multiply(16.0));
		Box box = this.getBoundingBox();
		Optional<Vec3d> hit = box.raycast(start, end);
		if (hit.isEmpty()) {
			return ActionResult.PASS;
		}
		Vec3d d = hit.get().subtract(box.getCenter());
		double ax = Math.abs(d.x);
		double ay = Math.abs(d.y);
		double az = Math.abs(d.z);
		Vec3d normal;
		if (ax >= ay && ax >= az) {
			normal = new Vec3d(Math.signum(d.x), 0, 0);
		} else if (ay >= az) {
			normal = new Vec3d(0, Math.signum(d.y), 0);
		} else {
			normal = new Vec3d(0, 0, Math.signum(d.z));
		}

		ScaledBlocks.place((ServerWorld) this.getWorld(), player, stack, block, hit.get(), normal, size);
		return ActionResult.SUCCESS;
	}

	// ----- Saving -----

	@Override
	protected void readCustomDataFromNbt(NbtCompound nbt) {
		Identifier id = Identifier.tryParse(nbt.getString("Block"));
		if (id != null) {
			this.setBlockState(Registries.BLOCK.get(id).getDefaultState());
		}
		if (nbt.contains("Size")) {
			this.setSize(nbt.getFloat("Size"));
		}
	}

	@Override
	protected void writeCustomDataToNbt(NbtCompound nbt) {
		nbt.putString("Block", Registries.BLOCK.getId(this.getBlockState().getBlock()).toString());
		nbt.putFloat("Size", this.getSize());
	}
}
