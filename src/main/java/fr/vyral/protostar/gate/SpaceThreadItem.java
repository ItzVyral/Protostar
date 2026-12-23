package fr.vyral.protostar.gate;

import fr.vyral.protostar.hole.Scars;
import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModSounds;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Ties two gates together: one click on each, wherever they are. One end stays on the first while the other is carried. */
public final class SpaceThreadItem extends Item {
	public SpaceThreadItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(MachineAccess.at(context.getLevel(), context.getClickedPos()) instanceof GateCoreBlockEntity gate)) {
			return InteractionResult.PASS;
		}
		if (context.getPlayer() instanceof ServerPlayer player) {
			player.sendOverlayMessage(tie(player, context.getItemInHand(), gate));
		}
		return InteractionResult.SUCCESS;
	}

	/** On nothing: it may be a scar, which is only light. */
	@Override
	public InteractionResult use(Level level, Player user, InteractionHand hand) {
		if (!(user instanceof ServerPlayer player)) {
			return InteractionResult.PASS;
		}
		Component told = Scars.sew(player);
		if (told == null) {
			return InteractionResult.PASS;
		}
		player.sendOverlayMessage(told);
		return InteractionResult.SUCCESS_SERVER;
	}

	private static Component tie(ServerPlayer player, ItemStack thread, GateCoreBlockEntity gate) {
		// Asked at each end: the wall may stand outside of a protected place, and its core inside.
		if (!player.mayBuild() || !player.level().mayInteract(player, gate.getBlockPos())) {
			return Component.translatable("message.protostar.glove_protected");
		}
		GateIndex index = GateIndex.of(player.level().getServer());
		UUID here = gate.id();
		UUID held = thread.get(ModComponents.GATE);
		if (here == null) {
			return Component.translatable("message.protostar.gate_wait");
		}
		if (index.partner(here) != null) {
			return Component.translatable("message.protostar.gate_tied");
		}
		if (held == null || index.get(held) == null) {
			ItemStack started = thread.split(1);
			started.set(ModComponents.GATE, here);
			if (thread.isEmpty()) {
				player.setItemInHand(player.getUsedItemHand(), started);
			} else {
				player.getInventory().placeItemBackInInventory(started, Prediction.SERVER_ONLY);
			}
			ring(player, gate, 0.8F);
			return Component.translatable("message.protostar.gate_first");
		}
		if (held.equals(here)) {
			thread.remove(ModComponents.GATE);
			return Component.translatable("message.protostar.gate_untied");
		}
		if (!index.tie(held, here)) {
			thread.remove(ModComponents.GATE);
			return Component.translatable("message.protostar.gate_tied");
		}
		thread.consume(1, player);
		ring(player, gate, 1.2F);
		return Component.translatable("message.protostar.gate_linked");
	}

	private static void ring(ServerPlayer player, GateCoreBlockEntity gate, float pitch) {
		player.level().playSound(null, gate.getBlockPos(), ModSounds.GATE_THREAD, SoundSource.BLOCKS, 1, pitch);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(ModComponents.GATE) || super.isFoil(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(stack.has(ModComponents.GATE) ? "item.protostar.space_thread.tooltip.held" : "item.protostar.space_thread.tooltip").withStyle(ChatFormatting.GRAY));
	}
}
