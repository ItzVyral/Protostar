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
	public static final BlockItemId OUTFALL = create("outfall");
	public static final BlockItemId MAGNETIC_RAIL = create("magnetic_rail");
	public static final BlockItemId RESONANCE_SORTER = create("resonance_sorter");
	public static final BlockItemId PLASMA_CORE = create("plasma_core");
	public static final BlockItemId CHAMBER_PORT = create("chamber_port");
	public static final BlockItemId CONFINEMENT_COIL = create("confinement_coil");
	public static final BlockItemId CHAMBER_GLASS = create("chamber_glass");
	public static final BlockItemId RADIATOR = create("radiator");
	public static final BlockItemId WATER_JACKET = create("water_jacket");
	public static final BlockItemId THERMOPILE = create("thermopile");
	public static final BlockItemId STAR_ANCHOR = create("star_anchor");
	public static final BlockItemId PYLON_MAST = create("pylon_mast");
	public static final BlockItemId PYLON_HEAD = create("pylon_head");
	public static final BlockItemId STAR_LENS = create("star_lens");
	public static final BlockItemId STAR_FORGE = create("star_forge");

	public static final BlockItemId GATE_CORE = create("gate_core");
	public static final BlockItemId GATE_CLAW = create("gate_claw");
	public static final BlockItemId DOME_CORE = create("dome_core");
	public static final BlockItemId DOME_SOCKET = create("dome_socket");
	public static final BlockItemId ASH = create("ash");
	public static final BlockItemId PALE_STONE = create("pale_stone");
	public static final BlockItemId TORN_ROCK = create("torn_rock");
	public static final BlockItemId BLACK_GLASS = create("black_glass");
	public static final BlockItemId GLOWING_VEIN = create("glowing_vein");

	public static final List<BlockItemId> ALL = List.of(MACHINE_CASING, FIREBOX_GENERATOR, ROLLER_MILL, COIL_FURNACE, BATTERY, ENERGY_CABLE, FLUID_TANK, FLUID_PIPE,
			HOSE_PUMP, ELECTROLYZER, CENTRIFUGE, OUTFALL, MAGNETIC_RAIL, RESONANCE_SORTER,
			PLASMA_CORE, CHAMBER_PORT, CONFINEMENT_COIL, CHAMBER_GLASS, RADIATOR, WATER_JACKET, THERMOPILE,
			STAR_ANCHOR, PYLON_MAST, PYLON_HEAD, STAR_LENS, STAR_FORGE, GATE_CORE, GATE_CLAW, DOME_CORE, DOME_SOCKET, ASH, PALE_STONE, TORN_ROCK, BLACK_GLASS, GLOWING_VEIN);

	private ModBlockItemIds() {
	}

	private static BlockItemId create(String name) {
		Identifier id = Protostar.id(name);
		return BlockItemId.create(id, id);
	}
}
