package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** A block that may belong to a multiblock. Alone, it is only a nice wall. In its place, a click opens the machine. */
public class PartBlock extends Block {
	public PartBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		super.onPlace(state, level, pos, oldState, movedByPiston);
		if (!oldState.is(this) && level instanceof ServerLevel serverLevel) {
			CoreIndex.changed(serverLevel, pos);
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		CoreIndex.changed(level, pos);
	}

	/** With a missing part in hand, it flies to its place. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		MultiblockCore core = CoreIndex.at(level, pos);
		InteractionResult placed = core == null ? null : PartPlacer.place(core, level, player, hand);
		if (placed != null) {
			return placed;
		}
		// Let the wrench and the tablet work instead of opening the interface.
		return stack.is(ModItems.TUNING_WRENCH) || stack.is(ModItems.LINK_TABLET) || stack.is(ModItems.SPACE_THREAD) ? InteractionResult.PASS : super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		MachineBlockEntity machine = machineBehind(level, pos);
		if (machine == null) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			// The wall may stand outside of a protected place, and its machine inside.
			if (serverPlayer.level().mayInteract(serverPlayer, machine.getBlockPos())) {
				serverPlayer.openMenu(machine);
			} else {
				serverPlayer.sendOverlayMessage(Component.translatable("message.protostar.glove_protected"));
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** The machine that this block is a part of, once it is whole. */
	public static @Nullable MachineBlockEntity machineBehind(Level level, BlockPos pos) {
		return CoreIndex.at(level, pos) instanceof MachineBlockEntity machine && ((MultiblockCore) machine).isWhole() ? machine : null;
	}
}
