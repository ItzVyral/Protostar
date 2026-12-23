package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.machine.OutfallBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.water.Slicks;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The settings of an outfall: on the left the level of the tanks above which it opens, on the right how its water is. */
final class OutfallPanel {
	private static final int TANK_X = 24;
	private static final int TANK_Y = 18;
	private static final int TANK_WIDTH = 24;
	private static final int TANK_HEIGHT = 54;
	private static final int BUTTON_X = 52;
	private static final int BUTTON_SIZE = 12;
	private static final int MORE_Y = 21;
	private static final int LESS_Y = 57;
	private static final int WATER_X = 78;
	private static final int WATER_Y = 18;
	private static final int WATER_WIDTH = 90;
	private static final int WATER_HEIGHT = 26;

	/** Under two hundredths, there is no room worth speaking of: what is absorbed is filled again at once. */
	private static final int FULL = 20;

	private final IntConsumer press;

	/** @param press sends the number of a button to the server */
	OutfallPanel(IntConsumer press) {
		this.press = press;
	}

	private static boolean over(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	void draw(GuiGraphicsExtractor graphics, MachineView view, Font font, double mouseX, double mouseY) {
		drawLevel(graphics, view, font);
		button(graphics, font, "+", MORE_Y, over(mouseX, mouseY, BUTTON_X, MORE_Y, BUTTON_SIZE, BUTTON_SIZE));
		button(graphics, font, "−", LESS_Y, over(mouseX, mouseY, BUTTON_X, LESS_Y, BUTTON_SIZE, BUTTON_SIZE));
		drawWater(graphics, view, font);
	}

	/** A tank that stands for all of them: what is above the line goes away. */
	private static void drawLevel(GuiGraphicsExtractor graphics, MachineView view, Font font) {
		int level = view.dial(OutfallBlockEntity.DIAL_LEVEL);
		Theme.draw(graphics, Theme.WELL, TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT);
		int inner = TANK_HEIGHT - 4;
		int bottom = TANK_Y + TANK_HEIGHT - 2;
		int line = bottom - Math.round(inner * level / 100F);
		graphics.fill(TANK_X + 2, line, TANK_X + TANK_WIDTH - 2, bottom, ARGB.srgbLerp(0.45F, FluidColors.HYDROGEN, 0xFF1D2540));
		boolean flows = view.dial(OutfallBlockEntity.DIAL_FLOW) > 0;
		// What is above the line leaves: small bubbles say so.
		for (int bubble = 0; flows && bubble < 5; bubble++) {
			int height = Math.max(3, line - TANK_Y - 2);
			int y = line - 1 - Math.floorMod((int) (Util.getMillis() / 60) + bubble * 11, height);
			graphics.fill(TANK_X + 5 + bubble * 3, y, TANK_X + 7 + bubble * 3, y + 2, FluidColors.HYDROGEN);
		}
		graphics.fill(TANK_X, line - 1, TANK_X + TANK_WIDTH, line + 1, 0xFFD8A24A);
		graphics.fill(TANK_X, line - 1, TANK_X + TANK_WIDTH, line, 0xFFF6D88A);
		String text = level + " %";
		graphics.text(font, text, BUTTON_X + BUTTON_SIZE / 2 - font.width(text) / 2 + 1, 41, Theme.TEXT, false);
	}

	private static void button(GuiGraphicsExtractor graphics, Font font, String sign, int y, boolean hovered) {
		graphics.fill(BUTTON_X, y, BUTTON_X + BUTTON_SIZE, y + BUTTON_SIZE, 0xFF090C18);
		graphics.fill(BUTTON_X + 1, y + 1, BUTTON_X + BUTTON_SIZE - 1, y + BUTTON_SIZE - 1, hovered ? 0xFF5B7090 : 0xFF3B4A66);
		graphics.fill(BUTTON_X + 1, y + 1, BUTTON_X + BUTTON_SIZE - 1, y + 2, 0x40FFFFFF);
		graphics.text(font, sign, BUTTON_X + (BUTTON_SIZE - font.width(sign)) / 2 + 1, y + 2, 0xFFFFF7DC, false);
	}

	/** The colour of the lake: from its blue to the pink that the grille gives it. */
	private static void drawWater(GuiGraphicsExtractor graphics, MachineView view, Font font) {
		int room = view.dial(OutfallBlockEntity.DIAL_ROOM);
		int blocks = view.dial(OutfallBlockEntity.DIAL_BLOCKS);
		Theme.draw(graphics, Theme.WELL, WATER_X, WATER_Y, WATER_WIDTH, WATER_HEIGHT);
		if (room >= 0) {
			float dirt = blocks > 0 ? 0.55F + 0.45F * Math.min(1, blocks / (float) Slicks.MOST_BLOCKS) : 0.5F * (1 - room / 1000F);
			double time = Util.getMillis() / 700.0;
			for (int column = 0; column < WATER_WIDTH - 4; column++) {
				int wave = WATER_Y + 7 + (int) Math.round(1.4 * Mth.sin((float) ((column * 0.16 + time) % (Math.PI * 2))));
				int color = ARGB.srgbLerp(Math.clamp(dirt + 0.12F * Mth.sin(column * 0.23F), 0F, 1F), 0xFF4F86F0, FluidColors.CONTAMINATED_WATER);
				graphics.fill(WATER_X + 2 + column, wave, WATER_X + 3 + column, WATER_Y + WATER_HEIGHT - 2, ARGB.srgbLerp(0.25F, color, 0xFF141A2E));
				graphics.fill(WATER_X + 2 + column, wave, WATER_X + 3 + column, wave + 1, blocks > 0 ? FluidColors.HYDROGEN : 0xFF9CC4FF);
			}
		}
		int y = WATER_Y + WATER_HEIGHT + 3;
		for (var line : font.split(words(view), WATER_WIDTH)) {
			if (y < TANK_Y + TANK_HEIGHT) {
				graphics.text(font, line, WATER_X, y, room < 0 ? Theme.DIM : room < FULL ? 0xFFFFA04A : Theme.TEXT, false);
			}
			y += 9;
		}
	}

	private static Component words(MachineView view) {
		int room = view.dial(OutfallBlockEntity.DIAL_ROOM);
		if (room < 0) {
			return Component.translatable("gui.protostar.outfall.dry");
		}
		return room < FULL ? Component.translatable("gui.protostar.outfall.full", view.dial(OutfallBlockEntity.DIAL_BLOCKS)) : Component.translatable("gui.protostar.outfall.room", room / 10);
	}

	void explain(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (over(mouseX, mouseY, TANK_X, TANK_Y, BUTTON_X + BUTTON_SIZE - TANK_X, TANK_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.outfall.level", view.dial(OutfallBlockEntity.DIAL_LEVEL)));
			wrap(lines, "gui.protostar.outfall.level.hint");
		} else if (over(mouseX, mouseY, WATER_X, WATER_Y, WATER_WIDTH, TANK_HEIGHT)) {
			lines.add(words(view));
			int blocks = view.dial(OutfallBlockEntity.DIAL_BLOCKS);
			if (blocks > 0) {
				lines.add(Component.translatable("gui.protostar.outfall.blocks", blocks, Slicks.MOST_BLOCKS).withColor(FluidColors.HYDROGEN & 0xFFFFFF));
			}
			if (view.dial(OutfallBlockEntity.DIAL_FLOW) > 0) {
				lines.add(Component.translatable("gui.protostar.outfall.flow", view.dial(OutfallBlockEntity.DIAL_FLOW)).withStyle(ChatFormatting.GRAY));
			}
			wrap(lines, "gui.protostar.outfall.water.hint");
		}
	}

	private static void wrap(List<Component> lines, String key) {
		for (String line : Theme.wrap(Minecraft.getInstance().font, Component.translatable(key).getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}

	boolean click(double mouseX, double mouseY) {
		if (over(mouseX, mouseY, BUTTON_X, MORE_Y, BUTTON_SIZE, BUTTON_SIZE)) {
			press.accept(MachineMenu.OWN_BUTTONS + OutfallBlockEntity.MORE_BUTTON);
			return true;
		}
		if (over(mouseX, mouseY, BUTTON_X, LESS_Y, BUTTON_SIZE, BUTTON_SIZE)) {
			press.accept(MachineMenu.OWN_BUTTONS + OutfallBlockEntity.LESS_BUTTON);
			return true;
		}
		return false;
	}

	boolean scroll(double mouseX, double mouseY, double vertical) {
		if (vertical == 0 || !over(mouseX, mouseY, TANK_X, TANK_Y, BUTTON_X + BUTTON_SIZE - TANK_X, TANK_HEIGHT)) {
			return false;
		}
		press.accept(MachineMenu.OWN_BUTTONS + (vertical > 0 ? OutfallBlockEntity.MORE_BUTTON : OutfallBlockEntity.LESS_BUTTON));
		return true;
	}
}
