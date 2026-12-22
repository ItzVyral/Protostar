package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.recipe.CentrifugingRecipe;
import fr.vyral.protostar.recipe.ForgingRecipe;
import fr.vyral.protostar.recipe.MillingRecipe;
import fr.vyral.protostar.recipe.PlasmaRecipe;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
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

	public static final RecipeType<CentrifugingRecipe> CENTRIFUGING = Registry.register(BuiltInRegistries.RECIPE_TYPE, Protostar.id("centrifuging"), new RecipeType<CentrifugingRecipe>() {
		@Override
		public String toString() {
			return "protostar:centrifuging";
		}
	});
	public static final RecipeSerializer<CentrifugingRecipe> CENTRIFUGING_SERIALIZER = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Protostar.id("centrifuging"),
			new RecipeSerializer<>(CentrifugingRecipe.CODEC, CentrifugingRecipe.STREAM_CODEC));
	public static final RecipeBookCategory CENTRIFUGING_CATEGORY = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, Protostar.id("centrifuging"), new RecipeBookCategory());

	public static final RecipeType<PlasmaRecipe> VAPORIZING = Registry.register(BuiltInRegistries.RECIPE_TYPE, Protostar.id("vaporizing"), new RecipeType<PlasmaRecipe>() {
		@Override
		public String toString() {
			return "protostar:vaporizing";
		}
	});
	public static final RecipeSerializer<PlasmaRecipe> VAPORIZING_SERIALIZER = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Protostar.id("vaporizing"),
			new RecipeSerializer<>(PlasmaRecipe.CODEC, PlasmaRecipe.STREAM_CODEC));
	public static final RecipeBookCategory VAPORIZING_CATEGORY = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, Protostar.id("vaporizing"), new RecipeBookCategory());

	public static final RecipeType<ForgingRecipe> FORGING = Registry.register(BuiltInRegistries.RECIPE_TYPE, Protostar.id("forging"), new RecipeType<ForgingRecipe>() {
		@Override
		public String toString() {
			return "protostar:forging";
		}
	});
	public static final RecipeSerializer<ForgingRecipe> FORGING_SERIALIZER = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Protostar.id("forging"),
			new RecipeSerializer<>(ForgingRecipe.CODEC, ForgingRecipe.STREAM_CODEC));
	public static final RecipeBookCategory FORGING_CATEGORY = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, Protostar.id("forging"), new RecipeBookCategory());

	private static int generation;

	private ModRecipes() {
	}

	public static void initialize() {
		// The interface must know on the client which items can be crushed.
		RecipeSynchronization.synchronizeRecipeSerializer(MILLING_SERIALIZER);
		RecipeSynchronization.synchronizeRecipeSerializer(CENTRIFUGING_SERIALIZER);
		RecipeSynchronization.synchronizeRecipeSerializer(VAPORIZING_SERIALIZER);
		RecipeSynchronization.synchronizeRecipeSerializer(FORGING_SERIALIZER);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> generation++);
	}

	/** Changes each time data packs are reloaded, so that machines know when to look for their recipe again. */
	public static int generation() {
		return generation;
	}

	public static boolean canMill(Level level, ItemStack stack) {
		return accepts(MILLING, level, stack);
	}

	public static boolean canCentrifuge(Level level, ItemStack stack) {
		return accepts(CENTRIFUGING, level, stack);
	}

	public static boolean canVaporize(Level level, ItemStack stack) {
		return accepts(VAPORIZING, level, stack);
	}

	/** Every recipe of the stellar forge, on both sides. */
	public static java.util.Collection<RecipeHolder<ForgingRecipe>> forging(Level level) {
		return level instanceof ServerLevel serverLevel ? serverLevel.recipeAccess().getAllOfType(FORGING) : level.recipeAccess().getSynchronizedRecipes().getAllOfType(FORGING);
	}

	/** The least temperature at which a plasma vaporizes an item, or 0 when it does not. */
	public static int kelvinFor(Level level, ItemStack stack) {
		return find(VAPORIZING, level, stack).map(recipe -> recipe.value().kelvin()).orElse(0);
	}

	private static <T extends Recipe<SingleRecipeInput>> Optional<RecipeHolder<T>> find(RecipeType<T> type, Level level, ItemStack stack) {
		SingleRecipeInput input = new SingleRecipeInput(stack);
		return level instanceof ServerLevel serverLevel
				? serverLevel.recipeAccess().getRecipeFor(type, input, level)
				: level.recipeAccess().getSynchronizedRecipes().getFirstMatch(type, input, level);
	}

	private static <T extends Recipe<SingleRecipeInput>> boolean accepts(RecipeType<T> type, Level level, ItemStack stack) {
		return find(type, level, stack).isPresent();
	}
}
