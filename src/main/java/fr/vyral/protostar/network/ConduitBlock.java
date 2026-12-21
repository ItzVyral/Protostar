package fr.vyral.protostar.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;

/** A cable or a pipe: reaches towards its own kind, and towards the machines it can serve. */
public abstract class ConduitBlock extends PipeBlock implements EntityBlock {
	protected ConduitBlock(float size, BlockBehaviour.Properties properties) {
		super(size, properties);
		BlockState state = stateDefinition.any();
		for (var connection : PROPERTY_BY_DIRECTION.values()) {
			state = state.setValue(connection, false);
		}
		registerDefaultState(state);
	}

	/** Whether the machine at this place can be served from the given side of it. */
	protected abstract boolean serves(Level level, BlockPos machine, Direction side);

	protected abstract NetworkManager<?> networks(ServerLevel level);

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
	}

	private boolean connects(Level level, BlockPos neighbour, Direction side) {
		return level.getBlockState(neighbour).is(this) || serves(level, neighbour, side.getOpposite());
	}

	private BlockState connected(BlockState state, Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			state = state.setValue(PROPERTY_BY_DIRECTION.get(side), connects(level, pos.relative(side), side));
		}
		return state;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return connected(defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader reader, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos neighbour, BlockState neighbourState, RandomSource random) {
		return reader instanceof Level level ? state.setValue(PROPERTY_BY_DIRECTION.get(side), connects(level, neighbour, side)) : state;
	}

	/** Also called when a machine closes or opens a side, which does not change its shape. */
	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		if (level instanceof ServerLevel serverLevel) {
			BlockState updated = connected(state, level, pos);
			if (updated != state) {
				level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
			}
			networks(serverLevel).neighbourChanged(pos);
		}
	}
}
