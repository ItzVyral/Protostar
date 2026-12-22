package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModTags;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

final class ModItemTagProvider extends FabricTagsProvider.ItemTagsProvider {
	ModItemTagProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	private static TagKey<Item> dusts(String metal) {
		return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "dusts/" + metal));
	}

	private static ResourceKey<Item> key(Item item) {
		return BuiltInRegistries.ITEM.getResourceKey(item).orElseThrow();
	}

	@Override
	protected void addTags(HolderLookup.Provider registries) {
		builder(dusts("iron")).add(key(ModItems.IRON_DUST));
		builder(dusts("copper")).add(key(ModItems.COPPER_DUST));
		builder(dusts("gold")).add(key(ModItems.GOLD_DUST));
		builder(ConventionalItemTags.DUSTS).addTag(dusts("iron")).addTag(dusts("copper")).addTag(dusts("gold"));
		builder(ModTags.METAL_DUSTS).addTag(dusts("iron")).addTag(dusts("copper")).addTag(dusts("gold"));
		builder(ConventionalItemTags.WRENCH_TOOLS).add(key(ModItems.TUNING_WRENCH));
		builder(ModTags.CHARGEABLE).add(key(ModItems.GRAVITY_GLOVE)).add(key(ModItems.PLASMA_LANCE)).add(key(ModItems.STELLAR_CHESTPLATE)).add(key(ModItems.ORBITAL_HAMMER));
		builder(ModTags.STELLAR).add(key(ModItems.STELLAR_HELMET)).add(key(ModItems.STELLAR_CHESTPLATE)).add(key(ModItems.STELLAR_LEGGINGS)).add(key(ModItems.STELLAR_BOOTS)).add(key(ModItems.ORBITAL_HAMMER));
		builder(ModTags.STAR_STEEL).add(key(ModItems.STAR_STEEL));
		builder(ConventionalItemTags.INGOTS).add(key(ModItems.STAR_STEEL));
		builder(ItemTags.HEAD_ARMOR).add(key(ModItems.STELLAR_HELMET));
		builder(ItemTags.CHEST_ARMOR).add(key(ModItems.STELLAR_CHESTPLATE));
		builder(ItemTags.LEG_ARMOR).add(key(ModItems.STELLAR_LEGGINGS));
		builder(ItemTags.FOOT_ARMOR).add(key(ModItems.STELLAR_BOOTS));
	}
}
