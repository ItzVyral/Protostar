package fr.vyral.protostar.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The block entity at the heart of a multiblock. It owns everything: the other blocks only know where it is. */
public interface MultiblockCore {
	BlockPos getBlockPos();

	Blueprint blueprint();

	/** Whether every part is in place, on both sides of the game. */
	boolean isWhole();

	/** A part has just appeared or vanished. Only called on the server. */
	void partChanged(ServerLevel level, BlockPos pos);
}
