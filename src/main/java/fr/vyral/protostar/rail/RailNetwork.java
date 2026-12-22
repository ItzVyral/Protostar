package fr.vyral.protostar.rail;

import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.progress.ModCriteria;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Chooses where the items go and moves the parcels. The parcels themselves belong to the rails, which save them:
 * this class only holds what can be found again. A tick only looks at the rails that carry something.
 */
public final class RailNetwork extends Cluster {
	public static final int PARCEL_SIZE = 8;
	/** Ticks between two parcels leaving the same chest. */
	static final int PULL_INTERVAL = 8;
	/** Ticks before trying again when nothing could be done. */
	static final int IDLE_INTERVAL = 20;
	/**
	 * Bounds of the work done in one tick: what does not fit waits for the next one. A search that has begun always
	 * looks at every port: stopping half way would send items to a worse place, or never find the good one.
	 */
	private static final int WORK_PER_TICK = 3072;
	/** Looking at a port counts for one, and trying to put items in it for much more. */
	private static final int TRY_COST = 7;
	/** Kept for the parcels already on their way, then for what machines and hoppers push in, however busy the chests are. */
	private static final int RESERVED_WORK = 768;
	private static final int ROUTES_PER_TICK = 8;
	private static final int MAX_EXPLORED = 4096;
	private static final double EVENT_RANGE = 24;
	private static final byte ARRIVED = 6;
	private static final byte UNKNOWN = -1;

	/** Where items could go, how many of them, and by which way. */
	record Destination(RailPort port, int room, Direction[] route) {
	}

	private final Long2ObjectMap<RailBlockEntity> rails = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectMap<List<RailPort>> portsByMember = new Long2ObjectOpenHashMap<>();
	private final List<RailPort> deliveries = new ArrayList<>();
	private final List<RailPort> pickups = new ArrayList<>();
	private final Map<Object, Object2IntMap<ItemVariant>> ledgers = new HashMap<>();
	/** For each destination rail, the way to go from every other rail. Only the links between the rails matter for them. */
	private final Long2ObjectMap<Long2ByteMap> routes = new Long2ObjectOpenHashMap<>();
	/** For each rail, one bit for each side linked to another rail. */
	private final Long2ByteMap links = new Long2ByteOpenHashMap();
	private final Set<RailBlockEntity> busy = new LinkedHashSet<>();
	/** Rails that arrived with parcels heading to the ports of a former network. */
	private final List<RailBlockEntity> newcomers = new ArrayList<>();
	private long clock;
	private int rotation;
	/** The first chest to be emptied on the next tick, so that each one has its turn. */
	private int firstPickup;
	/** The first rail to be looked at on the next tick, for the same reason. */
	private int firstBusy;
	/** Whether the last search was put off, instead of finding that nothing wants the items. */
	private boolean postponed;
	private int workLeft = WORK_PER_TICK;
	private int routesLeft = ROUTES_PER_TICK;
	/** Work done since the beginning, for the tests. */
	private long searches;
	private long explorations;

	RailNetwork(ServerLevel level) {
		super(level);
		clock = level.getGameTime();
	}

	long clock() {
		return clock;
	}

	public int busyRails() {
		return busy.size();
	}

	/** Whether the last search was put off for lack of time. If not, nothing wants the items for now. */
	boolean postponed() {
		return postponed;
	}

	long searches() {
		return searches;
	}

	long explorations() {
		return explorations;
	}

	// ---- Shape

	@Override
	protected void add(long member, BlockEntity blockEntity) {
		super.add(member, blockEntity);
		RailBlockEntity rail = (RailBlockEntity) blockEntity;
		rails.put(member, rail);
		if (!rail.parcels().isEmpty()) {
			wake(rail);
			newcomers.add(rail);
		}
	}

	/** To be called when a rail receives parcels from anywhere else than this class. */
	void wake(RailBlockEntity rail) {
		busy.add(rail);
	}

	@Override
	public Collection<BlockPos> touched() {
		if (!dirtyMembers.isEmpty()) {
			refresh();
		}
		return Stream.concat(deliveries.stream(), pickups.stream()).map(port -> port.pos).distinct().toList();
	}

	/** Something changed beside these rails. Most of the time it is only a furnace or a redstone lamp, and nothing is to be done. */
	private void refresh() {
		boolean samePorts = true;
		for (long member : takeDirtyMembers()) {
			RailBlockEntity rail = rails.get(member);
			byte linked = 0;
			for (Direction side : Direction.values()) {
				linked |= (byte) (rail.side(side) == RailSide.LINK ? 1 << side.ordinal() : 0);
			}
			if (!links.containsKey(member) || links.get(member) != linked) {
				links.put(member, linked);
				routes.clear();
			}
			samePorts &= !refreshPorts(member, rail);
		}
		if (samePorts) {
			return;
		}
		deliveries.clear();
		pickups.clear();
		for (List<RailPort> ports : portsByMember.values()) {
			for (RailPort port : ports) {
				(port.mode == RailSide.DELIVER ? deliveries : pickups).add(port);
			}
		}
	}

	/** Returns whether the ports of a rail changed. Those that did not are kept, with their place in the search. */
	private boolean refreshPorts(long member, RailBlockEntity rail) {
		List<RailPort> before = portsByMember.getOrDefault(member, List.of());
		List<RailPort> after = new ArrayList<>(1);
		for (Direction side : Direction.values()) {
			RailSide mode = rail.side(side);
			if (mode == RailSide.DELIVER || mode == RailSide.TAKE) {
				after.add(before.stream().filter(port -> port.isStill(rail, side, mode)).findAny().orElseGet(() -> new RailPort(level, this, rail, side, mode, ledgers)));
			}
		}
		if (after.equals(before)) {
			return false;
		}
		if (after.isEmpty()) {
			portsByMember.remove(member);
		} else {
			portsByMember.put(member, after);
		}
		return true;
	}

	/** Parcels keep their destination and their way when the network around them is rebuilt. */
	private void welcome() {
		for (RailBlockEntity rail : newcomers) {
			for (Parcel parcel : rail.parcels()) {
				if (parcel.target == null || parcel.target.network == this) {
					continue;
				}
				RailPort same = find(parcel.target.rail.getBlockPos().asLong(), parcel.target.side);
				parcel.target = same;
				if (same != null) {
					same.expect(ItemVariant.of(parcel.stack), parcel.stack.getCount());
				} else {
					parcel.route = new Direction[0];
					parcel.routeIndex = 0;
					parcel.progress = Math.min(parcel.progress, Parcel.MIDDLE);
				}
				parcel.retryAt = 0;
			}
		}
		newcomers.clear();
	}

	private @Nullable RailPort find(long member, Direction side) {
		for (RailPort port : portsByMember.getOrDefault(member, List.of())) {
			if (port.side == side && port.mode == RailSide.DELIVER) {
				return port;
			}
		}
		return null;
	}

	// ---- Choosing a destination

	/**
	 * The best ports first, then each one in turn, so that machines side by side share the work. Null when nothing
	 * wants the items, or when this tick is too busy to tell: {@link #postponed} makes the difference.
	 */
	@Nullable Destination choose(ItemVariant item, int wanted, RailBlockEntity from, @Nullable BlockPos origin, @Nullable TransactionContext transaction) {
		postponed = workLeft <= 0;
		if (postponed) {
			return null;
		}
		Destination best = null;
		int bestRank = Integer.MAX_VALUE;
		int size = deliveries.size();
		int start = size == 0 ? 0 : rotation % size;
		rotation = start + 1;
		for (int index = 0; index < size && bestRank > 0; index++) {
			RailPort port = deliveries.get((start + index) % size);
			workLeft--;
			searches++;
			// The cheapest questions first: most ports are no better than the one already found, or belong to a sorter that wants something else.
			int rank = port.rank();
			if (rank >= bestRank || !port.rail.seemsToAccept(item, port, clock) || port.leadsInto(origin)) {
				continue;
			}
			Storage<ItemVariant> storage = port.storage();
			if (storage == null) {
				continue;
			}
			workLeft -= TRY_COST;
			int room = port.room(storage, item, wanted, transaction);
			if (room > 0 && routesLeft <= 0 && !routes.containsKey(port.rail.getBlockPos().asLong())) {
				// Better wait for the next tick than settle for a worse place.
				postponed = true;
				return null;
			}
			Direction[] route = room == 0 ? null : route(from, port);
			if (route != null) {
				best = new Destination(port, room, route);
				bestRank = rank;
			}
		}
		return best;
	}

	private Direction @Nullable [] route(RailBlockEntity from, RailPort port) {
		long goal = port.rail.getBlockPos().asLong();
		Long2ByteMap ways = routes.get(goal);
		if (ways == null) {
			if (routesLeft-- <= 0) {
				return null;
			}
			ways = explore(goal);
			explorations++;
			routes.put(goal, ways);
		}
		List<Direction> route = new ArrayList<>();
		long pos = from.getBlockPos().asLong();
		for (byte way = ways.get(pos); way != ARRIVED; way = ways.get(pos)) {
			if (way == UNKNOWN) {
				return null;
			}
			Direction side = Direction.from3DDataValue(way);
			route.add(side);
			pos = BlockPos.offset(pos, side);
		}
		route.add(port.side);
		return route.toArray(Direction[]::new);
	}

	/** Walks away from a destination, once, and remembers for each rail which side leads back to it. */
	private Long2ByteMap explore(long goal) {
		Long2ByteMap ways = new Long2ByteOpenHashMap();
		ways.defaultReturnValue(UNKNOWN);
		ways.put(goal, ARRIVED);
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		queue.enqueue(goal);
		while (!queue.isEmpty() && ways.size() < MAX_EXPLORED) {
			long pos = queue.dequeueLong();
			RailBlockEntity rail = rails.get(pos);
			for (Direction side : Direction.values()) {
				long next = BlockPos.offset(pos, side);
				if (!ways.containsKey(next) && linked(rail, side)) {
					ways.put(next, (byte) side.getOpposite().get3DDataValue());
					queue.enqueue(next);
				}
			}
		}
		return ways;
	}

	private boolean linked(RailBlockEntity rail, Direction side) {
		RailBlockEntity next = rails.get(BlockPos.offset(rail.getBlockPos().asLong(), side));
		return next != null && !next.isRemoved() && rail.side(side) == RailSide.LINK && next.side(side.getOpposite()) == RailSide.LINK;
	}

	// ---- Tick

	@Override
	public void tick() {
		clock++;
		workLeft = WORK_PER_TICK;
		routesLeft = ROUTES_PER_TICK;
		if (!dirtyMembers.isEmpty()) {
			refresh();
		}
		if (!newcomers.isEmpty()) {
			welcome();
		}
		int size = pickups.size();
		for (int index = 0, start = firstPickup; index < size && workLeft > 0; index++) {
			int number = (start + index) % size;
			if (clock >= pickups.get(number).nextPull) {
				pull(pickups.get(number));
				// The one that used up the time of this tick goes on later, after all the others.
				firstPickup = (number + 1) % size;
			}
		}
		if (!busy.isEmpty()) {
			workLeft = Math.max(workLeft, RESERVED_WORK);
			RailBlockEntity[] moving = busy.toArray(RailBlockEntity[]::new);
			int first = firstBusy % moving.length;
			for (int index = 0; index < moving.length; index++) {
				boolean before = workLeft > 0;
				move(moving[(first + index) % moving.length]);
				if (before && workLeft <= 0) {
					firstBusy = (first + index + 1) % moving.length;
				}
			}
		}
		workLeft = Math.max(workLeft, RESERVED_WORK);
	}

	private void move(RailBlockEntity rail) {
		if (rail.parcels().isEmpty()) {
			busy.remove(rail);
		} else if (isPresent(level, rail.getBlockPos())) {
			for (Parcel parcel : rail.parcels().toArray(Parcel[]::new)) {
				advance(rail, parcel);
			}
		}
	}

	/** After a failure: soon if this tick was only too busy, later if nothing wants the items. */
	private long nextTry() {
		return clock + (postponed ? 1 : IDLE_INTERVAL);
	}

	/**
	 * Takes one parcel out of a chest, but only when something wants it. Goes on where the last search stopped, all the
	 * way around the chest, and only waits once everything in it has been refused.
	 */
	private void pull(RailPort port) {
		port.nextPull = clock + IDLE_INTERVAL;
		Storage<ItemVariant> storage = isPresent(level, port.rail.getBlockPos()) ? port.storage() : null;
		if (storage == null || port.pushesByItself()) {
			return;
		}
		List<StorageView<ItemVariant>> views = new ArrayList<>();
		storage.nonEmptyViews().forEach(views::add);
		int size = views.size();
		if (port.unseen <= 0 || port.unseen > size) {
			port.unseen = size;
		}
		Set<ItemVariant> tried = new HashSet<>();
		for (; port.unseen > 0; port.unseen--, port.cursor++) {
			port.cursor %= size;
			StorageView<ItemVariant> view = views.get(port.cursor);
			ItemVariant item = view.getResource();
			if (!tried.add(item) || !port.rail.mayTake(item)) {
				continue;
			}
			int wanted = (int) Math.min(view.getAmount(), Math.min(PARCEL_SIZE, item.toStack().getMaxStackSize()));
			Destination destination = choose(item, wanted, port.rail, port.pos, null);
			if (postponed) {
				port.nextPull = clock + 1;
				return;
			}
			if (destination == null) {
				continue;
			}
			long taken;
			try (Transaction transaction = Transaction.openOuter()) {
				taken = storage.extract(item, Math.min(wanted, destination.room), transaction);
				transaction.commit();
			}
			if (taken > 0) {
				Parcel parcel = new Parcel(item.toStack((int) taken), port.pos, port.side);
				port.rail.hold(parcel);
				send(parcel, destination);
				announce(parcel, port.rail);
				port.cursor++;
				port.unseen = 0;
				port.nextPull = clock + PULL_INTERVAL;
				return;
			}
		}
	}

	/** Items pushed in by a machine, a hopper or another mod. They are on the rail from now on, whatever happens next. */
	void receive(RailBlockEntity rail, Direction side, ItemVariant item, Destination destination) {
		Parcel parcel = new Parcel(item.toStack(destination.room), rail.getBlockPos().relative(side), side);
		rail.hold(parcel);
		send(parcel, destination);
		announce(parcel, rail);
	}

	private void send(Parcel parcel, Destination destination) {
		parcel.target = destination.port;
		parcel.route = destination.route;
		parcel.routeIndex = 0;
		destination.port.expect(ItemVariant.of(parcel.stack), parcel.stack.getCount());
	}

	private boolean plan(RailBlockEntity rail, Parcel parcel) {
		Destination destination = choose(ItemVariant.of(parcel.stack), parcel.stack.getCount(), rail, parcel.origin, null);
		if (destination == null) {
			parcel.retryAt = nextTry() + parcel.id % 5;
			return false;
		}
		send(parcel, destination);
		return true;
	}

	private void advance(RailBlockEntity rail, Parcel parcel) {
		if (parcel.movedAt == clock) {
			return;
		}
		parcel.movedAt = clock;
		if (parcel.target == null) {
			parcel.progress = Math.min(parcel.progress + 1, Parcel.MIDDLE);
			if (clock >= parcel.retryAt && plan(rail, parcel)) {
				announce(parcel, rail);
			}
		} else if (++parcel.progress >= Parcel.STEPS) {
			Direction exit = parcel.exit();
			if (parcel.routeIndex == parcel.route.length - 1) {
				deliver(rail, parcel, exit);
			} else if (linked(rail, exit) && isPresent(level, rail.getBlockPos().relative(exit))) {
				hop(rail, parcel, exit);
			} else {
				turnBack(rail, parcel, exit);
			}
		}
	}

	private void hop(RailBlockEntity rail, Parcel parcel, Direction exit) {
		RailBlockEntity next = rails.get(BlockPos.offset(rail.getBlockPos().asLong(), exit));
		rail.release(parcel);
		next.hold(parcel);
		busy.add(next);
		parcel.entry = exit.getOpposite();
		parcel.progress = 0;
		parcel.routeIndex++;
		BlockPos from = rail.getBlockPos();
		BlockPos to = next.getBlockPos();
		if (parcel.routeIndex % ParcelView.MAX_ROUTE == 0) {
			announce(parcel, next);
		} else if (SectionPos.blockToSectionCoord(from.getX()) != SectionPos.blockToSectionCoord(to.getX())
				|| SectionPos.blockToSectionCoord(from.getZ()) != SectionPos.blockToSectionCoord(to.getZ())) {
			// Players who see the new chunk but not the one before have never heard of this parcel.
			Collection<ServerPlayer> knowing = PlayerLookup.tracking(level, from);
			for (ServerPlayer player : PlayerLookup.tracking(level, to)) {
				if (!knowing.contains(player)) {
					ServerPlayNetworking.send(player, ParcelView.of(parcel, to, level.registryAccess()));
				}
			}
		}
	}

	private void deliver(RailBlockEntity rail, Parcel parcel, Direction exit) {
		Storage<ItemVariant> storage = rail.side(exit) == RailSide.DELIVER ? parcel.target.storage() : null;
		int inserted = 0;
		if (storage != null) {
			ItemVariant item = ItemVariant.of(parcel.stack);
			if (rail.accepts(item, storage)) {
				try (Transaction transaction = Transaction.openOuter()) {
					inserted = (int) storage.insert(item, parcel.stack.getCount(), transaction);
					transaction.commit();
				}
			} else {
				rail.listenAgain(exit);
			}
		}
		if (inserted > 0) {
			parcel.target.forget(ItemVariant.of(parcel.stack), inserted);
			parcel.stack.shrink(inserted);
			rail.markUnsaved();
		}
		if (parcel.stack.isEmpty()) {
			rail.release(parcel);
			celebrate(rail);
		} else {
			turnBack(rail, parcel, exit);
		}
	}

	/** The parcel leaves the network in some other way. */
	void abandon(Parcel parcel) {
		forget(parcel);
	}

	private void forget(Parcel parcel) {
		if (parcel.target != null) {
			parcel.target.forget(ItemVariant.of(parcel.stack), parcel.stack.getCount());
			parcel.target = null;
		}
		parcel.route = new Direction[0];
		parcel.routeIndex = 0;
	}

	/** The way is cut or the chest is full: the parcel comes back through the side it wanted to leave by. */
	private void turnBack(RailBlockEntity rail, Parcel parcel, Direction exit) {
		forget(parcel);
		parcel.entry = exit;
		parcel.progress = 0;
		plan(rail, parcel);
		announce(parcel, rail);
	}

	private void announce(Parcel parcel, RailBlockEntity rail) {
		Collection<ServerPlayer> players = PlayerLookup.tracking(level, rail.getBlockPos());
		if (!players.isEmpty()) {
			ParcelView view = ParcelView.of(parcel, rail.getBlockPos(), level.registryAccess());
			players.forEach(player -> ServerPlayNetworking.send(player, view));
		}
	}

	private void celebrate(RailBlockEntity rail) {
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(rail.getBlockPos(), EVENT_RANGE)) {
				ModCriteria.MACHINE_EVENT.trigger(player, rail instanceof SorterBlockEntity ? "parcel_sorted" : "parcel_delivered");
			}
		}
	}
}
