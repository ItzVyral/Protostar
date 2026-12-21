package fr.vyral.protostar.pipe;

import fr.vyral.protostar.registry.ModBlockEntities;
import java.util.Collections;
import java.util.Iterator;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds nothing and never ticks: tells the networks which pipes are loaded, and lets other mods push fluids in. */
public final class FluidPipeBlockEntity extends BlockEntity {
	private final Storage<FluidVariant> entrance = new InsertionOnlyStorage<>() {
		@Override
		public long insert(FluidVariant fluid, long maxAmount, TransactionContext transaction) {
			PipeNetwork network = level instanceof ServerLevel serverLevel ? PipeNetworks.of(serverLevel).networkAt(worldPosition) : null;
			return network == null ? 0 : network.pushFromOutside(fluid, maxAmount, transaction);
		}

		@Override
		public Iterator<StorageView<FluidVariant>> iterator() {
			return Collections.emptyIterator();
		}
	};

	public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FLUID_PIPE, pos, state);
	}

	public Storage<FluidVariant> entrance() {
		return entrance;
	}
}
