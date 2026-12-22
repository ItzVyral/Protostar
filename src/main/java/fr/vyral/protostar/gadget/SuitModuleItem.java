package fr.vyral.protostar.gadget;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public final class SuitModuleItem extends Item {
	private final SuitModule module;

	public SuitModuleItem(SuitModule module, Properties properties) {
		super(properties);
		this.module = module;
	}

	public SuitModule module() {
		return module;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		for (String line : module == SuitModule.SAIL ? new String[] {"", ".push", ".fall"} : new String[] {""}) {
			lines.accept(Component.translatable(getDescriptionId() + ".tooltip" + line, Component.keybind("key.protostar.sail"), Component.keybind("key.jump"), Component.keybind("key.sneak")).withStyle(ChatFormatting.GRAY));
		}
		lines.accept(Component.translatable("item.protostar.suit_module.where." + module.slot().getName()).withStyle(ChatFormatting.GOLD));
	}
}
