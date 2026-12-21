package fr.vyral.protostar.network;

import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

/** What a network may still carry this tick. Takes part in transactions, since other mods can push at any time. */
public final class Budget extends SnapshotParticipant<Long> {
	private final long perTick;
	public long left;

	public Budget(long perTick) {
		this.perTick = perTick;
		this.left = perTick;
	}

	public long used() {
		return perTick - left;
	}

	public void renew() {
		left = perTick;
	}

	@Override
	protected Long createSnapshot() {
		return left;
	}

	@Override
	protected void readSnapshot(Long snapshot) {
		left = snapshot;
	}
}
