package fr.vyral.protostar.cable;

import fr.vyral.protostar.network.BlockNetwork;
import fr.vyral.protostar.network.Budget;
import fr.vyral.protostar.network.FairShare;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

/** Moves energy from the generators to the machines, then sends what is left to the batteries. */
public final class CableNetwork extends BlockNetwork<EnergyStorage, Flow> {
	/** Energy that a whole network can carry per tick. */
	public static final long THROUGHPUT = 160;

	private final Budget budget = new Budget(THROUGHPUT);
	private float averageMoved;

	CableNetwork(ServerLevel level) {
		super(level, Flow.NONE);
	}

	@Override
	protected boolean isMember(BlockState state) {
		return state.getBlock() instanceof CableBlock;
	}

	@Override
	protected @Nullable EnergyStorage find(BlockPos pos, BlockState state, Direction side) {
		return EnergyStorage.SIDED.find(level, pos, state, null, side);
	}

	@Override
	protected boolean takes(EnergyStorage storage) {
		return storage.supportsInsertion();
	}

	@Override
	protected boolean gives(EnergyStorage storage) {
		return storage.supportsExtraction();
	}

	@Override
	protected BlockState paint(BlockState state, Flow flow) {
		return state.setValue(CableBlock.FLOW, flow);
	}

	@Override
	protected Flow work() {
		boolean starved = !endpoints().isEmpty() && distribute();
		boolean saturated = starved && budget.left == 0;
		averageMoved += (budget.used() - averageMoved) * 0.2F;
		budget.renew();
		if (averageMoved < 0.5F) {
			return Flow.NONE;
		}
		return saturated ? Flow.SATURATED : averageMoved < THROUGHPUT / 2F ? Flow.LOW : Flow.HIGH;
	}

	/** Returns whether a machine asked for more than it got. */
	private boolean distribute() {
		List<Endpoint<EnergyStorage>> producers = new ArrayList<>();
		List<Endpoint<EnergyStorage>> consumers = new ArrayList<>();
		List<Endpoint<EnergyStorage>> batteries = new ArrayList<>();
		for (Endpoint<EnergyStorage> endpoint : rotatedEndpoints()) {
			boolean gives = gives(endpoint.storage());
			boolean takes = takes(endpoint.storage());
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
			List<Endpoint<EnergyStorage>> sources = new ArrayList<>(producers);
			sources.addAll(batteries);
			starved = !sources.isEmpty() && share(sources, consumers);
		}
		if (!batteries.isEmpty() && !producers.isEmpty() && budget.left > 0) {
			share(producers, batteries);
		}
		return starved;
	}

	private boolean share(List<Endpoint<EnergyStorage>> sources, List<Endpoint<EnergyStorage>> targets) {
		long[] wanted = new long[targets.size()];
		long totalWanted = 0;
		for (int index = 0; index < wanted.length; index++) {
			try (Transaction simulation = Transaction.openOuter()) {
				wanted[index] = targets.get(index).storage().insert(THROUGHPUT, simulation);
			}
			totalWanted += wanted[index];
		}
		if (totalWanted == 0) {
			return false;
		}
		long available = 0;
		for (Endpoint<EnergyStorage> source : sources) {
			if (available >= budget.left) {
				break;
			}
			try (Transaction simulation = Transaction.openOuter()) {
				available += source.storage().extract(budget.left, simulation);
			}
		}
		long toShare = Math.min(Math.min(available, budget.left), totalWanted);
		long[] granted = FairShare.split(wanted, toShare);

		int firstSource = 0;
		for (int index = 0; index < granted.length; index++) {
			Endpoint<EnergyStorage> target = targets.get(index);
			long left = granted[index];
			for (int from = firstSource; from < sources.size() && left > 0; from++) {
				Endpoint<EnergyStorage> source = sources.get(from);
				if (source.owner().equals(target.owner())) {
					continue;
				}
				long moved = EnergyStorageUtil.move(source.storage(), target.storage(), left, null);
				left -= moved;
				budget.left -= moved;
				if (moved == 0 && from == firstSource) {
					firstSource++;
				}
			}
		}
		return toShare < totalWanted;
	}

	/** Energy pushed by a generator of another mod: handed over at once, never stored. */
	long pushFromOutside(long maxAmount, TransactionContext transaction) {
		long left = Math.min(maxAmount, budget.left);
		long pushed = 0;
		for (int pass = 0; pass < 2 && left > 0; pass++) {
			for (Endpoint<EnergyStorage> endpoint : endpoints()) {
				boolean battery = gives(endpoint.storage());
				if (left > 0 && battery == (pass == 1) && takes(endpoint.storage())) {
					long inserted = endpoint.storage().insert(left, transaction);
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
