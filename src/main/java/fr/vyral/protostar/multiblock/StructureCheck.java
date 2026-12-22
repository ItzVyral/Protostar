package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.network.Cluster;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Compares the world with a plan. Everything is looked at once, then a few cells per tick: whatever its size, a part
 * that vanishes without a word, for instance through a command, is noticed within a second. Never loads a chunk.
 */
public final class StructureCheck {
	private static final int FEWEST_PER_TICK = 4;
	private static final int TICKS_FOR_ALL = 20;

	public enum Result {
		COMPLETE, BROKEN,
		/** Some cells are in a chunk that sleeps, and no other one is known to be wrong. */
		UNKNOWN
	}

	private final List<Blueprint.Cell> cells;
	private final BlockPos core;
	private final Long2IntMap indexes = new Long2IntOpenHashMap();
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
		indexes.defaultReturnValue(-1);
		for (int index = 0; index < cells.size(); index++) {
			indexes.put(core.offset(cells.get(index).offset()).asLong(), index);
		}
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
		int count = scanned ? Math.min(cells.size(), Math.max(FEWEST_PER_TICK, Math.ceilDiv(cells.size(), TICKS_FOR_ALL))) : cells.size();
		scanned = true;
		for (int left = count; left > 0; left--) {
			changed |= look(level, next);
			next = (next + 1) % cells.size();
		}
		return changed;
	}

	/** Looks at one position at once. Returns whether something changed. */
	public boolean look(ServerLevel level, BlockPos pos) {
		int index = indexes.get(pos.asLong());
		return index >= 0 && look(level, index);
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

	/** Whether a part of it sleeps, even when another part is known to be wrong. */
	public boolean anyUnknown() {
		return unknown > 0;
	}

	/** Whether the cell at this place of the plan was right when it was last seen. */
	public boolean fits(int index) {
		return right[index];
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
