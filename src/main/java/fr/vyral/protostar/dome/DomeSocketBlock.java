package fr.vyral.protostar.dome;

import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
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

/** The top of a foot. It holds a folded rib, then a cannon: broken, it gives back all that it holds. */
public final class DomeSocketBlock extends PartBlock {
	public static final BooleanProperty RIB = BooleanProperty.create("rib");
	public static final BooleanProperty CANNON = BooleanProperty.create("cannon");
	/** Its dome holds something. */
	public static final BooleanProperty LIT = BooleanProperty.create("lit");

	public DomeSocketBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(RIB, false).setValue(CANNON, false).setValue(LIT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(RIB, CANNON, LIT);
	}

	public static int light(BlockState state) {
		return state.getValue(LIT) ? 11 : state.getValue(RIB) ? 4 : 0;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		boolean rib = stack.is(ModItems.DOME_RIB);
		if (!rib && !stack.is(ModItems.DOME_CANNON)) {
			return super.useItemOn(stack, state, level, pos, player, hand, hit);
		}
		if (state.getValue(rib ? RIB : CANNON)) {
			return InteractionResult.PASS;
		}
		if (!rib && !state.getValue(RIB)) {
			if (!level.isClientSide()) {
				player.sendOverlayMessage(Component.translatable("message.protostar.dome_rib_first"));
			}
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel serverLevel) {
			stack.consume(1, player);
			level.setBlock(pos, state.setValue(rib ? RIB : CANNON, true), Block.UPDATE_CLIENTS);
			level.playSound(null, pos, ModSounds.PART_PLACED, SoundSource.BLOCKS, 1.2F, 0.7F);
			serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 24, 0.3, 0.4, 0.3, 0.15);
		}
		return InteractionResult.SUCCESS;
	}
}
