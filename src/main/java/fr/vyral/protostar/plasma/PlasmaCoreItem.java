package fr.vyral.protostar.plasma;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** The core goes one block above the ground, so that the floor of the chamber fits below it. */
public final class PlasmaCoreItem extends MultiblockItem {
	public PlasmaCoreItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public Blueprint plan() {
		return ChamberBlueprint.PLAN;
	}

	@Override
	public @Nullable BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
		BlockPos raised = target(context);
		return raised.equals(context.getClickedPos()) ? context : BlockPlaceContext.at(context, raised, Direction.UP);
	}

	/** Sneaking, or aiming at a port of the floor, puts it exactly there. */
	@Override
	public BlockPos target(BlockPlaceContext context) {
		BlockPos clicked = context.getClickedPos();
		boolean onPort = context.getLevel().getBlockState(clicked.below()).getBlock() instanceof ChamberPortBlock;
		BlockPos raised = clicked.above();
		return context.getClickedFace() == Direction.UP && !context.isSecondaryUseActive() && !onPort && context.getLevel().getBlockState(raised).canBeReplaced(context) ? raised : clicked;
	}
}
