package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/**
 * The stars of the Observatory, written once: they become advancements (the progress of each player, kept by the game)
 * and the map drawn on the client. A star is lit by holding an item, or by an event of a machine.
 */
final class Stars {
	record Star(String name, int x, int y, Item icon, @Nullable String event, boolean goal, @Nullable String recipe, List<String> parents) {
		String path() {
			return "spark/" + name;
		}
	}

	/** Together they draw a flame. */
	static final List<Star> SPARK = List.of(
			held("casing", 82, 112, ModBlocks.MACHINE_CASING, "machine_casing", "root"),
			held("coil", 138, 112, ModItems.COPPER_COIL, "copper_coil", "root"),
			held("generator", 110, 96, ModBlocks.FIREBOX_GENERATOR, "firebox_generator", "casing", "coil"),
			event("hot", 66, 88, ModBlocks.FIREBOX_GENERATOR, "firebox_hot", false, null, "generator"),
			held("cable", 154, 88, ModBlocks.ENERGY_CABLE, "energy_cable", "generator"),
			held("mill", 96, 72, ModBlocks.ROLLER_MILL, "roller_mill", "generator"),
			event("dust", 78, 52, ModItems.IRON_DUST, "ore_milled", false, null, "mill"),
			held("furnace", 130, 66, ModBlocks.COIL_FURNACE, "coil_furnace", "generator"),
			event("doubled", 110, 20, net.minecraft.world.item.Items.IRON_INGOT, "dust_smelted", true, null, "dust", "furnace"),
			held("battery", 178, 66, ModBlocks.BATTERY, "battery", "cable"),
			event("full", 168, 40, ModBlocks.BATTERY, "battery_full", false, null, "battery"),
			event("tuned", 42, 66, ModItems.TUNING_WRENCH, "side_tuned", false, "tuning_wrench", "casing"),
			event("module", 52, 40, ModItems.MODULES.get(UpgradeType.SPEED), "module_installed", false, "speed_module", "mill"));

	static final Star ROOT = new Star("root", 110, 130, ModItems.STAR_CHART, null, false, "star_chart", List.of());

	private Stars() {
	}

	private static Star held(String name, int x, int y, ItemLike item, String recipe, String... parents) {
		return new Star(name, x, y, item.asItem(), null, false, recipe, List.of(parents));
	}

	private static Star event(String name, int x, int y, ItemLike icon, String event, boolean goal, @Nullable String recipe, String... parents) {
		return new Star(name, x, y, icon.asItem(), event, goal, recipe, List.of(parents));
	}
}
