package fr.vyral.protostar.cable;

import fr.vyral.protostar.network.ConduitBlock;
import fr.vyral.protostar.network.NetworkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import team.reborn.energy.api.EnergyStorage;

/** Carries energy between the machines it touches. The work is done by its {@link CableNetwork}. */
public final class CableBlock extends ConduitBlock {
	public static final EnumProperty<Flow> FLOW = EnumProperty.create("flow", Flow.class);

	public CableBlock(BlockBehaviour.Properties properties) {
		super(6, properties);
		registerDefaultState(defaultBlockState().setValue(FLOW, Flow.NONE));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FLOW);
	}

	@Override
	protected boolean serves(Level level, BlockPos machine, Direction side) {
		return EnergyStorage.SIDED.find(level, machine, side) != null;
	}

	@Override
	protected NetworkManager<?> networks(ServerLevel level) {
		return CableNetworks.of(level);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CableBlockEntity(pos, state);
	}
}
