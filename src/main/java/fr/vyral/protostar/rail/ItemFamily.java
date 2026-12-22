package fr.vyral.protostar.rail;

import java.util.Locale;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** Groups of items that a sorter can recognise from a single example. Made of common tags, so the items of other mods fit in. */
public enum ItemFamily {
	RAW_MATERIALS(ConventionalItemTags.RAW_MATERIALS),
	ORES(ConventionalItemTags.ORES),
	DUSTS(ConventionalItemTags.DUSTS),
	INGOTS(ConventionalItemTags.INGOTS),
	NUGGETS(ConventionalItemTags.NUGGETS),
	GEMS(ConventionalItemTags.GEMS),
	COALS(ItemTags.COALS),
	STORAGE_BLOCKS(ConventionalItemTags.STORAGE_BLOCKS),
	LOGS(ItemTags.LOGS),
	PLANKS(ItemTags.PLANKS),
	SAPLINGS(ItemTags.SAPLINGS),
	LEAVES(ItemTags.LEAVES),
	STONES(ConventionalItemTags.STONES),
	COBBLESTONES(ConventionalItemTags.COBBLESTONES),
	SANDS(ConventionalItemTags.SANDS),
	GLASS(ConventionalItemTags.GLASS_BLOCKS),
	WOOL(ItemTags.WOOL),
	DYES(ConventionalItemTags.DYES),
	FOODS(ConventionalItemTags.FOODS),
	SEEDS(ConventionalItemTags.SEEDS),
	CROPS(ConventionalItemTags.CROPS),
	FLOWERS(ConventionalItemTags.FLOWERS),
	TOOLS(ConventionalItemTags.TOOLS),
	ARMORS(ConventionalItemTags.ARMORS);

	private static final ItemFamily[] VALUES = values();
	private final TagKey<Item> tag;

	ItemFamily(TagKey<Item> tag) {
		this.tag = tag;
	}

	/** The first family of an item, or null when it stands alone. */
	public static @Nullable ItemFamily of(Item item) {
		return of(item.builtInRegistryHolder());
	}

	public static @Nullable ItemFamily of(Holder<Item> item) {
		for (ItemFamily family : VALUES) {
			if (item.is(family.tag)) {
				return family;
			}
		}
		return null;
	}

	/** Cheaper than finding the family of an item, since most of them are not even in the tag. */
	boolean isThatOf(Item item) {
		return item.builtInRegistryHolder().is(tag) && of(item) == this;
	}

	public Component title() {
		return Component.translatable("family.protostar." + name().toLowerCase(Locale.ROOT));
	}
}
