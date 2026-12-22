package fr.vyral.protostar.plasma;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.Map;

/** The plan of the plasma chamber: a floor of magnets, a window at eye level, and a crown of coolers. */
public final class ChamberBlueprint {
	/** A little more than the reach of an arm: the far side of the chamber must stay within range. */
	private static final double PLACING_RANGE = 9;
	public static final Part CASING = Part.of("casing", ModBlocks.MACHINE_CASING);
	public static final Part PORT = Part.of("port", ModBlocks.CHAMBER_PORT);
	public static final Part COIL = Part.of("coil", ModBlocks.CONFINEMENT_COIL);
	public static final Part GLASS = Part.paneOf("glass", ModBlocks.CHAMBER_GLASS);
	public static final Part CORE = Part.of("core", ModBlocks.PLASMA_CORE);
	/** The choice that makes each chamber different. Plain casing is allowed, and cools nothing. */
	public static final Part SOCKET = Part.choiceOf("socket", ModBlocks.RADIATOR, ModBlocks.WATER_JACKET, ModBlocks.THERMOPILE, ModBlocks.MACHINE_CASING);

	public static final Blueprint PLAN = Blueprint.of("plasma_chamber", PLACING_RANGE, 'K',
			Map.of('H', CASING, 'P', PORT, 'C', COIL, 'G', GLASS, 'K', CORE, 'S', SOCKET, ' ', Part.EMPTY),
			new String[] {
					".HPH.",
					"HCCCH",
					"PCPCP",
					"HCCCH",
					".HPH."},
			new String[] {
					".GGG.",
					"G   G",
					"G K G",
					"G   G",
					".GGG."},
			new String[] {
					".SSS.",
					"SGGGS",
					"SGPGS",
					"SGGGS",
					".SSS."});

	private ChamberBlueprint() {
	}
}
