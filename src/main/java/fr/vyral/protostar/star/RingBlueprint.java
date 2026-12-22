package fr.vyral.protostar.star;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** The plan of the ring: an anchor, and eight pylons far enough for a whole base to stand between them. */
public final class RingBlueprint {
	public static final Part ANCHOR = Part.of("anchor", ModBlocks.STAR_ANCHOR);
	public static final Part FOOT = Part.of("foot", ModBlocks.MACHINE_CASING);
	public static final Part COIL = Part.of("coil", ModBlocks.CONFINEMENT_COIL);
	public static final Part MAST = Part.of("mast", ModBlocks.PYLON_MAST);
	public static final Part HEAD = Part.of("head", ModBlocks.PYLON_HEAD);
	/** The parts fly to their place from any point of the ring. */
	private static final double PLACING_RANGE = 40;
	/** From the foot to the head. */
	private static final List<Part> PYLON = List.of(FOOT, COIL, MAST, MAST, COIL, MAST, MAST, COIL, HEAD);

	/** Layer by layer, and in each layer the pylons in their order. The anchor comes first. */
	public static final Blueprint PLAN = plan();

	private RingBlueprint() {
	}

	private static Blueprint plan() {
		List<Blueprint.Cell> cells = new ArrayList<>();
		cells.add(new Blueprint.Cell(BlockPos.ZERO, ANCHOR));
		for (int height = 0; height < Pylons.HEIGHT; height++) {
			for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
				cells.add(new Blueprint.Cell(BlockPos.ZERO.offset(Pylons.FEET.get(pylon)).above(height), PYLON.get(height)));
			}
		}
		return new Blueprint("confinement_ring", PLACING_RANGE, cells);
	}

	/** The place in the plan of one block of a pylon. */
	public static int cell(int pylon, int height) {
		return 1 + height * Pylons.COUNT + pylon;
	}
}
