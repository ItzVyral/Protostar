package fr.vyral.protostar.pipe;

import fr.vyral.protostar.network.ConduitBlock;
import fr.vyral.protostar.network.NetworkManager;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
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

/** Carries fluids and gases between the machines it touches. The work is done by its {@link PipeNetwork}. */
public final class FluidPipeBlock extends ConduitBlock {
	public static final EnumProperty<PipeContent> CONTENT = EnumProperty.create("content", PipeContent.class);

	public FluidPipeBlock(BlockBehaviour.Properties properties) {
		super(8, properties);
		registerDefaultState(defaultBlockState().setValue(CONTENT, PipeContent.NONE));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(CONTENT);
	}

	@Override
	protected boolean serves(Level level, BlockPos machine, Direction side) {
		// Cauldrons have no block entity: nothing tells the network when they unload.
		return level.getBlockState(machine).hasBlockEntity() && FluidStorage.SIDED.find(level, machine, side) != null;
	}

	@Override
	protected NetworkManager<?> networks(ServerLevel level) {
		return PipeNetworks.of(level);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new FluidPipeBlockEntity(pos, state);
	}
}
