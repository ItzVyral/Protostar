package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** A glass column filled with light. Its level can be read from across the base. */
public final class BatteryBlockEntity extends MachineBlockEntity {
	private long lastAmount = -1;
	private float averageRate;
	private boolean wasFull;

	public BatteryBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.BATTERY, MachineKind.BATTERY, pos, state);
	}

	@Override
	protected void work(ServerLevel level) {
		long amount = energy.amount();
		if (lastAmount >= 0) {
			averageRate += (amount - lastAmount - averageRate) * 0.1F;
		}
		lastAmount = amount;
		boolean full = energy.room() == 0;
		if (full && !wasFull) {
			celebrate(level, "battery_full");
		}
		wasFull = full;
		if (Math.abs(averageRate) >= 0.5F) {
			report(averageRate > 0 ? MachineStatus.CHARGING : MachineStatus.DISCHARGING, Math.round(Math.abs(averageRate)));
		} else if (full) {
			report(MachineStatus.BATTERY_FULL, 0);
		} else {
			report(amount == 0 ? MachineStatus.BATTERY_EMPTY : MachineStatus.BATTERY_IDLE, 0);
		}
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return Math.min(1, Math.abs(averageRate) / 80);
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return Math.round(averageRate);
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}
}
