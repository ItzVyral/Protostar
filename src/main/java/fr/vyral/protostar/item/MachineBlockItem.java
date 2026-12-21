package fr.vyral.protostar.item;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import team.reborn.energy.api.EnergyStorage;

/** Says in one line what the machine is for, and what it kept when it was broken. */
public final class MachineBlockItem extends BlockItem {
	public MachineBlockItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		long energy = stack.getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L);
		if (energy > 0) {
			lines.accept(Component.translatable("tooltip.protostar.energy", String.format(Locale.ROOT, "%,d", energy).replace(',', ' ')).withStyle(ChatFormatting.AQUA));
		}
	}
}
