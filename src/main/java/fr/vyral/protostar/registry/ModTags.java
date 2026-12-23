package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModTags {
	/** Dusts that smelt back into a metal ingot. */
	public static final TagKey<Item> METAL_DUSTS = TagKey.create(Registries.ITEM, Protostar.id("metal_dusts"));
	/** Blocks that the gravity glove must leave where they are. */
	public static final TagKey<Block> GLOVE_IMMUNE_BLOCKS = TagKey.create(Registries.BLOCK, Protostar.id("glove_immune"));
	/** Creatures too strong for the gravity glove, starting with the bosses. */
	public static final TagKey<EntityType<?>> GLOVE_IMMUNE_CREATURES = TagKey.create(Registries.ENTITY_TYPE, Protostar.id("glove_immune"));
	/** Next to a spoiled water, they set it on fire. Those that can be put out only count when they burn. */
	public static final TagKey<Block> LIGHTS_WATER = TagKey.create(Registries.BLOCK, Protostar.id("lights_water"));
	/** What can be struck at a spoiled water. */
	public static final TagKey<Item> STRIKES_WATER = TagKey.create(Registries.ITEM, Protostar.id("strikes_water"));
	/** Whoever holds one of these is warned by the smell. */
	public static final TagKey<Item> FLAMES_IN_HAND = TagKey.create(Registries.ITEM, Protostar.id("flames_in_hand"));
	/** What a click on a battery fills. */
	public static final TagKey<Item> CHARGEABLE = TagKey.create(Registries.ITEM, Protostar.id("chargeable"));
	/** Plain stone: the plasma lance makes it vanish. */
	public static final TagKey<Block> LANCE_VAPORIZES = TagKey.create(Registries.BLOCK, Protostar.id("lance_vaporizes"));
	/** What the plasma lance melts and cooks. It only blackens the rest. */
	public static final TagKey<Block> LANCE_MELTS = TagKey.create(Registries.BLOCK, Protostar.id("lance_melts"));

	/** Creatures that a star spits back, on top of those that belong to somebody. */
	/** Never goes through a gate. */
	public static final TagKey<EntityType<?>> GATE_IMMUNE = TagKey.create(Registries.ENTITY_TYPE, Protostar.id("gate_immune"));
	public static final TagKey<EntityType<?>> STAR_SPITS_CREATURES = TagKey.create(Registries.ENTITY_TYPE, Protostar.id("star_spits"));
	/** Items that a star spits back, on top of those that hold something. */
	public static final TagKey<Item> STAR_SPITS_ITEMS = TagKey.create(Registries.ITEM, Protostar.id("star_spits"));

	/** What is made of star steel for somebody, and remembers a star. */
	public static final TagKey<Item> STELLAR = TagKey.create(Registries.ITEM, Protostar.id("stellar"));
	public static final TagKey<Item> STAR_STEEL = TagKey.create(Registries.ITEM, Protostar.id("star_steel"));
	/** The skin of the land, that the orbital hammer clears on top of what the lance melts. */
	public static final TagKey<Block> HAMMER_CLEARS = TagKey.create(Registries.BLOCK, Protostar.id("hammer_clears"));
	/** What proves that somebody lives there: the orbital hammer then leaves the ground alone. */
	public static final TagKey<Block> BUILT = TagKey.create(Registries.BLOCK, Protostar.id("built"));

	private ModTags() {
	}
}
