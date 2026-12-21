package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.recipe.MillingRecipe;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

public final class ModRecipes {
	public static final RecipeType<MillingRecipe> MILLING = Registry.register(BuiltInRegistries.RECIPE_TYPE, Protostar.id("milling"), new RecipeType<MillingRecipe>() {
		@Override
		public String toString() {
			return "protostar:milling";
		}
	});
	public static final RecipeSerializer<MillingRecipe> MILLING_SERIALIZER = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Protostar.id("milling"),
			new RecipeSerializer<>(MillingRecipe.CODEC, MillingRecipe.STREAM_CODEC));
	public static final RecipeBookCategory MILLING_CATEGORY = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, Protostar.id("milling"), new RecipeBookCategory());

	private static int generation;

	private ModRecipes() {
	}

	public static void initialize() {
		// The interface must know on the client which items can be crushed.
		RecipeSynchronization.synchronizeRecipeSerializer(MILLING_SERIALIZER);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> generation++);
	}

	/** Changes each time data packs are reloaded, so that machines know when to look for their recipe again. */
	public static int generation() {
		return generation;
	}

	public static boolean canMill(Level level, ItemStack stack) {
		SingleRecipeInput input = new SingleRecipeInput(stack);
		return level instanceof ServerLevel serverLevel
				? serverLevel.recipeAccess().getRecipeFor(MILLING, input, level).isPresent()
				: level.recipeAccess().getSynchronizedRecipes().getFirstMatch(MILLING, input, level).isPresent();
	}
}
