package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.item.MachineBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** The core of a multiblock in hand: its whole plan is shown around the place where it would go. */
public abstract class MultiblockItem extends MachineBlockItem {
	protected MultiblockItem(Block block, Properties properties) {
		super(block, properties);
	}

	public abstract Blueprint plan();

	/** Where a click would put the core. */
	public BlockPos target(BlockPlaceContext context) {
		return context.getClickedPos();
	}
}
