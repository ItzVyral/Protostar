package fr.vyral.protostar.plasma;

import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.PartPlacer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The column in the middle of the chamber. The plasma turns around it, so the light of the whole room comes from here. */
public final class PlasmaCoreBlock extends MachineBlock {
	public static final int BRIGHTEST = 3;
	/** The light follows the heat, and not whether the machine works: cold plasma must not shine. */
	public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, BRIGHTEST);

	public PlasmaCoreBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, VoxelShape shape, BlockBehaviour.Properties properties) {
		super(kind, type, shape, properties);
		registerDefaultState(defaultBlockState().setValue(GLOW, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(GLOW);
	}

	/** With a missing part in hand, it flies to its place. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		InteractionResult placed = level.getBlockEntity(pos) instanceof MultiblockCore core ? PartPlacer.place(core, level, player, hand) : null;
		return placed == null ? super.useItemOn(stack, state, level, pos, player, hand, hit) : placed;
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		PlasmaChamberBlockEntity.releasePorts(level, pos);
	}
}
