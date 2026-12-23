package fr.vyral.protostar.plasma;

import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.multiblock.PortCore;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** The only way in and out of a chamber: cables, pipes, rails and hoppers all plug in here. */
public final class ChamberPortBlock extends PartBlock implements EntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
	public static final EnumProperty<Signal> SIGNAL = MachineBlock.SIGNAL;

	public ChamberPortBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIGNAL, Signal.OFF));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, SIGNAL);
	}

	/** Looks away from the core it is placed for, or away from the block it is placed against. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		MultiblockCore core = CoreIndex.at(context.getLevel(), context.getClickedPos());
		Blueprint.Cell cell = core == null ? null : core.blueprint().at(core.getBlockPos(), context.getClickedPos());
		return defaultBlockState().setValue(FACING, cell == null ? context.getClickedFace() : cell.outward());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ChamberPortBlockEntity(pos, state);
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ChamberPortBlockEntity port && port.chamber() instanceof PortCore core) {
			core.redstoneChanged();
		}
	}

	/** Pours and fills buckets, through the tanks of the chamber. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.isEmpty() && level.getBlockEntity(pos) instanceof ChamberPortBlockEntity port) {
			var fluids = port.fluidsFrom(hit.getDirection());
			if (fluids != null && FluidStorageUtil.interactWithFluidStorage(fluids, player, hand)) {
				return InteractionResult.SUCCESS_SERVER;
			}
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	/** A thermometer: 12 at the limit. */
	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof ChamberPortBlockEntity port && port.chamber() != null ? port.chamber().comparatorSignal() : 0;
	}
}
