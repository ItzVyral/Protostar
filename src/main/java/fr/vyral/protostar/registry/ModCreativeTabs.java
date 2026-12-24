package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.gadget.OrbitalHammerItem;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
	public static final CreativeModeTab MAIN = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Protostar.id("main"),
			FabricCreativeModeTab.builder()
					.icon(() -> new ItemStack(ModBlocks.FIREBOX_GENERATOR))
					.title(Component.translatable("itemGroup.protostar.main"))
					.displayItems((parameters, output) -> {
						output.accept(ModItems.STAR_CHART);
						output.accept(ModItems.TUNING_WRENCH);
						output.accept(ModBlocks.FIREBOX_GENERATOR);
						output.accept(ModBlocks.ROLLER_MILL);
						output.accept(ModBlocks.COIL_FURNACE);
						output.accept(ModBlocks.BATTERY);
						output.accept(ModBlocks.ENERGY_CABLE);
						output.accept(ModBlocks.HOSE_PUMP);
						output.accept(ModBlocks.ELECTROLYZER);
						output.accept(ModBlocks.CENTRIFUGE);
						output.accept(ModBlocks.OUTFALL);
						output.accept(ModBlocks.FLUID_TANK);
						output.accept(ModBlocks.FLUID_PIPE);
						output.accept(ModBlocks.MAGNETIC_RAIL);
						output.accept(ModBlocks.RESONANCE_SORTER);
						output.accept(ModItems.CONTAMINATED_WATER_BUCKET);
						output.accept(ModItems.LINK_TABLET);
						output.accept(ModItems.JETPACK);
						output.accept(ModItems.GRAVITY_GLOVE);
						output.accept(GravityGloveItem.charged());
						output.accept(ModItems.PLASMA_LANCE);
						output.accept(PlasmaLanceItem.charged());
						output.accept(ModBlocks.MACHINE_CASING);
						output.accept(ModBlocks.PLASMA_CORE);
						output.accept(ModBlocks.CHAMBER_PORT);
						output.accept(ModBlocks.CONFINEMENT_COIL);
						output.accept(ModBlocks.CHAMBER_GLASS);
						output.accept(ModBlocks.RADIATOR);
						output.accept(ModBlocks.WATER_JACKET);
						output.accept(ModBlocks.THERMOPILE);
						output.accept(ModBlocks.STAR_ANCHOR);
						output.accept(ModBlocks.PYLON_MAST);
						output.accept(ModBlocks.PYLON_HEAD);
						output.accept(ModBlocks.STAR_LENS);
						output.accept(ModBlocks.STAR_FORGE);
						ModItems.SEEDS.values().forEach(output::accept);
						output.accept(ModItems.EXOTIC_MATTER);
						output.accept(ModItems.QUASAR_SHARD);
						output.accept(ModBlocks.DOME_CORE);
						output.accept(ModBlocks.DOME_SOCKET);
						output.accept(ModItems.DOME_RIB);
						output.accept(ModItems.DOME_CANNON);
						output.accept(ModItems.HELM);
						output.accept(ModBlocks.GATE_CORE);
						output.accept(ModBlocks.GATE_CLAW);
						output.accept(ModItems.SPACE_THREAD);
						output.accept(ModItems.STAR_STEEL);
						output.accept(ModItems.STAR_AMPOULE);
						output.accept(ModItems.STELLAR_HELMET);
						output.accept(ModItems.STELLAR_CHESTPLATE);
						output.accept(ModItems.STELLAR_LEGGINGS);
						output.accept(ModItems.STELLAR_BOOTS);
						ModItems.SUIT_MODULES.values().forEach(output::accept);
						output.accept(ModItems.ORBITAL_HAMMER);
						output.accept(OrbitalHammerItem.charged());
						output.accept(ModItems.EMPTY_AMPOULE);
						output.accept(ModItems.PLASMA_AMPOULE);
						output.accept(ModItems.COPPER_COIL);
						output.accept(ModItems.MAGNET);
						ModItems.MODULES.values().forEach(output::accept);
						output.accept(ModBlocks.ASH);
						output.accept(ModBlocks.PALE_STONE);
						output.accept(ModBlocks.TORN_ROCK);
						output.accept(ModBlocks.BLACK_GLASS);
						output.accept(ModBlocks.GLOWING_VEIN);
						output.accept(ModItems.IRON_DUST);
						output.accept(ModItems.COPPER_DUST);
						output.accept(ModItems.GOLD_DUST);
					})
					.build());

	private ModCreativeTabs() {
	}

	public static void initialize() {
	}
}
