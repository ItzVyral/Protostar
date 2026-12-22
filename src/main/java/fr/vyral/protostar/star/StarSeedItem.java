package fr.vyral.protostar.star;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public final class StarSeedItem extends Item {
	private final StarSeed seed;

	public StarSeedItem(StarSeed seed, Properties properties) {
		super(properties);
		this.seed = seed;
	}

	public StarSeed seed() {
		return seed;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip.wants").withStyle(ChatFormatting.GOLD));
	}
}
