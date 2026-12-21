package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
	/** Dusts that smelt back into a metal ingot. */
	public static final TagKey<Item> METAL_DUSTS = TagKey.create(Registries.ITEM, Protostar.id("metal_dusts"));

	private ModTags() {
	}
}
