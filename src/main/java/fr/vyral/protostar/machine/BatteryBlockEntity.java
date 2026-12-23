package fr.vyral.protostar.machine;

import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** A glass column filled with light. Its level can be read from across the base. */
public final class BatteryBlockEntity extends MachineBlockEntity {
	/** For the interface: how many batteries work together, what this one holds, and whether a neighbour had to stay apart. */
	public static final int DIAL_COUNT = 0;
	public static final int DIAL_OWN = 1;
	public static final int DIAL_LIMITED = 2;
	/** What {@link #detail} is worth when the light fills this block. */
	public static final float FULL_DETAIL = 16;

	private boolean wasFull;

	public BatteryBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.BATTERY, MachineKind.BATTERY, pos, state);
	}

	@Override
	protected void work(ServerLevel level) {
		Bank bank = bank();
		if (bank == null) {
			// Its first tick: the groups are made at the end of it.
			return;
		}
		bank.count(level.getGameTime());
		long amount = bank.amount();
		float averageRate = bank.rate();
		boolean full = amount >= bank.capacity();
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

	private float rate() {
		Bank bank = bank();
		return bank == null ? 0 : bank.rate();
	}

	/** How high the light is in this block: a wall of batteries fills like one glass. */
	@Override
	protected float detail() {
		Bank bank = bank();
		return FULL_DETAIL * (bank == null ? energy.ratio() : bank.lightIn(this));
	}

	/** The whole group first, then what is in this very block. */
	@Override
	public MachineView view() {
		MachineView own = super.view();
		Bank bank = bank();
		return bank == null ? own : new MachineView(bank.amountNow(), bank.capacityNow(), own.rate(), own.intensity(), own.secondary(), own.progress(), own.status(), own.statusValue(), own.faces(), own.tanks(), own.dials());
	}

	@Override
	protected int[] dials() {
		Bank bank = bank();
		return new int[] {bank == null ? 1 : bank.size(), (int) energy.amount(), bank != null && bank.limited ? 1 : 0};
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return Math.min(1, Math.abs(rate()) / 80);
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return Math.round(rate());
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}
}
