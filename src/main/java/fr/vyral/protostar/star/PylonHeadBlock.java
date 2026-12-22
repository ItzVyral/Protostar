package fr.vyral.protostar.star;

import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The top of a pylon. It holds the ampoule of plasma that starts the star, then the field that keeps it. */
public final class PylonHeadBlock extends PartBlock {
	/** An ampoule waits in it. */
	public static final BooleanProperty PRIMED = BooleanProperty.create("primed");
	/** It pulls on a star, or on one that is being born. */
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	public PylonHeadBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(PRIMED, false).setValue(LIT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(PRIMED, LIT);
	}

	public static int light(BlockState state) {
		return state.getValue(LIT) ? 12 : state.getValue(PRIMED) ? 7 : 0;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.is(ModItems.PLASMA_AMPOULE) || state.getValue(PRIMED) || state.getValue(LIT)) {
			return super.useItemOn(stack, state, level, pos, player, hand, hit);
		}
		if (level instanceof ServerLevel serverLevel) {
			stack.consume(1, player);
			level.setBlock(pos, state.setValue(PRIMED, true), Block.UPDATE_CLIENTS);
			level.playSound(null, pos, ModSounds.PART_PLACED, SoundSource.BLOCKS, 1, 1.3F);
			serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 14, 0.25, 0.25, 0.25, 0.1);
		}
		return InteractionResult.SUCCESS;
	}

	/** Sneaking with an empty hand takes the ampoule back. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.isSecondaryUseActive() || !state.getValue(PRIMED) || state.getValue(LIT)) {
			return super.useWithoutItem(state, level, pos, player, hit);
		}
		if (!level.isClientSide()) {
			level.setBlock(pos, state.setValue(PRIMED, false), Block.UPDATE_CLIENTS);
			player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.PLASMA_AMPOULE), Prediction.SERVER_ONLY);
			level.playSound(null, pos, ModSounds.PART_PLACED, SoundSource.BLOCKS, 1, 0.8F);
		}
		return InteractionResult.SUCCESS;
	}
}
