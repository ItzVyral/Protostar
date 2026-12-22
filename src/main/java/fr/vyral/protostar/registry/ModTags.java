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
	/** What a click on a battery fills. */
	public static final TagKey<Item> CHARGEABLE = TagKey.create(Registries.ITEM, Protostar.id("chargeable"));
	/** Plain stone: the plasma lance makes it vanish. */
	public static final TagKey<Block> LANCE_VAPORIZES = TagKey.create(Registries.BLOCK, Protostar.id("lance_vaporizes"));
	/** What the plasma lance melts and cooks. It only blackens the rest. */
	public static final TagKey<Block> LANCE_MELTS = TagKey.create(Registries.BLOCK, Protostar.id("lance_melts"));

	/** Creatures that a star spits back, on top of those that belong to somebody. */
	public static final TagKey<EntityType<?>> STAR_SPITS_CREATURES = TagKey.create(Registries.ENTITY_TYPE, Protostar.id("star_spits"));
	/** Items that a star spits back, on top of those that hold something. */
	public static final TagKey<Item> STAR_SPITS_ITEMS = TagKey.create(Registries.ITEM, Protostar.id("star_spits"));

	private ModTags() {
	}
}
