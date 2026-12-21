package fr.vyral.protostar.machine;

import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

/**
 * The energy held by a machine. When an upgrade is removed, energy above the new capacity is kept:
 * it can still be used, but nothing more can come in.
 */
public final class MachineEnergy extends SnapshotParticipant<Long> {
	private final Runnable onChange;
	private long amount;
	private long capacity;

	MachineEnergy(long capacity, Runnable onChange) {
		this.capacity = capacity;
		this.onChange = onChange;
	}

	public long amount() {
		return amount;
	}

	public long capacity() {
		return capacity;
	}

	public long room() {
		return Math.max(0, capacity - amount);
	}

	public float ratio() {
		return capacity == 0 ? 0 : Math.min(1F, (float) amount / capacity);
	}

	void setCapacity(long capacity) {
		this.capacity = capacity;
	}

	public void setAmount(long amount) {
		this.amount = Math.max(0, amount);
	}

	/** Takes what is available, up to the given quantity, for the machine's own work. */
	public long consume(long wanted) {
		long used = Math.min(amount, wanted);
		if (used > 0) {
			amount -= used;
			onChange.run();
		}
		return used;
	}

	/** Adds energy produced by the machine itself. Returns what really fitted. */
	public long produce(long produced) {
		long added = Math.min(room(), produced);
		if (added > 0) {
			amount += added;
			onChange.run();
		}
		return added;
	}

	long insert(long maxAmount, long limit, TransactionContext transaction) {
		StoragePreconditions.notNegative(maxAmount);
		long inserted = Math.min(Math.min(maxAmount, limit), room());
		if (inserted > 0) {
			updateSnapshots(transaction);
			amount += inserted;
		}
		return inserted;
	}

	long extract(long maxAmount, long limit, TransactionContext transaction) {
		StoragePreconditions.notNegative(maxAmount);
		long extracted = Math.min(Math.min(maxAmount, limit), amount);
		if (extracted > 0) {
			updateSnapshots(transaction);
			amount -= extracted;
		}
		return extracted;
	}

	@Override
	protected Long createSnapshot() {
		return amount;
	}

	@Override
	protected void readSnapshot(Long snapshot) {
		amount = snapshot;
	}

	@Override
	protected void onFinalCommit() {
		onChange.run();
	}
}
