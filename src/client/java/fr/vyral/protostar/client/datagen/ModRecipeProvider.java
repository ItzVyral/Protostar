package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.recipe.CentrifugingRecipe;
import fr.vyral.protostar.recipe.MillingRecipe;
import fr.vyral.protostar.recipe.PlasmaRecipe;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricRecipeProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;

final class ModRecipeProvider extends FabricRecipeProvider {
	ModRecipeProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected RecipeProvider createRecipeProvider(HolderLookup.Provider registries, BootstrapContext<Recipe<?>> recipes, BootstrapContext<Advancement> advancements) {
		return new RecipeProvider(recipes, advancements) {
			@Override
			public void buildRecipes() {
				Crafting.SHAPED.forEach((name, recipe) -> {
					ShapedRecipeBuilder builder = shaped(RecipeCategory.MISC, recipe.result(), recipe.count());
					recipe.pattern().forEach(builder::pattern);
					recipe.pattern().stream().flatMapToInt(String::chars).filter(letter -> letter != ' ').distinct().forEach(letter -> {
						Crafting.Key key = recipe.keys().get((char) letter);
						if (key.tag() != null) {
							builder.define((char) letter, key.tag());
						} else {
							builder.define((char) letter, key.shown());
						}
					});
					ItemLike unlocker = name.equals("machine_casing") || name.equals("copper_coil") || name.equals("star_chart") ? Items.COPPER_INGOT : ModBlocks.MACHINE_CASING;
					builder.unlockedBy("has_material", has(unlocker)).save(output);
				});

				metal("iron", ModItems.IRON_DUST, Items.IRON_INGOT, 0.7F);
				metal("copper", ModItems.COPPER_DUST, Items.COPPER_INGOT, 0.7F);
				metal("gold", ModItems.GOLD_DUST, Items.GOLD_INGOT, 1);

				var items = registries.lookupOrThrow(Registries.ITEM);
				mill("iron_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_RAW_MATERIALS)), ModItems.IRON_DUST, 2, 100);
				mill("copper_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_RAW_MATERIALS)), ModItems.COPPER_DUST, 2, 100);
				mill("gold_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_RAW_MATERIALS)), ModItems.GOLD_DUST, 2, 100);
				mill("iron_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_ORES)), ModItems.IRON_DUST, 2, 140);
				mill("copper_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_ORES)), ModItems.COPPER_DUST, 7, 140);
				mill("gold_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_ORES)), ModItems.GOLD_DUST, 2, 140);
				mill("iron_dust_from_block", Ingredient.of(Items.RAW_IRON_BLOCK), ModItems.IRON_DUST, 18, 800);
				mill("copper_dust_from_block", Ingredient.of(Items.RAW_COPPER_BLOCK), ModItems.COPPER_DUST, 18, 800);
				mill("gold_dust_from_block", Ingredient.of(Items.RAW_GOLD_BLOCK), ModItems.GOLD_DUST, 18, 800);
				spin("iron_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_RAW_MATERIALS)), ModItems.IRON_DUST, 3);
				spin("copper_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_RAW_MATERIALS)), ModItems.COPPER_DUST, 3);
				spin("gold_dust_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_RAW_MATERIALS)), ModItems.GOLD_DUST, 3);
				spin("iron_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_ORES)), ModItems.IRON_DUST, 3);
				spin("copper_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_ORES)), ModItems.COPPER_DUST, 10);
				spin("gold_dust_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_ORES)), ModItems.GOLD_DUST, 3);
				vaporize("iron_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_RAW_MATERIALS)), Items.IRON_INGOT, 4, 160, 7_000);
				vaporize("copper_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_RAW_MATERIALS)), Items.COPPER_INGOT, 4, 160, 7_000);
				vaporize("gold_from_raw", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_RAW_MATERIALS)), Items.GOLD_INGOT, 4, 160, 7_000);
				vaporize("iron_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.IRON_ORES)), Items.IRON_INGOT, 4, 160, 7_000);
				vaporize("copper_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.COPPER_ORES)), Items.COPPER_INGOT, 14, 160, 7_000);
				vaporize("gold_from_ore", Ingredient.of(items.getOrThrow(ConventionalItemTags.GOLD_ORES)), Items.GOLD_INGOT, 4, 160, 7_000);
				vaporize("iron_from_block", Ingredient.of(Items.RAW_IRON_BLOCK), Items.IRON_INGOT, 36, 1_440, 7_000);
				vaporize("copper_from_block", Ingredient.of(Items.RAW_COPPER_BLOCK), Items.COPPER_INGOT, 36, 1_440, 7_000);
				vaporize("gold_from_block", Ingredient.of(Items.RAW_GOLD_BLOCK), Items.GOLD_INGOT, 36, 1_440, 7_000);
				vaporize("quartz", Ingredient.of(items.getOrThrow(ConventionalItemTags.QUARTZ_ORES)), Items.QUARTZ, 4, 160, 7_000);
				vaporize("plasma_ampoule", Ingredient.of(ModItems.EMPTY_AMPOULE), ModItems.PLASMA_AMPOULE, 1, 400, 8_500);
				vaporize("netherite_scrap", Ingredient.of(Items.ANCIENT_DEBRIS), Items.NETHERITE_SCRAP, 2, 640, 9_000);
				Forging.WORKS.forEach((name, work) -> output.accept(ResourceKey.create(Registries.RECIPE, Protostar.id("forging/" + name)), work.recipe(items), null));
				mill("cobblestone", Ingredient.of(Items.STONE), Items.COBBLESTONE, 1, 60);
				mill("gravel", Ingredient.of(Items.COBBLESTONE), Items.GRAVEL, 1, 60);
				mill("sand", Ingredient.of(Items.GRAVEL), Items.SAND, 1, 60);
				mill("sand_from_sandstone", Ingredient.of(Items.SANDSTONE), Items.SAND, 4, 100);
				mill("red_sand_from_sandstone", Ingredient.of(Items.RED_SANDSTONE), Items.RED_SAND, 4, 100);
				mill("bone_meal", Ingredient.of(Items.BONE), Items.BONE_MEAL, 5, 60);
				mill("blaze_powder", Ingredient.of(Items.BLAZE_ROD), Items.BLAZE_POWDER, 4, 80);
				mill("glowstone_dust", Ingredient.of(Items.GLOWSTONE), Items.GLOWSTONE_DUST, 4, 80);
				mill("quartz", Ingredient.of(Items.QUARTZ_BLOCK), Items.QUARTZ, 4, 80);
				mill("clay_ball", Ingredient.of(Items.CLAY), Items.CLAY_BALL, 4, 60);
				mill("sugar", Ingredient.of(Items.SUGAR_CANE), Items.SUGAR, 2, 60);
			}

			private void metal(String name, Item dust, Item ingot, float experience) {
				oreSmelting(List.of(dust), RecipeCategory.MISC, CookingBookCategory.MISC, ingot, experience, 200, name + "_ingot");
				oreBlasting(List.of(dust), RecipeCategory.MISC, CookingBookCategory.MISC, ingot, experience, 100, name + "_ingot");
			}

			private void spin(String name, Ingredient ingredient, Item result, int count) {
				output.accept(ResourceKey.create(Registries.RECIPE, Protostar.id("centrifuging/" + name)),
						new CentrifugingRecipe(ingredient, new ItemStackTemplate(result, count), CentrifugingRecipe.DEFAULT_TIME, CentrifugingRecipe.DEFAULT_OXYGEN), null);
			}

			private void vaporize(String name, Ingredient ingredient, Item result, int count, int time, int kelvin) {
				output.accept(ResourceKey.create(Registries.RECIPE, Protostar.id("vaporizing/" + name)), new PlasmaRecipe(ingredient, new ItemStackTemplate(result, count), time, kelvin), null);
			}

			private void mill(String name, Ingredient ingredient, Item result, int count, int time) {
				output.accept(ResourceKey.create(Registries.RECIPE, Protostar.id("milling/" + name)), new MillingRecipe(ingredient, new ItemStackTemplate(result, count), time), null);
			}
		};
	}

	@Override
	public String getName() {
		return "Protostar recipes";
	}
}
