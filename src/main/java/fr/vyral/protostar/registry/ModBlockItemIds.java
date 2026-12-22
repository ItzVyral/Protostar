package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import java.util.List;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.Identifier;

public final class ModBlockItemIds {
	public static final BlockItemId MACHINE_CASING = create("machine_casing");
	public static final BlockItemId FIREBOX_GENERATOR = create("firebox_generator");
	public static final BlockItemId ROLLER_MILL = create("roller_mill");
	public static final BlockItemId COIL_FURNACE = create("coil_furnace");
	public static final BlockItemId BATTERY = create("battery");
	public static final BlockItemId ENERGY_CABLE = create("energy_cable");
	public static final BlockItemId FLUID_TANK = create("fluid_tank");
	public static final BlockItemId FLUID_PIPE = create("fluid_pipe");
	public static final BlockItemId HOSE_PUMP = create("hose_pump");
	public static final BlockItemId ELECTROLYZER = create("electrolyzer");
	public static final BlockItemId CENTRIFUGE = create("centrifuge");
	public static final BlockItemId MAGNETIC_RAIL = create("magnetic_rail");
	public static final BlockItemId RESONANCE_SORTER = create("resonance_sorter");

	public static final List<BlockItemId> ALL = List.of(MACHINE_CASING, FIREBOX_GENERATOR, ROLLER_MILL, COIL_FURNACE, BATTERY, ENERGY_CABLE, FLUID_TANK, FLUID_PIPE,
			HOSE_PUMP, ELECTROLYZER, CENTRIFUGE, MAGNETIC_RAIL, RESONANCE_SORTER);

	private ModBlockItemIds() {
	}

	private static BlockItemId create(String name) {
		Identifier id = Protostar.id(name);
		return BlockItemId.create(id, id);
	}
}
