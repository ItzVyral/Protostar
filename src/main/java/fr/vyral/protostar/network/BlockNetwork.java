package fr.vyral.protostar.network;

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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Cables or pipes that touch each other. A network stores nothing: each tick it moves things straight from
 * the machines that give to the machines that take. Cutting it can therefore lose nothing.
 *
 * @param <S> what the machines around offer: an energy storage, a fluid storage
 * @param <A> how the blocks of the network look
 */
public abstract class BlockNetwork<S, A> extends Cluster {
	/** The look must be steady for this long before it changes, so that nothing flickers. */
	private static final int LOOK_DELAY = 15;

	public record Endpoint<S>(BlockPos pos, long member, S storage) {
	}

	private record EndpointKey(BlockPos pos, boolean takes, boolean gives) {
	}

	protected final ServerLevel level;
	private final LongSet members = new LongOpenHashSet();
	private final LongSet dirtyMembers = new LongOpenHashSet();
	private final Long2ObjectMap<List<Endpoint<S>>> endpointsByMember = new Long2ObjectOpenHashMap<>();
	private final List<Endpoint<S>> endpoints = new ArrayList<>();
	private int rotation;

	private A look;
	private A candidateLook;
	private int candidateAge;
	private boolean lookUnknown = true;
	private @Nullable LongArrayFIFOQueue wave;

	protected BlockNetwork(ServerLevel level, A idleLook) {
		this.level = level;
		this.look = idleLook;
		this.candidateLook = idleLook;
	}

	// ---- What each kind of network defines

	/** Whether a block may belong to this kind of network. */
	protected abstract boolean isMember(BlockState state);

	protected abstract @Nullable S find(BlockPos pos, BlockState state, Direction side);

	protected abstract boolean takes(S storage);

	protected abstract boolean gives(S storage);

	/** One tick of transport. Returns how the network should look. */
	protected abstract A work();

	protected abstract BlockState paint(BlockState state, A look);

	// ---- Shape

	public LongSet members() {
		return members;
	}

	void add(long member) {
		members.add(member);
		dirtyMembers.add(member);
		lookUnknown = true;
		wave = null;
	}

	void neighbourChanged(long member) {
		dirtyMembers.add(member);
	}

	private void refreshEndpoints() {
		for (LongIterator iterator = dirtyMembers.iterator(); iterator.hasNext(); ) {
			long member = iterator.nextLong();
			List<Endpoint<S>> found = findEndpoints(member);
			if (found.isEmpty()) {
				endpointsByMember.remove(member);
			} else {
				endpointsByMember.put(member, found);
			}
		}
		dirtyMembers.clear();
		endpoints.clear();
		Set<EndpointKey> seen = new HashSet<>();
		for (List<Endpoint<S>> list : endpointsByMember.values()) {
			for (Endpoint<S> endpoint : list) {
				// A machine touched twice counts once, unless its sides do different things.
				if (seen.add(new EndpointKey(endpoint.pos, takes(endpoint.storage), gives(endpoint.storage)))) {
					endpoints.add(endpoint);
				}
			}
		}
	}

	private List<Endpoint<S>> findEndpoints(long member) {
		List<Endpoint<S>> found = new ArrayList<>(2);
		BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
		for (Direction side : Direction.values()) {
			neighbour.set(member).move(side);
			if (members().contains(neighbour.asLong()) || !level.isLoaded(neighbour)) {
				continue;
			}
			BlockState state = level.getBlockState(neighbour);
			if (state.isAir() || isMember(state)) {
				continue;
			}
			S storage = find(neighbour, state, side.getOpposite());
			if (storage != null) {
				found.add(new Endpoint<>(neighbour.immutable(), member, storage));
			}
		}
		return found;
	}

	protected final List<Endpoint<S>> endpoints() {
		return endpoints;
	}

	/** The machines, starting from another one each tick, so that rounding never favours the same one. */
	protected final List<Endpoint<S>> rotatedEndpoints() {
		rotation = rotation + 1 & 0xFFFF;
		List<Endpoint<S>> rotated = new ArrayList<>(endpoints.size());
		for (int index = 0; index < endpoints.size(); index++) {
			rotated.add(endpoints.get((index + rotation) % endpoints.size()));
		}
		return rotated;
	}

	// ---- Tick

	@Override
	public final void tick() {
		if (!dirtyMembers.isEmpty()) {
			refreshEndpoints();
		}
		A now = work();
		candidateAge = now.equals(candidateLook) ? candidateAge + 1 : 0;
		candidateLook = now;
		if (candidateAge >= LOOK_DELAY && (lookUnknown || !now.equals(look))) {
			look = now;
			lookUnknown = false;
			wave = waveFromSources();
		}
		if (wave != null) {
			advanceWave();
		}
	}

	/** All the blocks, ordered from the sources outwards: the change visibly spreads from where it comes. */
	private LongArrayFIFOQueue waveFromSources() {
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue(Math.max(16, members().size()));
		LongSet reached = new LongOpenHashSet(members().size());
		LongArrayList frontier = new LongArrayList();
		for (Endpoint<S> endpoint : endpoints) {
			if (gives(endpoint.storage) && reached.add(endpoint.member)) {
				frontier.add(endpoint.member);
			}
		}
		if (frontier.isEmpty() && !members().isEmpty()) {
			long first = members().iterator().nextLong();
			reached.add(first);
			frontier.add(first);
		}
		for (int index = 0; index < frontier.size(); index++) {
			long member = frontier.getLong(index);
			queue.enqueue(member);
			for (Direction side : Direction.values()) {
				long next = BlockPos.offset(member, side);
				if (members().contains(next) && reached.add(next)) {
					frontier.add(next);
				}
			}
		}
		return queue;
	}

	private void advanceWave() {
		int steps = 2 + members().size() / 40;
		while (steps-- > 0 && !wave.isEmpty()) {
			BlockPos pos = BlockPos.of(wave.dequeueLong());
			BlockState state = level.getBlockState(pos);
			if (isMember(state)) {
				BlockState painted = paint(state, look);
				if (painted != state) {
					level.setBlock(pos, painted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
		if (wave.isEmpty()) {
			wave = null;
		}
	}
}
