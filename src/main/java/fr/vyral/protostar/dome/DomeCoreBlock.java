package fr.vyral.protostar.dome;

import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.PartPlacer;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.Survivors;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The console, on the anchor of the star. */
public final class DomeCoreBlock extends MachineBlock {
	/** Long enough to come down from the highest walkway. */
	private static final int SPARED = 400;

	public DomeCoreBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, VoxelShape shape, BlockBehaviour.Properties properties) {
		super(kind, type, shape, properties);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return level.getBlockState(pos.below()).is(ModBlocks.STAR_ANCHOR);
	}

	/** With a missing part in hand, it flies to its place. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		InteractionResult placed = level.getBlockEntity(pos) instanceof MultiblockCore core ? PartPlacer.place(core, level, player, hand) : null;
		return placed == null ? super.useItemOn(stack, state, level, pos, player, hand, hit) : placed;
	}

	/** The floors go with it: nobody pays for that fall. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		if (DomeIndex.of(level).at(pos.below()) != null) {
			Survivors.protectAll(level, DomeShape.middle(pos.below()).add(0, 24, 0), 90, SPARED);
			DomeIndex.remove(level, pos.below());
			DomeCoreBlockEntity.darken(level, pos);
		}
	}
}
