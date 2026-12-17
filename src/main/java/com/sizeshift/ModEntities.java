package com.sizeshift;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModEntities {
	public static final EntityType<ScaledBlockEntity> SCALED_BLOCK = Registry.register(
		Registries.ENTITY_TYPE,
		Identifier.of(SizeShift.MOD_ID, "scaled_block"),
		FabricEntityTypeBuilder.<ScaledBlockEntity>create(SpawnGroup.MISC, ScaledBlockEntity::new)
			.dimensions(EntityDimensions.fixed(1.0f, 1.0f))
			.trackRangeBlocks(96)
			.trackedUpdateRate(20)
			.build()
	);

	/** Calling this makes sure the entity type above gets registered. */
	public static void register() {
	}
}
