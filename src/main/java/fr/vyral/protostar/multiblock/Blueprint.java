package fr.vyral.protostar.multiblock;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * The plan of a multiblock, drawn as layers of letters around its core. Only the drawn cells matter: a wide ring of
 * pylons costs no more than a small room. The plan looks the same from its four sides, so it has no orientation.
 */
public final class Blueprint {
	/**
	 * @param offset  from the core
	 * @param outward the side of the block that looks away from the core
	 */
	public record Cell(BlockPos offset, Part part, Direction outward) {
		public Cell(BlockPos offset, Part part) {
			this(offset, part, outwardOf(offset));
		}
	}

	private final String id;
	private final double placingRange;
	private final List<Cell> cells;
	private final Long2ObjectMap<Cell> byOffset = new Long2ObjectOpenHashMap<>();
	private final int reach;
	private final int bottom;
	private final int top;

	/**
	 * @param id           for the pages of the Observatory
	 * @param placingRange how far from the player a part flies to its place, in blocks
	 * @param cells        from the lowest layer to the highest one
	 */
	public Blueprint(String id, double placingRange, List<Cell> cells) {
		this.id = id;
		this.placingRange = placingRange;
		this.cells = List.copyOf(cells);
		int farthest = 0;
		int lowest = 0;
		int highest = 0;
		for (Cell cell : cells) {
			byOffset.put(cell.offset.asLong(), cell);
			farthest = Math.max(farthest, Math.max(Math.abs(cell.offset.getX()), Math.abs(cell.offset.getZ())));
			lowest = Math.min(lowest, cell.offset.getY());
			highest = Math.max(highest, cell.offset.getY());
		}
		reach = farthest;
		bottom = lowest;
		top = highest;
	}

	/**
	 * Reads the layers from the bottom to the top, each one as rows from north to south. A dot is a cell that does not
	 * belong to the plan, and the letter of the core gives the origin.
	 */
	public static Blueprint of(String id, double placingRange, char core, Map<Character, Part> parts, String[]... layers) {
		BlockPos origin = find(core, layers);
		List<Cell> cells = new ArrayList<>();
		for (int y = 0; y < layers.length; y++) {
			for (int z = 0; z < layers[y].length; z++) {
				for (int x = 0; x < layers[y][z].length(); x++) {
					char letter = layers[y][z].charAt(x);
					if (letter != '.') {
						BlockPos offset = new BlockPos(x, y, z).subtract(origin);
						Part part = parts.get(letter);
						if (part == null) {
							throw new IllegalArgumentException("No part for the letter " + letter);
						}
						cells.add(new Cell(offset, part));
					}
				}
			}
		}
		return new Blueprint(id, placingRange, cells);
	}

	private static BlockPos find(char core, String[][] layers) {
		for (int y = 0; y < layers.length; y++) {
			for (int z = 0; z < layers[y].length; z++) {
				int x = layers[y][z].indexOf(core);
				if (x >= 0) {
					return new BlockPos(x, y, z);
				}
			}
		}
		throw new IllegalArgumentException("No core in the plan");
	}

	/** Up or down right above and below the core, otherwise the horizontal side that is the farthest from it. */
	private static Direction outwardOf(BlockPos offset) {
		if (offset.getX() == 0 && offset.getZ() == 0) {
			return offset.getY() < 0 ? Direction.DOWN : Direction.UP;
		}
		if (Math.abs(offset.getX()) > Math.abs(offset.getZ())) {
			return offset.getX() < 0 ? Direction.WEST : Direction.EAST;
		}
		return offset.getZ() < 0 ? Direction.NORTH : Direction.SOUTH;
	}

	public String id() {
		return id;
	}

	public double placingRange() {
		return placingRange;
	}

	/** From the lowest layer to the highest one, which is the order in which a player builds. */
	public List<Cell> cells() {
		return cells;
	}

	public @Nullable Cell at(BlockPos offset) {
		return byOffset.get(offset.asLong());
	}

	/** The cell that a position in the world belongs to, seen from a core. */
	public @Nullable Cell at(BlockPos core, BlockPos pos) {
		int x = pos.getX() - core.getX();
		int y = pos.getY() - core.getY();
		int z = pos.getZ() - core.getZ();
		return Math.abs(x) > reach || Math.abs(z) > reach || y < bottom || y > top ? null : byOffset.get(BlockPos.asLong(x, y, z));
	}

	/** The greatest horizontal distance between the core and a cell. */
	public int reach() {
		return reach;
	}

	public int bottom() {
		return bottom;
	}

	public int top() {
		return top;
	}
}
