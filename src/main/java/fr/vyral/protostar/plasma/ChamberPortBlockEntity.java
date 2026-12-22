package fr.vyral.protostar.plasma;

import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlockEntities;
import java.util.Collections;
import java.util.Iterator;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * One side of the chamber, brought to its wall. It holds nothing: everything goes straight to the core, which is
 * looked for at each call, because cables and pipes keep what they once found for a long time.
 */
public final class ChamberPortBlockEntity extends BlockEntity {
	private @Nullable PlasmaChamberBlockEntity owner;
	private long searchedAt = Long.MIN_VALUE;
	private final EnergyStorage energy = new PortEnergy();
	private final Storage<FluidVariant> fluids = new PortFluids();

	public ChamberPortBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.CHAMBER_PORT, pos, state);
	}

	/** Said by the chamber as it closes, so that whoever is plugged in finds it in the same instant. */
	public void belongTo(PlasmaChamberBlockEntity chamber) {
		owner = chamber;
	}

	/** The chamber behind this port, or null when it is not whole, or when its core is in a chunk that sleeps. */
	public @Nullable PlasmaChamberBlockEntity chamber() {
		if (!(level instanceof ServerLevel serverLevel) || isRemoved()) {
			return null;
		}
		// A core that is not whole may only be a neighbour whose plan covers this port. Cables ask often: once per tick is enough.
		if ((owner == null || owner.isRemoved() || !owner.isWhole()) && searchedAt != level.getGameTime()) {
			searchedAt = level.getGameTime();
			owner = CoreIndex.at(level, worldPosition) instanceof PlasmaChamberBlockEntity chamber ? chamber : null;
		}
		return owner != null && owner.isWhole() && Cluster.isPresent(serverLevel, owner.getBlockPos()) ? owner : null;
	}

	/**
	 * Read in the world: the state that a block entity remembers is late when the port is turned while it is being placed.
	 * Not once the port is gone: its chunk may be asleep, and must stay so.
	 */
	public Direction outward() {
		BlockState state = level == null || isRemoved() ? getBlockState() : level.getBlockState(worldPosition);
		return (state.getBlock() instanceof ChamberPortBlock ? state : getBlockState()).getValue(ChamberPortBlock.FACING);
	}

	private @Nullable PlasmaChamberBlockEntity chamberFrom(@Nullable Direction side) {
		return side == outward() ? chamber() : null;
	}

	/** Nothing at all when the side is closed to energy: cables only reach out for what they can serve. */
	public @Nullable EnergyStorage energyFrom(@Nullable Direction side) {
		PlasmaChamberBlockEntity chamber = chamberFrom(side);
		return chamber == null || chamber.energyFrom(side) == null ? null : energy;
	}

	public @Nullable Storage<FluidVariant> fluidsFrom(@Nullable Direction side) {
		PlasmaChamberBlockEntity chamber = chamberFrom(side);
		return chamber == null || chamber.fluidsFrom(side) == null ? null : fluids;
	}

	public @Nullable Storage<ItemVariant> itemsFrom(@Nullable Direction side) {
		PlasmaChamberBlockEntity chamber = chamberFrom(side);
		return chamber == null ? null : ContainerStorage.of(chamber, side);
	}

	private final class PortEnergy implements EnergyStorage {
		private @Nullable EnergyStorage now() {
			PlasmaChamberBlockEntity chamber = chamber();
			return chamber == null ? null : chamber.energyFrom(outward());
		}

		@Override
		public boolean supportsInsertion() {
			EnergyStorage now = now();
			return now != null && now.supportsInsertion();
		}

		@Override
		public long insert(long maxAmount, TransactionContext transaction) {
			EnergyStorage now = now();
			return now == null ? 0 : now.insert(maxAmount, transaction);
		}

		@Override
		public boolean supportsExtraction() {
			EnergyStorage now = now();
			return now != null && now.supportsExtraction();
		}

		@Override
		public long extract(long maxAmount, TransactionContext transaction) {
			EnergyStorage now = now();
			return now == null ? 0 : now.extract(maxAmount, transaction);
		}

		@Override
		public long getAmount() {
			EnergyStorage now = now();
			return now == null ? 0 : now.getAmount();
		}

		@Override
		public long getCapacity() {
			EnergyStorage now = now();
			return now == null ? 0 : now.getCapacity();
		}
	}

	private final class PortFluids implements Storage<FluidVariant> {
		private @Nullable Storage<FluidVariant> now() {
			PlasmaChamberBlockEntity chamber = chamber();
			return chamber == null ? null : chamber.fluidsFrom(outward());
		}

		@Override
		public boolean supportsInsertion() {
			Storage<FluidVariant> now = now();
			return now != null && now.supportsInsertion();
		}

		@Override
		public long insert(FluidVariant fluid, long maxAmount, TransactionContext transaction) {
			Storage<FluidVariant> now = now();
			return now == null ? 0 : now.insert(fluid, maxAmount, transaction);
		}

		@Override
		public boolean supportsExtraction() {
			Storage<FluidVariant> now = now();
			return now != null && now.supportsExtraction();
		}

		@Override
		public long extract(FluidVariant fluid, long maxAmount, TransactionContext transaction) {
			Storage<FluidVariant> now = now();
			return now == null ? 0 : now.extract(fluid, maxAmount, transaction);
		}

		@Override
		public Iterator<StorageView<FluidVariant>> iterator() {
			Storage<FluidVariant> now = now();
			return now == null ? Collections.emptyIterator() : now.iterator();
		}
	}
}
