package fr.vyral.protostar.item;

import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModSounds;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Click a side to change it. Sneak and click to copy all the sides of a machine, then to paste them on others. */
public final class TuningWrenchItem extends Item {
	public TuningWrenchItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (!(level.getBlockEntity(context.getClickedPos()) instanceof MachineBlockEntity machine)) {
			return InteractionResult.PASS;
		}
		if (!(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack wrench = context.getItemInHand();
		if (player.isShiftKeyDown()) {
			FaceLayout copied = wrench.get(ModComponents.COPIED_FACES);
			if (copied == null) {
				wrench.set(ModComponents.COPIED_FACES, machine.faces());
				player.sendOverlayMessage(Component.translatable("message.protostar.sides_copied"));
			} else {
				machine.setFaces(copied);
				player.sendOverlayMessage(Component.translatable("message.protostar.sides_pasted"));
				ModCriteria.MACHINE_EVENT.trigger(player, "side_tuned");
			}
		} else {
			RelativeSide side = RelativeSide.of(machine.getBlockState().getValue(MachineBlock.FACING), context.getClickedFace());
			FaceMode next = machine.kind().nextMode(machine.faces().get(side), false);
			machine.setFaces(machine.faces().with(side, next));
			player.sendOverlayMessage(describe(side, next));
			ModCriteria.MACHINE_EVENT.trigger(player, "side_tuned");
		}
		level.playSound(null, context.getClickedPos(), ModSounds.WRENCH, SoundSource.BLOCKS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
		return InteractionResult.SUCCESS;
	}

	public static MutableComponent describe(RelativeSide side, FaceMode mode) {
		return Component.translatable("message.protostar.side", Component.translatable(side.translationKey()),
				Component.translatable(mode.translationKey()).withColor(mode.color() & 0xFFFFFF));
	}

	/** Sneaking and clicking in the air forgets the copied sides. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack wrench = player.getItemInHand(hand);
		if (!player.isShiftKeyDown() || !wrench.has(ModComponents.COPIED_FACES)) {
			return InteractionResult.PASS;
		}
		wrench.remove(ModComponents.COPIED_FACES);
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendOverlayMessage(Component.translatable("message.protostar.sides_forgotten"));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(ModComponents.COPIED_FACES) || super.isFoil(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable(getDescriptionId() + (stack.has(ModComponents.COPIED_FACES) ? ".tooltip.paste" : ".tooltip.copy")).withStyle(ChatFormatting.GRAY));
	}
}
