package fr.vyral.protostar.plasma;

import fr.vyral.protostar.multiblock.PartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Glass that melts into its neighbours: the rims only stay around the whole window. */
public final class ChamberGlassBlock extends PartBlock {
	/** On a wall of the chamber: the window then has a plain sill, instead of a view into the frames below. */
	public static final BooleanProperty FLOOR = BooleanProperty.create("floor");

	public ChamberGlassBlock(BlockBehaviour.Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any();
		for (var link : PipeBlock.PROPERTY_BY_DIRECTION.values()) {
			state = state.setValue(link, false);
		}
		registerDefaultState(state.setValue(FLOOR, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		PipeBlock.PROPERTY_BY_DIRECTION.values().forEach(builder::add);
		builder.add(FLOOR);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = defaultBlockState().setValue(FLOOR, isWall(context.getLevel().getBlockState(context.getClickedPos().below())));
		for (Direction side : Direction.values()) {
			state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), context.getLevel().getBlockState(context.getClickedPos().relative(side)).is(this));
		}
		return state;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos neighbour, BlockState neighbourState, RandomSource random) {
		BlockState joined = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), neighbourState.is(this));
		return side == Direction.DOWN ? joined.setValue(FLOOR, isWall(neighbourState)) : joined;
	}

	private static boolean isWall(BlockState below) {
		return ChamberBlueprint.CASING.accepts(below) || ChamberBlueprint.PORT.accepts(below);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		BlockState turned = state;
		for (Direction side : Direction.values()) {
			turned = turned.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(rotation.rotate(side)), state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side)));
		}
		return turned;
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		BlockState mirrored = state;
		for (Direction side : Direction.values()) {
			mirrored = mirrored.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(mirror.mirror(side)), state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side)));
		}
		return mirrored;
	}

	// ---- Clear like any other glass

	@Override
	protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return 1;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
