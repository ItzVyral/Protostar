package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	/** A block carried or thrown by a gravity glove. */
	public static final EntityType<LiftedBlockEntity> LIFTED_BLOCK = register("lifted_block", EntityType.Builder.<LiftedBlockEntity>of(LiftedBlockEntity::new, MobCategory.MISC)
			.noLootTable().noSummon().fireImmune().sized(0.98F, 0.98F).clientTrackingRange(10).updateInterval(1));

	private ModEntities() {
	}

	public static void initialize() {
	}

	private static EntityType<LiftedBlockEntity> register(String name, EntityType.Builder<LiftedBlockEntity> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Protostar.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}
}
