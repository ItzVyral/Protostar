package fr.vyral.protostar.star;

import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Four open claws. While its pieces fly around the star, nobody may take it away: they would find no place to come back to. */
public final class StarForgeBlock extends MachineBlock {
	public StarForgeBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, VoxelShape shape, BlockBehaviour.Properties properties) {
		super(kind, type, shape, properties);
	}

	@Override
	protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof StarForgeBlockEntity forge && forge.flying() ? 0 : super.getDestroyProgress(state, player, level, pos);
	}
}
