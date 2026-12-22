package fr.vyral.protostar.network;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Blocks of one kind that touch each other: cables, pipes or rails. Kept up to date by a {@link NetworkManager}. */
public abstract class Cluster {
	protected final ServerLevel level;
	private final LongSet members = new LongOpenHashSet();
	/** Blocks whose surroundings changed and must be looked at again. */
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

	/**
	 * Empties the list before anything is looked at: finding a machine can load a chunk, whose events add to the list
	 * while it is being read.
	 */
	protected final long[] takeDirtyMembers() {
		long[] members = dirtyMembers.toLongArray();
		dirtyMembers.clear();
		return members;
	}

	/** Whether the chunk is really there: a chunk that is only expected would block the game until it arrives. */
	public static boolean isPresent(ServerLevel level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) != null;
	}

	/** The machines and the chests that this network serves. */
	public abstract Collection<BlockPos> touched();

	public abstract void tick();
}
