package fr.vyral.protostar.cable;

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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/** Carries energy between the machines it touches. The work is done by its {@link CableNetwork}. */
public final class CableBlock extends PipeBlock implements EntityBlock {
	public static final EnumProperty<Flow> FLOW = EnumProperty.create("flow", Flow.class);

	public CableBlock(BlockBehaviour.Properties properties) {
		super(6, properties);
		BlockState state = stateDefinition.any().setValue(FLOW, Flow.NONE);
		for (var connection : PROPERTY_BY_DIRECTION.values()) {
			state = state.setValue(connection, false);
		}
		registerDefaultState(state);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, FLOW);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return connected(defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	private static BlockState connected(BlockState state, Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			state = state.setValue(PROPERTY_BY_DIRECTION.get(side), connects(level, pos.relative(side), side));
		}
		return state;
	}

	private static boolean connects(Level level, BlockPos neighbour, Direction side) {
		return level.getBlockState(neighbour).getBlock() instanceof CableBlock || EnergyStorage.SIDED.find(level, neighbour, side.getOpposite()) != null;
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
			CableNetworks.of(serverLevel).neighbourChanged(pos);
		}
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CableBlockEntity(pos, state);
	}
}
