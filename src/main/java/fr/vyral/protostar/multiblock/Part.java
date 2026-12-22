package fr.vyral.protostar.multiblock;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What must stand in a cell of a multiblock: one of several blocks, or nothing at all.
 *
 * @param options the accepted blocks. The first one is the usual choice
 */
public record Part(String id, List<Block> options) {
	/** A cell that must stay free. */
	public static final Part EMPTY = new Part("empty", List.of());

	public static Part of(String id, Block... options) {
		return new Part(id, List.of(options));
	}

	public boolean empty() {
		return options.isEmpty();
	}

	public boolean accepts(BlockState state) {
		return empty() ? state.isAir() : accepts(state.getBlock());
	}

	public boolean accepts(Block block) {
		return options.contains(block);
	}
}
