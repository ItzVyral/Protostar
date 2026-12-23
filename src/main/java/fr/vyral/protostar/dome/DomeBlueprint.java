package fr.vyral.protostar.dome;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;

/** The plan of the dome, around its console: the anchor right below it, and eight feet. All the rest unfolds by itself. */
public final class DomeBlueprint {
	public static final Part CORE = Part.of("dome_core", ModBlocks.DOME_CORE);
	public static final Part ANCHOR = Part.of("anchor", ModBlocks.STAR_ANCHOR);
	public static final Part BASE = Part.of("foot", ModBlocks.MACHINE_CASING);
	public static final Part COIL = Part.of("coil", ModBlocks.CONFINEMENT_COIL);
	public static final Part MAST = Part.of("mast", ModBlocks.PYLON_MAST);
	public static final Part SOCKET = Part.of("dome_socket", ModBlocks.DOME_SOCKET);
	/** From one foot to its neighbours, nearly. */
	private static final double PLACING_RANGE = 48;
	/** Above the nine blocks of its base. */
	private static final List<Part> COLUMN = List.of(COIL, MAST, MAST, MAST, MAST, COIL, SOCKET);

	public static final Blueprint PLAN = plan();

	private DomeBlueprint() {
	}

	private static Blueprint plan() {
		List<Blueprint.Cell> cells = new ArrayList<>();
		cells.add(new Blueprint.Cell(BlockPos.ZERO, CORE));
		cells.add(new Blueprint.Cell(BlockPos.ZERO.below(), ANCHOR));
		for (int side = 0; side < DomeShape.SIDES; side++) {
			BlockPos foot = foot(side);
			for (BlockPos base : BlockPos.betweenClosed(foot.offset(-1, 0, -1), foot.offset(1, 0, 1))) {
				cells.add(new Blueprint.Cell(base.immutable(), BASE));
			}
			for (int height = 0; height < COLUMN.size(); height++) {
				cells.add(new Blueprint.Cell(foot.above(height + 1), COLUMN.get(height)));
			}
		}
		cells.sort(Comparator.comparingInt(cell -> cell.offset().getY()));
		return new Blueprint("dome", PLACING_RANGE, cells);
	}

	/** The middle of the base of one foot, seen from the console. */
	public static BlockPos foot(int side) {
		return BlockPos.ZERO.offset(DomeShape.FEET.get(side)).below();
	}

	public static BlockPos socket(int side) {
		return foot(side).above(DomeShape.SOCKET);
	}
}
