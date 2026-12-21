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

/** One item crushed into another. The time is in ticks, for a mill at full speed without any module. */
public record MillingRecipe(Ingredient ingredient, ItemStackTemplate result, int time) implements Recipe<SingleRecipeInput> {
	public static final int DEFAULT_TIME = 100;
	public static final MapCodec<MillingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Ingredient.CODEC.fieldOf("ingredient").forGetter(MillingRecipe::ingredient),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(MillingRecipe::result),
			Codec.intRange(1, 72_000).optionalFieldOf("time", DEFAULT_TIME).forGetter(MillingRecipe::time)
	).apply(instance, MillingRecipe::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, MillingRecipe> STREAM_CODEC = StreamCodec.composite(
			Ingredient.CONTENTS_STREAM_CODEC, MillingRecipe::ingredient,
			ItemStackTemplate.STREAM_CODEC, MillingRecipe::result,
			ByteBufCodecs.VAR_INT, MillingRecipe::time,
			MillingRecipe::new);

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
	public RecipeSerializer<MillingRecipe> getSerializer() {
		return ModRecipes.MILLING_SERIALIZER;
	}

	@Override
	public RecipeType<MillingRecipe> getType() {
		return ModRecipes.MILLING;
	}

	@Override
	public PlacementInfo placementInfo() {
		return PlacementInfo.NOT_PLACEABLE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return ModRecipes.MILLING_CATEGORY;
	}
}
