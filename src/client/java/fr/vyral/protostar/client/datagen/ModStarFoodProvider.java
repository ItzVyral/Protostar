package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModEntities;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarFoods;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The menu of the stars, from the real life of the stars: hydrogen feeds, carbon thickens, iron smothers. */
final class ModStarFoodProvider extends FabricDynamicRegistryProvider {
	/** A storage block is worth its nine ingots. */
	private static final int BLOCK = 9;

	ModStarFoodProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void configure(HolderLookup.Provider registries, Entries entries) {
		entries.addAll(registries.lookupOrThrow(StarFoods.REGISTRY));
	}

	@Override
	public String getName() {
		return "Protostar star food";
	}

	static void bootstrap(BootstrapContext<StarFood> context) {
		items(context, "coal", 0.02, 8, -0.004, StarFood.Show.SPARKS, 1, Items.COAL, Items.CHARCOAL);
		items(context, "coal_block", 0.02, 8, -0.004, StarFood.Show.SPARKS, BLOCK, Items.COAL_BLOCK);
		tag(context, "diamond", "gems/diamond", 0.3, 60, -0.02, StarFood.Show.FLASH, 1);
		tag(context, "diamond_block", "storage_blocks/diamond", 0.3, 60, -0.02, StarFood.Show.FLASH, BLOCK);
		for (String form : new String[] {"ingots", "raw_materials", "dusts"}) {
			tag(context, "iron_" + form, form + "/iron", 0.01, -25, -0.002, StarFood.Show.SMOTHER, 1);
			tag(context, "gold_" + form, form + "/gold", 0, 0, 0.01, StarFood.Show.GOLDEN_RAIN, 1);
		}
		tag(context, "iron_block", "storage_blocks/iron", 0.01, -25, -0.002, StarFood.Show.SMOTHER, BLOCK);
		tag(context, "raw_iron_block", "storage_blocks/raw_iron", 0.01, -25, -0.002, StarFood.Show.SMOTHER, BLOCK);
		tag(context, "gold_block", "storage_blocks/gold", 0, 0, 0.01, StarFood.Show.GOLDEN_RAIN, BLOCK);
		tag(context, "raw_gold_block", "storage_blocks/raw_gold", 0, 0, 0.01, StarFood.Show.GOLDEN_RAIN, BLOCK);
		items(context, "blaze_powder", 0, 20, 0, StarFood.Show.FLARE, 1, Items.BLAZE_POWDER);
		items(context, "blaze_rod", 0, 40, 0, StarFood.Show.FLARE, 1, Items.BLAZE_ROD);
		items(context, "snow", 0, -5, 0, StarFood.Show.STEAM, 1, Items.SNOWBALL, Items.SNOW_BLOCK, Items.SNOW, Items.ICE, Items.PACKED_ICE, Items.BLUE_ICE);
		items(context, "amethyst", 0, 0, 0.005, StarFood.Show.CHIME, 1, Items.AMETHYST_SHARD);
		items(context, "amethyst_block", 0, 0, 0.02, StarFood.Show.CHIME, 1, Items.AMETHYST_BLOCK);
		items(context, "gunpowder", 0, 10, -0.01, StarFood.Show.FLARE, 1, Items.GUNPOWDER);
		items(context, "tnt", 0, 80, -0.08, StarFood.Show.BOOM, 1, Items.TNT);
		items(context, "nether_star", 5, 0, 0.5, StarFood.Show.NOVA, 1, Items.NETHER_STAR);
		items(context, "exotic_matter", 0, 0, 0.25, StarFood.Show.CHIME, 1, ModItems.EXOTIC_MATTER);
		items(context, "name_tag", 0, 0, 0, StarFood.Show.NAMING, 1, Items.NAME_TAG);
		creatures(context, "creeper", 0.05, 60, -0.04, StarFood.Show.CREEPER, EntityTypes.CREEPER);
		creatures(context, "primed_tnt", 0, 80, -0.08, StarFood.Show.BOOM, EntityTypes.TNT);
		creatures(context, "blaze", 0.02, 60, 0, StarFood.Show.FLARE, EntityTypes.BLAZE);
		creatures(context, "iron_golem", 0.04, -100, -0.008, StarFood.Show.SMOTHER, EntityTypes.IRON_GOLEM);
		creatures(context, "star_drop", 0.5, 100, 0, StarFood.Show.FLARE, ModEntities.STAR_DROP);
	}

	private static void items(BootstrapContext<StarFood> context, String name, double mass, double kelvin, double stability, StarFood.Show show, int count, Item... items) {
		HolderSet<Item> set = HolderSet.direct(BuiltInRegistries.ITEM::wrapAsHolder, items);
		register(context, name, new StarFood(Optional.of(set), Optional.empty(), times(mass, count), times(kelvin, count), times(stability, count), show, 0));
	}

	private static void tag(BootstrapContext<StarFood> context, String name, String tag, double mass, double kelvin, double stability, StarFood.Show show, int count) {
		HolderSet<Item> set = context.lookup(Registries.ITEM).getOrThrow(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", tag)));
		register(context, name, new StarFood(Optional.of(set), Optional.empty(), times(mass, count), times(kelvin, count), times(stability, count), show, 0));
	}

	private static void creatures(BootstrapContext<StarFood> context, String name, double mass, double kelvin, double stability, StarFood.Show show, EntityType<?>... types) {
		HolderSet<EntityType<?>> set = HolderSet.direct(BuiltInRegistries.ENTITY_TYPE::wrapAsHolder, types);
		register(context, name, new StarFood(Optional.empty(), Optional.of(set), mass, kelvin, stability, show, 0));
	}

	/** Without the crumbs of the computer: 0.18 and not 0.17999999. */
	private static double times(double value, int count) {
		return Math.round(value * count * 1.0E6) / 1.0E6;
	}

	private static void register(BootstrapContext<StarFood> context, String name, StarFood food) {
		context.register(ResourceKey.create(StarFoods.REGISTRY, Protostar.id(name)), food);
	}
}
