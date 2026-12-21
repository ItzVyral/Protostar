package fr.vyral.protostar;

import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModCreativeTabs;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Protostar implements ModInitializer {
	public static final String MOD_ID = "protostar";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModBlocks.initialize();
		ModCreativeTabs.initialize();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
