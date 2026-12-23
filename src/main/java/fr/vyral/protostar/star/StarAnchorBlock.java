package fr.vyral.protostar.star;

import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.PartPlacer;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The middle of the ring. While a star hangs above it, nothing can take it away. */
public final class StarAnchorBlock extends MachineBlock {
	public static final BooleanProperty BURNING = BooleanProperty.create("burning");

	public StarAnchorBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, VoxelShape shape, BlockBehaviour.Properties properties) {
		super(kind, type, shape, properties);
		registerDefaultState(defaultBlockState().setValue(BURNING, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(BURNING);
	}

	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return state.getValue(BURNING) ? 0 : super.getDestroyProgress(state, player, level, pos);
	}

	/** With a missing part in hand, it flies to its place. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.is(ModBlocks.DOME_CORE.asItem())) {
			// The console goes on top of it.
			return InteractionResult.PASS;
		}
		InteractionResult placed = level.getBlockEntity(pos) instanceof MultiblockCore core ? PartPlacer.place(core, level, player, hand) : null;
		return placed == null ? super.useItemOn(stack, state, level, pos, player, hand, hit) : placed;
	}

	/** Gone for good, by the hand of somebody in creative mode or by a command: the star fades by itself. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		StarIndex.fade(level, pos);
		StarAnchorBlockEntity.darkenHeads(level, pos);
	}
}
