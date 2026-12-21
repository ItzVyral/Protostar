package fr.vyral.protostar.cable;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

/**
 * Cables that touch each other. A network stores no energy: each tick it moves energy straight from the
 * generators to the machines, then sends what is left to the batteries. Cutting a cable can lose nothing.
 */
public final class CableNetwork {
	/** Energy that a whole network can carry per tick. */
	public static final long THROUGHPUT = 160;
	/** The light must be steady for this long before it changes, so that a cable never flickers. */
	private static final int FLOW_DELAY = 15;

	private final ServerLevel level;
	private final LongSet cables = new LongOpenHashSet();
	private final LongSet dirtyCables = new LongOpenHashSet();
	private final Long2ObjectMap<List<Endpoint>> endpointsByCable = new Long2ObjectOpenHashMap<>();
	private final List<Endpoint> endpoints = new ArrayList<>();
	private final Budget budget = new Budget();
	private int rotation;

	private Flow flow = Flow.NONE;
	private Flow candidateFlow = Flow.NONE;
	private int candidateAge;
	private float averageMoved;
	private boolean flowUnknown = true;
	private @Nullable LongArrayFIFOQueue wave;

	private record Endpoint(BlockPos pos, long cable, EnergyStorage storage) {
	}

	private record EndpointKey(BlockPos pos, boolean takes, boolean gives) {
	}

	/** What may still pass this tick. Takes part in transactions, since other mods can push at any time. */
	private static final class Budget extends SnapshotParticipant<Long> {
		private long left = THROUGHPUT;

		@Override
		protected Long createSnapshot() {
			return left;
		}

		@Override
		protected void readSnapshot(Long snapshot) {
			left = snapshot;
		}
	}

	CableNetwork(ServerLevel level) {
		this.level = level;
	}

	// ---- Shape

	LongSet cables() {
		return cables;
	}

	void add(long cable) {
		cables.add(cable);
		dirtyCables.add(cable);
		flowUnknown = true;
		wave = null;
	}

	void neighbourChanged(long cable) {
		dirtyCables.add(cable);
	}

	private void refreshEndpoints() {
		for (LongIterator iterator = dirtyCables.iterator(); iterator.hasNext(); ) {
			long cable = iterator.nextLong();
			List<Endpoint> found = findEndpoints(cable);
			if (found.isEmpty()) {
				endpointsByCable.remove(cable);
			} else {
				endpointsByCable.put(cable, found);
			}
		}
		dirtyCables.clear();
		endpoints.clear();
		Set<EndpointKey> seen = new HashSet<>();
		for (List<Endpoint> list : endpointsByCable.values()) {
			for (Endpoint endpoint : list) {
				// A machine touched by two cables counts once, unless its sides do different things.
				if (seen.add(new EndpointKey(endpoint.pos, endpoint.storage.supportsInsertion(), endpoint.storage.supportsExtraction()))) {
					endpoints.add(endpoint);
				}
			}
		}
	}

	private List<Endpoint> findEndpoints(long cable) {
		List<Endpoint> found = new ArrayList<>(2);
		BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
		for (Direction side : Direction.values()) {
			neighbour.set(cable).move(side);
			if (cables.contains(neighbour.asLong()) || !level.isLoaded(neighbour)) {
				continue;
			}
			BlockState state = level.getBlockState(neighbour);
			if (state.isAir() || state.getBlock() instanceof CableBlock) {
				continue;
			}
			EnergyStorage storage = EnergyStorage.SIDED.find(level, neighbour, state, null, side.getOpposite());
			if (storage != null) {
				found.add(new Endpoint(neighbour.immutable(), cable, storage));
			}
		}
		return found;
	}

	// ---- Energy

	void tick() {
		if (!dirtyCables.isEmpty()) {
			refreshEndpoints();
		}
		boolean starved = false;
		if (!endpoints.isEmpty()) {
			starved = distribute();
		}
		updateFlow(THROUGHPUT - budget.left, starved && budget.left == 0);
		budget.left = THROUGHPUT;
	}

	/** Returns whether a machine asked for more than it got. */
	private boolean distribute() {
		List<Endpoint> producers = new ArrayList<>();
		List<Endpoint> consumers = new ArrayList<>();
		List<Endpoint> batteries = new ArrayList<>();
		// Start from another machine each tick, so that rounding never favours the same one.
		rotation = rotation + 1 & 0xFFFF;
		for (int index = 0; index < endpoints.size(); index++) {
			Endpoint endpoint = endpoints.get((index + rotation) % endpoints.size());
			boolean gives = endpoint.storage.supportsExtraction();
			boolean takes = endpoint.storage.supportsInsertion();
			if (gives && takes) {
				batteries.add(endpoint);
			} else if (gives) {
				producers.add(endpoint);
			} else if (takes) {
				consumers.add(endpoint);
			}
		}

		boolean starved = false;
		if (!consumers.isEmpty()) {
			List<Endpoint> sources = new ArrayList<>(producers);
			sources.addAll(batteries);
			starved = !sources.isEmpty() && share(sources, consumers);
		}
		if (!batteries.isEmpty() && !producers.isEmpty() && budget.left > 0) {
			share(producers, batteries);
		}
		return starved;
	}

	/** Gives every target an equal part, then offers what the modest ones left to the others. */
	private boolean share(List<Endpoint> sources, List<Endpoint> targets) {
		long[] wanted = new long[targets.size()];
		long totalWanted = 0;
		for (int index = 0; index < wanted.length; index++) {
			try (Transaction simulation = Transaction.openOuter()) {
				wanted[index] = targets.get(index).storage.insert(THROUGHPUT, simulation);
			}
			totalWanted += wanted[index];
		}
		if (totalWanted == 0) {
			return false;
		}
		long available = 0;
		for (Endpoint source : sources) {
			if (available >= budget.left) {
				break;
			}
			try (Transaction simulation = Transaction.openOuter()) {
				available += source.storage.extract(budget.left, simulation);
			}
		}
		long toShare = Math.min(Math.min(available, budget.left), totalWanted);
		boolean starved = toShare < totalWanted;

		long[] granted = new long[wanted.length];
		while (toShare > 0) {
			int hungry = 0;
			for (int index = 0; index < wanted.length; index++) {
				if (granted[index] < wanted[index]) {
					hungry++;
				}
			}
			if (hungry == 0) {
				break;
			}
			long part = Math.max(1, toShare / hungry);
			for (int index = 0; index < wanted.length && toShare > 0; index++) {
				long given = Math.min(Math.min(part, wanted[index] - granted[index]), toShare);
				granted[index] += given;
				toShare -= given;
			}
		}

		int firstSource = 0;
		for (int index = 0; index < granted.length; index++) {
			Endpoint target = targets.get(index);
			long left = granted[index];
			for (int from = firstSource; from < sources.size() && left > 0; from++) {
				Endpoint source = sources.get(from);
				if (source.pos.equals(target.pos)) {
					continue;
				}
				long moved = EnergyStorageUtil.move(source.storage, target.storage, left, null);
				left -= moved;
				budget.left -= moved;
				if (moved == 0 && from == firstSource) {
					firstSource++;
				}
			}
		}
		return starved;
	}

	/** Energy pushed by a generator of another mod: handed over at once, never stored. */
	long pushFromOutside(long maxAmount, TransactionContext transaction) {
		long left = Math.min(maxAmount, budget.left);
		long pushed = 0;
		for (int pass = 0; pass < 2 && left > 0; pass++) {
			for (Endpoint endpoint : endpoints) {
				boolean battery = endpoint.storage.supportsExtraction();
				if (left > 0 && battery == (pass == 1) && endpoint.storage.supportsInsertion()) {
					long inserted = endpoint.storage.insert(left, transaction);
					left -= inserted;
					pushed += inserted;
				}
			}
		}
		if (pushed > 0) {
			budget.updateSnapshots(transaction);
			budget.left -= pushed;
		}
		return pushed;
	}

	// ---- Light

	private void updateFlow(long moved, boolean saturated) {
		averageMoved += (moved - averageMoved) * 0.2F;
		Flow now;
		if (averageMoved < 0.5F) {
			now = Flow.NONE;
		} else if (saturated) {
			now = Flow.SATURATED;
		} else {
			now = averageMoved < THROUGHPUT / 2F ? Flow.LOW : Flow.HIGH;
		}
		candidateAge = now == candidateFlow ? candidateAge + 1 : 0;
		candidateFlow = now;
		if (candidateAge >= FLOW_DELAY && (now != flow || flowUnknown)) {
			flow = now;
			flowUnknown = false;
			wave = waveFromProducers();
		}
		if (wave != null) {
			advanceWave();
		}
	}

	/** All the cables, ordered from the generators outwards: the light visibly spreads from the source. */
	private LongArrayFIFOQueue waveFromProducers() {
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue(Math.max(16, cables.size()));
		LongSet reached = new LongOpenHashSet(cables.size());
		LongArrayList frontier = new LongArrayList();
		for (Endpoint endpoint : endpoints) {
			if (endpoint.storage.supportsExtraction() && reached.add(endpoint.cable)) {
				frontier.add(endpoint.cable);
			}
		}
		if (frontier.isEmpty() && !cables.isEmpty()) {
			long first = cables.iterator().nextLong();
			reached.add(first);
			frontier.add(first);
		}
		for (int index = 0; index < frontier.size(); index++) {
			long cable = frontier.getLong(index);
			queue.enqueue(cable);
			for (Direction side : Direction.values()) {
				long next = BlockPos.offset(cable, side);
				if (cables.contains(next) && reached.add(next)) {
					frontier.add(next);
				}
			}
		}
		return queue;
	}

	private void advanceWave() {
		int steps = 2 + cables.size() / 40;
		while (steps-- > 0 && !wave.isEmpty()) {
			BlockPos pos = BlockPos.of(wave.dequeueLong());
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof CableBlock && state.getValue(CableBlock.FLOW) != flow) {
				level.setBlock(pos, state.setValue(CableBlock.FLOW, flow), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		if (wave.isEmpty()) {
			wave = null;
		}
	}
}
