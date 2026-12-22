package fr.vyral.protostar.multiblock;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What must stand in a cell of a multiblock: one of several blocks, or nothing at all.
 *
 * @param options the accepted blocks. The first one is the usual choice
 * @param choice  the player chooses between them. The last one then only fills the hole
 * @param joins   it joins its neighbours, like a pane
 */
public record Part(String id, List<Block> options, boolean choice, boolean joins) {
	/** A cell that must stay free. */
	public static final Part EMPTY = new Part("empty", List.of(), false, false);

	public static Part of(String id, Block... options) {
		return new Part(id, List.of(options), false, false);
	}

	public static Part choiceOf(String id, Block... options) {
		return new Part(id, List.of(options), true, false);
	}

	public static Part paneOf(String id, Block block) {
		return new Part(id, List.of(block), false, true);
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
