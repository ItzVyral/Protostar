package fr.vyral.protostar.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.registry.ModRecipes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * One item vaporized by a plasma into another.
 *
 * @param time   in ticks, halfway between the least temperature and the limit
 * @param kelvin the least temperature. Nothing happens below it
 */
public record PlasmaRecipe(Ingredient ingredient, ItemStackTemplate result, int time, int kelvin) implements Recipe<SingleRecipeInput> {
	public static final int DEFAULT_TIME = 160;
	public static final int DEFAULT_KELVIN = 7_000;
	public static final MapCodec<PlasmaRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Ingredient.CODEC.fieldOf("ingredient").forGetter(PlasmaRecipe::ingredient),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(PlasmaRecipe::result),
			Codec.intRange(1, 72_000).optionalFieldOf("time", DEFAULT_TIME).forGetter(PlasmaRecipe::time),
			Codec.intRange(300, 9_900).optionalFieldOf("kelvin", DEFAULT_KELVIN).forGetter(PlasmaRecipe::kelvin)
	).apply(instance, PlasmaRecipe::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, PlasmaRecipe> STREAM_CODEC = StreamCodec.composite(
			Ingredient.CONTENTS_STREAM_CODEC, PlasmaRecipe::ingredient,
			ItemStackTemplate.STREAM_CODEC, PlasmaRecipe::result,
			ByteBufCodecs.VAR_INT, PlasmaRecipe::time,
			ByteBufCodecs.VAR_INT, PlasmaRecipe::kelvin,
			PlasmaRecipe::new);

	@Override
	public boolean matches(SingleRecipeInput input, Level level) {
		return ingredient.test(input.item());
	}

	@Override
	public ItemStack assemble(SingleRecipeInput input) {
		return result.create();
	}

	@Override
	public boolean isSpecial() {
		return true;
	}

	@Override
	public boolean showNotification() {
		return false;
	}

	@Override
	public String group() {
		return "";
	}

	@Override
	public RecipeSerializer<PlasmaRecipe> getSerializer() {
		return ModRecipes.VAPORIZING_SERIALIZER;
	}

	@Override
	public RecipeType<PlasmaRecipe> getType() {
		return ModRecipes.VAPORIZING;
	}

	@Override
	public PlacementInfo placementInfo() {
		return PlacementInfo.NOT_PLACEABLE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return ModRecipes.VAPORIZING_CATEGORY;
	}
}
