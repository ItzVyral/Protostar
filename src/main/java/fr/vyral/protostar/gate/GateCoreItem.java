package fr.vyral.protostar.gate;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockItem;
import fr.vyral.protostar.registry.ModComponents;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

public final class GateCoreItem extends MultiblockItem {
	public GateCoreItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public Blueprint plan() {
		return GateBlueprint.PLAN;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, display, lines, flag);
		if (stack.has(ModComponents.GATE)) {
			lines.accept(Component.translatable("tooltip.protostar.gate_remembers").withStyle(ChatFormatting.LIGHT_PURPLE));
		}
	}
}
