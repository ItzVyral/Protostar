package fr.vyral.protostar.gate;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.Map;

/** The plan of a gate: a floor of magnets, and four claws that hold nothing yet. */
public final class GateBlueprint {
	private static final double PLACING_RANGE = 9;
	public static final Part CORE = Part.of("core", ModBlocks.GATE_CORE);
	public static final Part PORT = Part.of("port", ModBlocks.CHAMBER_PORT);
	public static final Part CLAW = Part.of("claw", ModBlocks.GATE_CLAW);

	public static final Blueprint PLAN = Blueprint.of("gate", PLACING_RANGE, 'K',
			Map.of('H', Part.of("casing", ModBlocks.MACHINE_CASING), 'P', PORT, 'C', Part.of("coil", ModBlocks.CONFINEMENT_COIL), 'M', Part.of("mast", ModBlocks.PYLON_MAST), 'W', CLAW, 'K', CORE, ' ', Part.EMPTY),
			new String[] {
					"MHPHM",
					"HCCCH",
					"PCKCP",
					"HCCCH",
					"MHPHM"},
			new String[] {
					"M...M",
					".   .",
					".   .",
					".   .",
					"M...M"},
			new String[] {
					"M...M",
					".   .",
					".   .",
					".   .",
					"M...M"},
			new String[] {
					"W...W",
					".   .",
					".   .",
					".   .",
					"W...W"});

	private GateBlueprint() {
	}
}
