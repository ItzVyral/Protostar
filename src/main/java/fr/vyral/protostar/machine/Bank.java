package fr.vyral.protostar.machine;

import fr.vyral.protostar.fluid.FluidColors;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;

/**
 * Tanks, or batteries, that touch each other and work as one. A bank owns nothing: each block always holds its own share, in its own
 * save. What comes in or out goes straight to the blocks, in the transaction of whoever asks, and the shares are made equal afterwards.
 * Cutting a bank can therefore neither lose nor make anything.
 */
public final class Bank {
	/** Beyond that, a block stays apart. */
	public static final int MOST = 512;

	final MachineKind kind;
	/** From the lowest to the highest: liquids fill the first ones first. */
	final List<MachineBlockEntity> members = new ArrayList<>();
	/** What its tanks hold, or nothing. */
	FluidVariant fluid = FluidVariant.blank();
	/** Whether a neighbour had to stay apart, for want of room. */
	boolean limited;
	/** Whether its shares must be made equal again. */
	boolean changed = true;

	private long counted = Long.MIN_VALUE;
	private long amount;
	private long capacity;
	private long lastAmount = -1;
	private float averageRate;

	Bank(MachineKind kind) {
		this.kind = kind;
	}

	void sort() {
		members.sort(Comparator.<MachineBlockEntity>comparingInt(member -> member.getBlockPos().getY()).thenComparing(MachineBlockEntity::getBlockPos));
	}

	public int size() {
		return members.size();
	}

	/** Where the networks around see it, however many times they touch it. */
	public BlockPos anchor() {
		return members.getFirst().getBlockPos();
	}

	// ---- What everybody reads, counted once for each tick

	/** Counts what is inside, and what came or left since the last tick. */
	void count(long time) {
		if (time == counted) {
			return;
		}
		counted = time;
		amount = amountNow();
		capacity = capacityNow();
		if (lastAmount >= 0) {
			averageRate += (amount - lastAmount - averageRate) * 0.1F;
		}
		lastAmount = amount;
	}

	/** Goes on with the rate of the banks that it comes from: joining a tank moves nothing. */
	void follow(Bank before) {
		averageRate += before.averageRate;
	}

	float rate() {
		return averageRate;
	}

	long amount() {
		return amount;
	}

	long capacity() {
		return capacity;
	}

	float ratio() {
		return capacity == 0 ? 0 : Math.min(1F, (float) amount / capacity);
	}

	private boolean holdsEnergy() {
		return kind == MachineKind.BATTERY;
	}

	private long share(MachineBlockEntity member) {
		return holdsEnergy() ? member.energy.amount() : member.tanks.getFirst().amount;
	}

	private long room(MachineBlockEntity member) {
		return holdsEnergy() ? member.energy.capacity() : member.tanks.getFirst().getCapacity();
	}

	long amountNow() {
		long total = 0;
		for (MachineBlockEntity member : members) {
			total += share(member);
		}
		return total;
	}

	long capacityNow() {
		long total = 0;
		for (MachineBlockEntity member : members) {
			total += room(member);
		}
		return total;
	}

	FluidVariant fluidNow() {
		for (MachineBlockEntity member : members) {
			if (member.tanks.getFirst().amount > 0) {
				return member.tanks.getFirst().variant;
			}
		}
		return FluidVariant.blank();
	}

	FluidVariant fluidOrNone() {
		return holdsEnergy() ? FluidVariant.blank() : fluidNow();
	}

	/** How full a battery looks when the whole bank fills like a glass, from the bottom of the lowest block. */
	float lightIn(MachineBlockEntity member) {
		int bottom = members.getFirst().getBlockPos().getY();
		int height = members.getLast().getBlockPos().getY() - bottom + 1;
		return Math.clamp(ratio() * height - (member.getBlockPos().getY() - bottom), 0F, 1F);
	}

	// ---- What comes and goes

	long insertEnergy(long most, TransactionContext transaction) {
		long left = most;
		for (MachineBlockEntity member : members) {
			if (left == 0) {
				break;
			}
			left -= member.energy.insert(left, left, transaction);
		}
		return most - left;
	}

	long extractEnergy(long most, TransactionContext transaction) {
		long left = most;
		for (int index = members.size() - 1; index >= 0 && left > 0; index--) {
			left -= members.get(index).energy.extract(left, left, transaction);
		}
		return most - left;
	}

	private long insertFluid(FluidVariant wanted, long most, TransactionContext transaction) {
		FluidVariant held = fluidNow();
		if (!held.isBlank() && !held.equals(wanted)) {
			return 0;
		}
		long left = most;
		for (MachineBlockEntity member : members) {
			if (left == 0) {
				break;
			}
			left -= member.tanks.getFirst().insert(wanted, left, transaction);
		}
		return most - left;
	}

	private long extractFluid(FluidVariant wanted, long most, TransactionContext transaction) {
		long left = most;
		for (int index = members.size() - 1; index >= 0 && left > 0; index--) {
			left -= members.get(index).tanks.getFirst().extract(wanted, left, transaction);
		}
		return most - left;
	}

	/** The whole bank, as seen through any of its blocks. It looks for its bank each time: groups come and go. */
	static final class Tank implements SingleSlotStorage<FluidVariant> {
		private final MachineBlockEntity member;
		private final MachineTank own;

		Tank(MachineBlockEntity member, MachineTank own) {
			this.member = member;
			this.own = own;
		}

		@Override
		public long insert(FluidVariant fluid, long most, TransactionContext transaction) {
			Bank bank = member.membership().bank;
			return bank == null ? own.insert(fluid, most, transaction) : bank.insertFluid(fluid, most, transaction);
		}

		@Override
		public long extract(FluidVariant fluid, long most, TransactionContext transaction) {
			Bank bank = member.membership().bank;
			return bank == null ? own.extract(fluid, most, transaction) : bank.extractFluid(fluid, most, transaction);
		}

		@Override
		public boolean isResourceBlank() {
			return getResource().isBlank();
		}

		@Override
		public FluidVariant getResource() {
			Bank bank = member.membership().bank;
			return bank == null ? own.variant : bank.fluidNow();
		}

		@Override
		public long getAmount() {
			Bank bank = member.membership().bank;
			return bank == null ? own.amount : bank.amountNow();
		}

		@Override
		public long getCapacity() {
			Bank bank = member.membership().bank;
			return bank == null ? own.getCapacity() : bank.capacityNow();
		}
	}

	// ---- Equal shares

	/** Gases and energy: the same proportion everywhere. Liquids: layer after layer, from the bottom. The total never changes. */
	void level() {
		changed = false;
		if (members.size() < 2) {
			return;
		}
		long total = amountNow();
		long room = capacityNow();
		boolean layers = !holdsEnergy() && FluidColors.isLiquid(fluid) && total < room;
		if (!layers) {
			spread(0, members.size(), total);
			return;
		}
		int from = 0;
		while (from < members.size()) {
			int height = members.get(from).getBlockPos().getY();
			int to = from;
			long layer = 0;
			while (to < members.size() && members.get(to).getBlockPos().getY() == height) {
				layer += room(members.get(to++));
			}
			long poured = Math.min(total, layer);
			spread(from, to, poured);
			total -= poured;
			from = to;
		}
	}

	/** Shares an amount between some of the members, by their size. The few units left by the division go to the first ones. */
	private void spread(int from, int to, long total) {
		long room = 0;
		for (int index = from; index < to; index++) {
			room += room(members.get(index));
		}
		if (room == 0) {
			return;
		}
		long left = total;
		for (int index = from; index < to; index++) {
			left -= part(total, room(members.get(index)), room);
		}
		for (int index = from; index < to; index++) {
			long share = part(total, room(members.get(index)), room);
			if (left > 0) {
				share++;
				left--;
			}
			give(members.get(index), share);
		}
	}

	/** Exact even for the biggest bank of the biggest tanks: the product would not always fit. */
	private static long part(long total, long own, long room) {
		return Math.multiplyHigh(total, own) == 0 && total * own >= 0 ? total * own / room : java.math.BigInteger.valueOf(total).multiply(java.math.BigInteger.valueOf(own)).divide(java.math.BigInteger.valueOf(room)).longValueExact();
	}

	private void give(MachineBlockEntity member, long share) {
		if (share(member) == share) {
			return;
		}
		if (holdsEnergy()) {
			member.energy.setAmount(share);
		} else {
			MachineTank tank = member.tanks.getFirst();
			tank.amount = share;
			tank.variant = share == 0 ? FluidVariant.blank() : fluid;
		}
		member.shareChanged();
	}
}
