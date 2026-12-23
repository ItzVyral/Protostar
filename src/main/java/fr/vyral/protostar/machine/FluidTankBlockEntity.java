package fr.vyral.protostar.machine;

import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.registry.ModBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Holds one fluid or one gas behind glass. Its level can be read from afar. */
public final class FluidTankBlockEntity extends MachineBlockEntity {
	/** For the interface: how many tanks work together, then what this one holds, in thousandths of a bucket. */
	public static final int DIAL_COUNT = 0;
	public static final int DIAL_OWN = 1;
	/** In thousandths of a bucket for each second. */
	public static final int DIAL_RATE = 2;
	/** 1 when a neighbour had to stay apart, because there are already too many. */
	public static final int DIAL_LIMITED = 3;
	private static final int MILLIBUCKET = 81;

	public FluidTankBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FLUID_TANK, MachineKind.FLUID_TANK, pos, state);
	}

	@Override
	protected void work(ServerLevel level) {
		Bank bank = bank();
		if (bank == null) {
			// Its first tick: the groups are made at the end of it.
			return;
		}
		bank.count(level.getGameTime());
		if (Math.abs(bank.rate()) > 40) {
			report(bank.rate() > 0 ? MachineStatus.FILLING : MachineStatus.EMPTYING, 0);
		} else {
			report(bank.amount() == 0 ? MachineStatus.TANK_EMPTY : bank.amount() >= bank.capacity() ? MachineStatus.TANK_FULL : MachineStatus.TANK_IDLE, 0);
		}
	}

	/** The whole group first, then what is in this very block. */
	@Override
	public MachineView view() {
		MachineView own = super.view();
		Bank bank = bank();
		if (bank == null) {
			return own;
		}
		return new MachineView(own.energy(), own.capacity(), own.rate(), own.intensity(), own.secondary(), own.progress(), own.status(), own.statusValue(), own.faces(),
				List.of(new MachineView.TankView(bank.fluidNow(), bank.amountNow(), bank.capacityNow())), own.dials());
	}

	@Override
	protected int[] dials() {
		Bank bank = bank();
		return bank == null ? new int[] {1, 0, 0, 0} : new int[] {bank.size(), (int) (tanks.getFirst().amount / MILLIBUCKET), Math.round(bank.rate() * 20 / MILLIBUCKET), bank.limited ? 1 : 0};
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
