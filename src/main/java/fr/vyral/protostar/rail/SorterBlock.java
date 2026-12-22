package fr.vyral.protostar.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A rail around a crystal that resonates with some items, and only lets those into the chests it touches. */
public final class SorterBlock extends RailBlock {
	public SorterBlock(BlockBehaviour.Properties properties) {
		super(7, properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SorterBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SorterBlockEntity sorter) {
			player.openMenu(sorter);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		return stack.is(fr.vyral.protostar.registry.ModItems.TUNING_WRENCH) ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
	}
}
