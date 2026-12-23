package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.recipe.ForgingRecipe;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.registry.ModItems;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.HolderGetter;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/** The recipes of the stellar forge, written once: they feed both the game and the pages of the Observatory. */
final class Forging {
	/** @param tag when other mods may help */
	record Piece(@Nullable TagKey<Item> tag, Item shown, int count) {
	}

	record Work(List<Piece> pieces, Item result, int count, int laps, boolean doubled, Optional<StarStage> stage, Item bonus) {
		Work(List<Piece> pieces, Item result, int count, int laps, boolean doubled) {
			this(pieces, result, count, laps, doubled, Optional.empty(), ModItems.STAR_STEEL);
		}

		ForgingRecipe recipe(HolderGetter<Item> items) {
			return new ForgingRecipe(pieces.stream().map(piece -> new ForgingRecipe.Piece(piece.tag == null ? Ingredient.of(piece.shown) : Ingredient.of(items.getOrThrow(piece.tag)), piece.count)).toList(),
					new ItemStackTemplate(result, count), laps, doubled, stage, bonus);
		}
	}

	static final Map<String, Work> WORKS = new LinkedHashMap<>();

	static {
		WORKS.put("star_steel", new Work(List.of(piece(Items.NETHERITE_SCRAP, 1), new Piece(ConventionalItemTags.IRON_INGOTS, Items.IRON_INGOT, 4), piece(ModItems.STAR_AMPOULE, 1)), ModItems.STAR_STEEL, 2, 3, true));
		armor("stellar_helmet", Items.DIAMOND_HELMET, 3, ModItems.STELLAR_HELMET);
		armor("stellar_chestplate", Items.DIAMOND_CHESTPLATE, 5, ModItems.STELLAR_CHESTPLATE);
		armor("stellar_leggings", Items.DIAMOND_LEGGINGS, 4, ModItems.STELLAR_LEGGINGS);
		armor("stellar_boots", Items.DIAMOND_BOOTS, 3, ModItems.STELLAR_BOOTS);
		module(SuitModule.SAIL, 4, piece(Items.ELYTRA, 1), piece(Items.PHANTOM_MEMBRANE, 4), piece(ModItems.STAR_STEEL, 2));
		module(SuitModule.GAZE, 3, piece(Items.SPYGLASS, 1), piece(Items.ENDER_EYE, 1), piece(ModItems.STAR_STEEL, 1));
		module(SuitModule.TRAIL, 3, piece(Items.SHULKER_SHELL, 1), piece(ModItems.MAGNET, 4), piece(ModItems.STAR_STEEL, 1));
		module(SuitModule.IMPACT, 3, piece(Items.BREEZE_ROD, 2), piece(ModItems.STAR_STEEL, 2));
		WORKS.put("orbital_hammer", new Work(List.of(piece(ModItems.STAR_STEEL, 6), piece(Items.END_CRYSTAL, 1), piece(Items.BREEZE_ROD, 2), piece(ModItems.STAR_AMPOULE, 2)), ModItems.ORBITAL_HAMMER, 1, 5, false));
	}

	static {
		WORKS.put("exotic_matter", new Work(List.of(piece(ModItems.PLASMA_AMPOULE, 1), piece(Items.ENDER_PEARL, 2)), ModItems.EXOTIC_MATTER, 1, 3, false, Optional.of(StarStage.BLACK_HOLE), ModItems.EXOTIC_MATTER));
	}

	private Forging() {
	}

	private static Piece piece(ItemLike item, int count) {
		return new Piece(null, item.asItem(), count);
	}

	/** The diamond comes first: the new piece keeps its enchantments and its name. */
	private static void armor(String name, Item diamond, int steel, Item result) {
		WORKS.put(name, new Work(List.of(piece(diamond, 1), piece(ModItems.STAR_STEEL, steel), piece(ModItems.STAR_AMPOULE, 1)), result, 1, 4, false));
	}

	private static void module(SuitModule module, int laps, Piece... pieces) {
		WORKS.put(module.id(), new Work(List.of(pieces), ModItems.SUIT_MODULES.get(module), 1, laps, false));
	}
}
