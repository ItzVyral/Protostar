package fr.vyral.protostar.network;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Blocks of one kind that touch each other: cables, pipes or rails. Kept up to date by a {@link NetworkManager}. */
public abstract class Cluster {
	protected final ServerLevel level;
	private final LongSet members = new LongOpenHashSet();
	/** Blocks whose surroundings changed since the last tick. */
	protected final LongSet dirtyMembers = new LongOpenHashSet();

	protected Cluster(ServerLevel level) {
		this.level = level;
	}

	public final LongSet members() {
		return members;
	}

	protected void add(long member, BlockEntity blockEntity) {
		members.add(member);
		dirtyMembers.add(member);
	}

	protected void neighbourChanged(long member) {
		dirtyMembers.add(member);
	}

	public abstract void tick();
}
