package fr.vyral.protostar.client.star;

import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarFoods;
import fr.vyral.protostar.star.StarSeedItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Says on each item of the menu what a star would do with it. Only while there is a star in the sky to throw it at. */
public final class StarFoodTooltip {
	private StarFoodTooltip() {
	}

	public static void explain(ItemStack stack, List<Component> lines) {
		var level = Minecraft.getInstance().level;
		if (level == null || ClientStars.all().stream().noneMatch(star -> star.view().phase().alight())) {
			return;
		}
		if (stack.getItem() instanceof StarSeedItem) {
			lines.add(Component.translatable("tooltip.protostar.star_food", Component.translatable("tooltip.protostar.star_food.turns")).withStyle(ChatFormatting.GOLD));
			return;
		}
		StarFood food = StarFoods.listed(level.registryAccess(), stack);
		if (food == null) {
			return;
		}
		List<String> effects = new ArrayList<>();
		if (food.show() == StarFood.Show.NAMING) {
			effects.add("names");
		}
		if (food.mass() > 0) {
			effects.add("mass");
		}
		if (food.kelvin() != 0) {
			effects.add(food.kelvin() > 0 ? "heats" : "cools");
		}
		if (food.stability() != 0) {
			effects.add(food.stability() > 0 ? "calms" : "upsets");
		}
		StringBuilder text = new StringBuilder();
		for (String effect : effects) {
			text.append(text.isEmpty() ? "" : ", ").append(Component.translatable("tooltip.protostar.star_food." + effect).getString());
		}
		if (!text.isEmpty()) {
			lines.add(Component.translatable("tooltip.protostar.star_food", text.toString()).withStyle(ChatFormatting.GOLD));
		}
	}
}
