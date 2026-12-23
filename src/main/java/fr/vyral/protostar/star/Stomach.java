package fr.vyral.protostar.star;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** What a black hole does with the land that a {@link Crater} brings to it. Whatever it refuses stays in the world, and the meal stops there when nothing works any more. */
public interface Stomach {
	/** Blocks that are only themselves, all in one chunk. @return whether they are gone */
	boolean plain(LevelChunk chunk, List<BlockPos> places);

	/** A block with all that it holds, and its other half if it has one. @return whether it is gone */
	boolean whole(BlockPos pos);

	/** After a refusal, whether it was only for that one. */
	default boolean works() {
		return true;
	}

	/** Whether a block has to go through {@link #whole}. */
	boolean holdsSomething(BlockState state);

	/** Whether it leaves as steam, and never comes back. */
	boolean isSteam(BlockState state);
}
