package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.network.Cluster;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Compares the world with a plan. Everything is looked at once, then a few cells per tick: a part that vanishes
 * without a word, for instance through a command, is noticed within a second. Never loads a chunk.
 */
public final class StructureCheck {
	private static final int CELLS_PER_TICK = 4;

	public enum Result {
		COMPLETE, BROKEN,
		/** Some cells are in a chunk that sleeps, and no other one is known to be wrong. */
		UNKNOWN
	}

	private final List<Blueprint.Cell> cells;
	private final BlockPos core;
	/** What was last seen in each cell, or null in a sleeping chunk. */
	private final @Nullable Block[] seen;
	private final boolean[] right;
	private int wrong;
	private int unknown;
	private int next;
	private boolean scanned;

	public StructureCheck(Blueprint blueprint, BlockPos core) {
		this.cells = blueprint.cells();
		this.core = core;
		this.seen = new Block[cells.size()];
		this.right = new boolean[cells.size()];
		forget();
	}

	/** Everything will be looked at again. */
	public void forget() {
		Arrays.fill(seen, null);
		Arrays.fill(right, false);
		wrong = 0;
		unknown = cells.size();
		scanned = false;
	}

	/** Returns whether something changed since the last call. */
	public boolean tick(ServerLevel level) {
		boolean changed = !scanned;
		int count = scanned ? CELLS_PER_TICK : cells.size();
		scanned = true;
		for (int left = count; left > 0; left--) {
			changed |= look(level, next);
			next = (next + 1) % cells.size();
		}
		return changed;
	}

	/** Looks at one position at once. Returns whether something changed. */
	public boolean look(ServerLevel level, BlockPos pos) {
		for (int index = 0; index < cells.size(); index++) {
			if (core.offset(cells.get(index).offset()).equals(pos)) {
				return look(level, index);
			}
		}
		return false;
	}

	private boolean look(ServerLevel level, int index) {
		Blueprint.Cell cell = cells.get(index);
		BlockPos pos = core.offset(cell.offset());
		BlockState state = Cluster.isPresent(level, pos) ? level.getBlockState(pos) : null;
		Block block = state == null ? null : state.getBlock();
		boolean fits = state != null && cell.part().accepts(state);
		if (block == seen[index] && fits == right[index]) {
			return false;
		}
		wrong += (block != null && !fits ? 1 : 0) - (seen[index] != null && !right[index] ? 1 : 0);
		unknown += (block == null ? 1 : 0) - (seen[index] == null ? 1 : 0);
		seen[index] = block;
		right[index] = fits;
		return true;
	}

	public Result result() {
		return wrong > 0 ? Result.BROKEN : unknown > 0 ? Result.UNKNOWN : Result.COMPLETE;
	}

	/** How many cells are empty, taken by something else, or in the way. */
	public int missing() {
		return wrong;
	}

	/** How many parts are this block. */
	public int count(Block block) {
		int count = 0;
		for (int index = 0; index < seen.length; index++) {
			if (seen[index] == block && right[index]) {
				count++;
			}
		}
		return count;
	}
}
