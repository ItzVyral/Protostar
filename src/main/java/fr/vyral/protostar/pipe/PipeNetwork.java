package fr.vyral.protostar.pipe;

import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.OutfallBlockEntity;
import fr.vyral.protostar.network.BlockNetwork;
import fr.vyral.protostar.network.Budget;
import fr.vyral.protostar.network.FairShare;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Moves fluids and gases. Nothing stays inside, so two gases can share the same pipes without ever mixing:
 * each one simply goes to the machines that want it.
 *
 * <p>An outfall is served last, and only with what the tanks hold above the level that it was given.
 */
public final class PipeNetwork extends BlockNetwork<Storage<FluidVariant>, PipeContent> {
	/** Two buckets per second for a whole network. */
	public static final long THROUGHPUT = FluidConstants.BUCKET / 10;
	private static final int MAX_FLUIDS = 4;
	/** Keeps showing the last fluid for a moment, as machines often work in small gulps. */
	private static final int MEMORY = 30;

	private final Budget budget = new Budget(THROUGHPUT);
	private PipeContent lastSeen = PipeContent.NONE;
	private int sinceLastSeen;
	private int turn;

	PipeNetwork(ServerLevel level) {
		super(level, PipeContent.NONE);
	}

	@Override
	protected boolean isMember(BlockState state) {
		return state.getBlock() instanceof FluidPipeBlock;
	}

	@Override
	protected @Nullable Storage<FluidVariant> find(BlockPos pos, BlockState state, Direction side) {
		return state.hasBlockEntity() ? FluidStorage.SIDED.find(level, pos, state, null, side) : null;
	}

	@Override
	protected boolean takes(Storage<FluidVariant> storage) {
		return storage.supportsInsertion();
	}

	@Override
	protected boolean gives(Storage<FluidVariant> storage) {
		return storage.supportsExtraction();
	}

	@Override
	protected BlockState paint(BlockState state, PipeContent content) {
		return state.setValue(FluidPipeBlock.CONTENT, content);
	}

	@Override
	protected PipeContent work() {
		FluidVariant mostMoved = FluidVariant.blank();
		if (endpoints().size() > 1) {
			List<FluidVariant> fluids = availableFluids();
			long most = 0;
			turn++;
			for (int index = 0; index < fluids.size() && budget.left > 0; index++) {
				FluidVariant fluid = fluids.get((index + turn) % fluids.size());
				long moved = distribute(fluid);
				if (moved > most) {
					most = moved;
					mostMoved = fluid;
				}
			}
		}
		budget.renew();
		if (!mostMoved.isBlank()) {
			lastSeen = PipeContent.of(mostMoved.getFluid());
			sinceLastSeen = 0;
		} else if (++sinceLastSeen > MEMORY) {
			lastSeen = PipeContent.NONE;
		}
		return lastSeen;
	}

	private List<FluidVariant> availableFluids() {
		Set<FluidVariant> fluids = new LinkedHashSet<>();
		for (Endpoint<Storage<FluidVariant>> endpoint : endpoints()) {
			if (gives(endpoint.storage())) {
				for (StorageView<FluidVariant> view : endpoint.storage().nonEmptyViews()) {
					fluids.add(view.getResource());
					if (fluids.size() == MAX_FLUIDS) {
						return new ArrayList<>(fluids);
					}
				}
			}
		}
		return new ArrayList<>(fluids);
	}

	private long distribute(FluidVariant fluid) {
		List<Endpoint<Storage<FluidVariant>>> producers = new ArrayList<>();
		List<Endpoint<Storage<FluidVariant>>> consumers = new ArrayList<>();
		List<Endpoint<Storage<FluidVariant>>> tanks = new ArrayList<>();
		List<Endpoint<Storage<FluidVariant>>> emptyTanks = new ArrayList<>();
		List<Endpoint<Storage<FluidVariant>>> outfalls = new ArrayList<>();
		// A side can offer one fluid and ask for another, so roles are found again for each fluid.
		for (Endpoint<Storage<FluidVariant>> endpoint : rotatedEndpoints()) {
			if (outfall(endpoint) != null) {
				if (takes(endpoint.storage()) && StorageUtil.simulateInsert(endpoint.storage(), fluid, 1, null) > 0) {
					outfalls.add(endpoint);
				}
				continue;
			}
			boolean gives = gives(endpoint.storage()) && StorageUtil.simulateExtract(endpoint.storage(), fluid, 1, null) > 0;
			boolean takes = takes(endpoint.storage()) && StorageUtil.simulateInsert(endpoint.storage(), fluid, 1, null) > 0;
			if (gives && takes) {
				tanks.add(endpoint);
			} else if (gives) {
				(holds(endpoint.storage(), fluid) ? tanks : producers).add(endpoint);
			} else if (takes) {
				// A tank of ours set to input gives nothing back, so its block is what tells it apart.
				if (!(level.getBlockEntity(endpoint.pos()) instanceof FluidTankBlockEntity) && !holds(endpoint.storage(), fluid)) {
					consumers.add(endpoint);
				} else {
					(endpoint.storage().nonEmptyViews().iterator().hasNext() ? tanks : emptyTanks).add(endpoint);
				}
			}
		}
		long before = budget.left;
		if (!consumers.isEmpty()) {
			List<Endpoint<Storage<FluidVariant>>> sources = new ArrayList<>(producers);
			sources.addAll(tanks);
			share(fluid, sources, consumers);
		}
		for (Endpoint<Storage<FluidVariant>> outfall : outfalls) {
			overflow(fluid, outfall, producers, tanks, emptyTanks);
		}
		if (!tanks.isEmpty() && !producers.isEmpty() && budget.left > 0) {
			share(fluid, producers, tanks);
		}
		// An empty tank accepts anything: taking one only when needed leaves the others to the other fluids.
		if (!emptyTanks.isEmpty() && !producers.isEmpty() && budget.left > 0 && tanks.stream().noneMatch(tank -> hasRoom(tank.storage(), fluid))) {
			// Always the same one, so that a single tank is started before the next.
			Endpoint<Storage<FluidVariant>> chosen = emptyTanks.stream().min(Comparator.comparingLong(tank -> tank.pos().asLong())).orElseThrow();
			share(fluid, producers, List.of(chosen));
		}
		return before - budget.left;
	}

	private @Nullable OutfallBlockEntity outfall(Endpoint<Storage<FluidVariant>> endpoint) {
		return level.getBlockEntity(endpoint.pos()) instanceof OutfallBlockEntity outfall ? outfall : null;
	}

	/** What the tanks hold above the level of the outfall, all of them together, or less than nothing when they are under it. */
	private long excess(FluidVariant fluid, OutfallBlockEntity outfall, List<Endpoint<Storage<FluidVariant>>> tanks, List<Endpoint<Storage<FluidVariant>>> emptyTanks) {
		long amount = 0;
		long capacity = 0;
		Set<BlockPos> counted = new HashSet<>();
		for (List<Endpoint<Storage<FluidVariant>>> group : List.of(tanks, emptyTanks)) {
			for (Endpoint<Storage<FluidVariant>> tank : group) {
				if (counted.add(tank.owner())) {
					for (StorageView<FluidVariant> view : tank.storage()) {
						if (view.isResourceBlank() || view.getResource().equals(fluid)) {
							amount += view.getAmount();
							capacity += view.getCapacity();
						}
					}
				}
			}
		}
		return amount - (long) (capacity * (double) outfall.threshold());
	}

	/** Without any tank, everything that no machine wanted goes. */
	private void overflow(FluidVariant fluid, Endpoint<Storage<FluidVariant>> endpoint, List<Endpoint<Storage<FluidVariant>>> producers, List<Endpoint<Storage<FluidVariant>>> tanks, List<Endpoint<Storage<FluidVariant>>> emptyTanks) {
		OutfallBlockEntity outfall = outfall(endpoint);
		long excess = outfall == null ? -1 : excess(fluid, outfall, tanks, emptyTanks);
		if (excess < 0 || budget.left <= 0) {
			return;
		}
		if (!producers.isEmpty()) {
			share(fluid, producers, List.of(endpoint));
		}
		long most = Math.min(budget.left, excess);
		for (Endpoint<Storage<FluidVariant>> tank : tanks) {
			if (most > 0) {
				long moved = StorageUtil.move(tank.storage(), endpoint.storage(), fluid::equals, most, null);
				most -= moved;
				budget.left -= moved;
			}
		}
	}

	/** Whether what goes in can come out again: a tank, not the input or the output of a machine. */
	private boolean holds(Storage<FluidVariant> storage, FluidVariant fluid) {
		// Puts some in and takes it back, or the other way round for a full tank. Nothing is committed.
		try (Transaction test = Transaction.openOuter()) {
			long inserted = storage.insert(fluid, budget.left, test);
			if (inserted > 0) {
				return storage.extract(fluid, inserted, test) > 0;
			}
			long extracted = storage.extract(fluid, budget.left, test);
			return extracted > 0 && storage.insert(fluid, extracted, test) > 0;
		}
	}

	private static boolean hasRoom(Storage<FluidVariant> storage, FluidVariant fluid) {
		return StorageUtil.simulateInsert(storage, fluid, 1, null) > 0;
	}

	private void share(FluidVariant fluid, List<Endpoint<Storage<FluidVariant>>> sources, List<Endpoint<Storage<FluidVariant>>> targets) {
		long[] wanted = new long[targets.size()];
		for (int index = 0; index < wanted.length; index++) {
			wanted[index] = StorageUtil.simulateInsert(targets.get(index).storage(), fluid, budget.left, null);
		}
		long available = 0;
		for (Endpoint<Storage<FluidVariant>> source : sources) {
			available += StorageUtil.simulateExtract(source.storage(), fluid, budget.left, null);
		}
		long[] granted = FairShare.split(wanted, Math.min(available, budget.left));
		for (int index = 0; index < granted.length; index++) {
			long left = granted[index];
			for (Endpoint<Storage<FluidVariant>> source : sources) {
				if (left == 0) {
					break;
				}
				if (!source.owner().equals(targets.get(index).owner())) {
					long moved = StorageUtil.move(source.storage(), targets.get(index).storage(), fluid::equals, left, null);
					left -= moved;
					budget.left -= moved;
				}
			}
		}
	}

	/** Fluid pushed by a machine of another mod: handed over at once, never stored. */
	long pushFromOutside(FluidVariant fluid, long maxAmount, TransactionContext transaction) {
		long left = Math.min(maxAmount, budget.left);
		long pushed = 0;
		// The outfalls only get what nobody else could take.
		for (boolean last : new boolean[] {false, true}) {
			for (Endpoint<Storage<FluidVariant>> endpoint : endpoints()) {
				if (left > 0 && takes(endpoint.storage()) && outfall(endpoint) != null == last) {
					long inserted = endpoint.storage().insert(fluid, left, transaction);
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
}
