package fr.vyral.protostar.cable;

import fr.vyral.protostar.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import team.reborn.energy.api.EnergyStorage;

/**
 * Holds nothing and never ticks. It tells the networks which cables are loaded,
 * and lets the generators of other mods push their energy into the network.
 */
public final class CableBlockEntity extends BlockEntity {
	private final EnergyStorage entrance = new EnergyStorage() {
		@Override
		public long insert(long maxAmount, TransactionContext transaction) {
			CableNetwork network = level instanceof ServerLevel serverLevel ? CableNetworks.of(serverLevel).networkAt(worldPosition) : null;
			return network == null ? 0 : network.pushFromOutside(maxAmount, transaction);
		}

		@Override
		public boolean supportsExtraction() {
			return false;
		}

		@Override
		public long extract(long maxAmount, TransactionContext transaction) {
			return 0;
		}

		@Override
		public long getAmount() {
			return 0;
		}

		@Override
		public long getCapacity() {
			return CableNetwork.THROUGHPUT;
		}
	};

	public CableBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ENERGY_CABLE, pos, state);
	}

	public EnergyStorage entrance() {
		return entrance;
	}
}
