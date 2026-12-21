package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
	public static final CreativeModeTab MAIN = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Protostar.id("main"),
			FabricCreativeModeTab.builder()
					.icon(() -> new ItemStack(ModBlocks.MACHINE_CASING))
					.title(Component.translatable("itemGroup.protostar.main"))
					.displayItems((parameters, output) -> output.accept(ModBlocks.MACHINE_CASING))
					.build());

	private ModCreativeTabs() {
	}

	public static void initialize() {
	}
}
