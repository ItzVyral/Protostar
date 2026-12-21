package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.Identifier;

public final class ModBlockItemIds {
	public static final BlockItemId MACHINE_CASING = create("machine_casing");

	private ModBlockItemIds() {
	}

	private static BlockItemId create(String name) {
		Identifier id = Protostar.id(name);
		return BlockItemId.create(id, id);
	}
}
