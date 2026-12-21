package fr.vyral.protostar.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.registry.ModRecipes;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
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

/** One item spun in oxygen into another. The oxygen is in droplets, 81000 for a bucket. */
public record CentrifugingRecipe(Ingredient ingredient, ItemStackTemplate result, int time, long oxygen) implements Recipe<SingleRecipeInput> {
	public static final int DEFAULT_TIME = 120;
	public static final long DEFAULT_OXYGEN = FluidConstants.BUCKET / 10;
	public static final MapCodec<CentrifugingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Ingredient.CODEC.fieldOf("ingredient").forGetter(CentrifugingRecipe::ingredient),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(CentrifugingRecipe::result),
			Codec.intRange(1, 72_000).optionalFieldOf("time", DEFAULT_TIME).forGetter(CentrifugingRecipe::time),
			Codec.LONG.optionalFieldOf("oxygen", DEFAULT_OXYGEN).forGetter(CentrifugingRecipe::oxygen)
	).apply(instance, CentrifugingRecipe::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, CentrifugingRecipe> STREAM_CODEC = StreamCodec.composite(
			Ingredient.CONTENTS_STREAM_CODEC, CentrifugingRecipe::ingredient,
			ItemStackTemplate.STREAM_CODEC, CentrifugingRecipe::result,
			ByteBufCodecs.VAR_INT, CentrifugingRecipe::time,
			ByteBufCodecs.VAR_LONG, CentrifugingRecipe::oxygen,
			CentrifugingRecipe::new);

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
	public RecipeSerializer<CentrifugingRecipe> getSerializer() {
		return ModRecipes.CENTRIFUGING_SERIALIZER;
	}

	@Override
	public RecipeType<CentrifugingRecipe> getType() {
		return ModRecipes.CENTRIFUGING;
	}

	@Override
	public PlacementInfo placementInfo() {
		return PlacementInfo.NOT_PLACEABLE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return ModRecipes.CENTRIFUGING_CATEGORY;
	}
}
