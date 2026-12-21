package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.registry.ModBlocks;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricRecipeProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;

final class ModRecipeProvider extends FabricRecipeProvider {
	ModRecipeProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected RecipeProvider createRecipeProvider(HolderLookup.Provider registries, BootstrapContext<Recipe<?>> recipes, BootstrapContext<Advancement> advancements) {
		return new RecipeProvider(recipes, advancements) {
			@Override
			public void buildRecipes() {
				shaped(RecipeCategory.MISC, ModBlocks.MACHINE_CASING)
						.pattern("cic")
						.pattern("iri")
						.pattern("cic")
						.define('c', ConventionalItemTags.COPPER_INGOTS)
						.define('i', ConventionalItemTags.IRON_INGOTS)
						.define('r', ConventionalItemTags.REDSTONE_DUSTS)
						.unlockedBy("has_copper", has(Items.COPPER_INGOT))
						.save(output);
			}
		};
	}

	@Override
	public String getName() {
		return "Protostar recipes";
	}
}
