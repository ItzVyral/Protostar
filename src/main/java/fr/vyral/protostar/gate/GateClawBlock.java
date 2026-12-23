package fr.vyral.protostar.gate;

import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.PartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** One of the four claws. It bends towards the middle of its gate: facing north, it stands in the corner of the north and the west. */
public final class GateClawBlock extends PartBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	/** Whether it holds a hole in space right now. */
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

	public GateClawBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FACING, OPEN);
	}

	/** The way a claw must face when it stands at this place around its core. */
	public static Direction corner(BlockPos offset) {
		return offset.getX() < 0 ? offset.getZ() < 0 ? Direction.NORTH : Direction.WEST : offset.getZ() < 0 ? Direction.EAST : Direction.SOUTH;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		MultiblockCore core = CoreIndex.at(context.getLevel(), context.getClickedPos());
		return defaultBlockState().setValue(FACING, core != null && core.blueprint() == GateBlueprint.PLAN ? corner(context.getClickedPos().subtract(core.getBlockPos())) : context.getHorizontalDirection());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}
}
