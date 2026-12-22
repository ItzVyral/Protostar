package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.star.StarDropEntity;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	/** A block carried or thrown by a gravity glove. */
	public static final EntityType<LiftedBlockEntity> LIFTED_BLOCK = register("lifted_block", EntityType.Builder.<LiftedBlockEntity>of(LiftedBlockEntity::new, MobCategory.MISC)
			.noLootTable().noSummon().fireImmune().sized(0.98F, 0.98F).clientTrackingRange(10).updateInterval(1));
	/** A drop of fire lost by a star. */
	public static final EntityType<StarDropEntity> STAR_DROP = register("star_drop", EntityType.Builder.<StarDropEntity>of(StarDropEntity::new, MobCategory.MISC)
			.noLootTable().fireImmune().sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(1));

	private ModEntities() {
	}

	public static void initialize() {
	}

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Protostar.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}
}
