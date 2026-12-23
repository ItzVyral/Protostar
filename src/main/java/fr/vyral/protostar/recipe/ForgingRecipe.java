package fr.vyral.protostar.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.star.StarStage;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Up to four kinds of pieces sent around a star.
 *
 * @param pieces what it takes, wherever it lies on the forge. The result keeps the enchantments and the name of the first one
 * @param laps   the turns around the star before it is ready
 * @param doubled whether a giant gives twice as much
 * @param stage  the only stage that can make it, or empty for any grown star
 * @param bonus  what each lap that was dared gives
 */
public record ForgingRecipe(List<Piece> pieces, ItemStackTemplate result, int laps, boolean doubled, Optional<StarStage> stage, Item bonus) implements Recipe<ForgingRecipe.Input> {
	public ForgingRecipe(List<Piece> pieces, ItemStackTemplate result, int laps, boolean doubled) {
		this(pieces, result, laps, doubled, Optional.empty(), ModItems.STAR_STEEL);
	}

	/** Whether this kind of star can make it. */
	public boolean suits(StarStage star) {
		return stage.isEmpty() || stage.get() == star;
	}

	public static final int SLOTS = 4;
	/** What a player has written or enchanted on the first piece is never lost. */
	private static final List<DataComponentType<?>> KEPT = List.of(DataComponents.CUSTOM_NAME, DataComponents.LORE, DataComponents.ENCHANTMENTS, DataComponents.REPAIR_COST);

	public record Piece(Ingredient ingredient, int count) {
		static final Codec<Piece> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Ingredient.CODEC.fieldOf("ingredient").forGetter(Piece::ingredient),
				Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Piece::count)
		).apply(instance, Piece::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Piece> STREAM_CODEC = StreamCodec.composite(Ingredient.CONTENTS_STREAM_CODEC, Piece::ingredient, ByteBufCodecs.VAR_INT, Piece::count, Piece::new);
	}

	/** What lies on the claws. */
	public record Input(List<ItemStack> items) implements RecipeInput {
		@Override
		public ItemStack getItem(int index) {
			return items.get(index);
		}

		@Override
		public int size() {
			return items.size();
		}
	}

	public static final MapCodec<ForgingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Piece.CODEC.listOf(1, SLOTS).fieldOf("pieces").forGetter(ForgingRecipe::pieces),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(ForgingRecipe::result),
			Codec.intRange(1, 12).optionalFieldOf("laps", 3).forGetter(ForgingRecipe::laps),
			Codec.BOOL.optionalFieldOf("doubled", false).forGetter(ForgingRecipe::doubled),
			StarStage.CODEC.optionalFieldOf("stage").forGetter(ForgingRecipe::stage),
			BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("bonus", ModItems.STAR_STEEL).forGetter(ForgingRecipe::bonus)
	).apply(instance, ForgingRecipe::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, ForgingRecipe> STREAM_CODEC = StreamCodec.composite(
			Piece.STREAM_CODEC.apply(ByteBufCodecs.list(SLOTS)), ForgingRecipe::pieces,
			ItemStackTemplate.STREAM_CODEC, ForgingRecipe::result,
			ByteBufCodecs.VAR_INT, ForgingRecipe::laps,
			ByteBufCodecs.BOOL, ForgingRecipe::doubled,
			ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8.map(StarStage::byId, StarStage::id)), ForgingRecipe::stage,
			ByteBufCodecs.registry(Registries.ITEM), ForgingRecipe::bonus,
			ForgingRecipe::new);

	/** The slot that holds each piece, or null when something is missing, or lies there for nothing. */
	public int @Nullable [] match(Input input) {
		int[] slots = new int[pieces.size()];
		int used = 0;
		for (int piece = 0; piece < slots.length; piece++) {
			int found = -1;
			for (int slot = 0; slot < input.size() && found < 0; slot++) {
				ItemStack stack = input.getItem(slot);
				if ((used >> slot & 1) == 0 && stack.getCount() >= pieces.get(piece).count && pieces.get(piece).ingredient.test(stack)) {
					found = slot;
				}
			}
			if (found < 0) {
				return null;
			}
			slots[piece] = found;
			used |= 1 << found;
		}
		for (int slot = 0; slot < input.size(); slot++) {
			if ((used >> slot & 1) == 0 && !input.getItem(slot).isEmpty()) {
				return null;
			}
		}
		return slots;
	}

	/** Whether everything that lies there belongs to this recipe, even if some of it is still missing. */
	public boolean mayBecome(List<ItemStack> items) {
		int used = 0;
		for (ItemStack stack : items) {
			if (stack.isEmpty()) {
				continue;
			}
			int found = -1;
			for (int piece = 0; piece < pieces.size() && found < 0; piece++) {
				if ((used >> piece & 1) == 0 && pieces.get(piece).ingredient.test(stack)) {
					found = piece;
				}
			}
			if (found < 0) {
				return false;
			}
			used |= 1 << found;
		}
		return true;
	}

	@Override
	public boolean matches(Input input, Level level) {
		return match(input) != null;
	}

	@Override
	public ItemStack assemble(Input input) {
		ItemStack made = result.create();
		int[] slots = match(input);
		if (slots != null) {
			ItemStack first = input.getItem(slots[0]);
			for (DataComponentType<?> kept : KEPT) {
				copy(first, made, kept);
			}
		}
		return made;
	}

	private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> type) {
		T value = from.get(type);
		// Only what a player has added: the values that every such item has are left alone.
		if (value != null && !value.equals(from.getPrototype().get(type))) {
			to.set(type, value);
		}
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
	public RecipeSerializer<ForgingRecipe> getSerializer() {
		return ModRecipes.FORGING_SERIALIZER;
	}

	@Override
	public RecipeType<ForgingRecipe> getType() {
		return ModRecipes.FORGING;
	}

	@Override
	public PlacementInfo placementInfo() {
		return PlacementInfo.NOT_PLACEABLE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return ModRecipes.FORGING_CATEGORY;
	}
}
