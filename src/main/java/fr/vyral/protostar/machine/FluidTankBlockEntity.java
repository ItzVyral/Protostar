package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Holds one fluid or one gas behind glass. Its level can be read from afar. */
public final class FluidTankBlockEntity extends MachineBlockEntity {
	private long lastAmount = -1;
	private float averageRate;

	public FluidTankBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FLUID_TANK, MachineKind.FLUID_TANK, pos, state);
	}

	@Override
	protected void work(ServerLevel level) {
		MachineTank tank = tanks.getFirst();
		if (lastAmount >= 0) {
			averageRate += (tank.amount - lastAmount - averageRate) * 0.1F;
		}
		lastAmount = tank.amount;
		if (Math.abs(averageRate) > 40) {
			report(averageRate > 0 ? MachineStatus.FILLING : MachineStatus.EMPTYING, 0);
		} else {
			report(tank.amount == 0 ? MachineStatus.TANK_EMPTY : tank.room() == 0 ? MachineStatus.TANK_FULL : MachineStatus.TANK_IDLE, 0);
		}
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return 0;
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return 0;
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}
}
