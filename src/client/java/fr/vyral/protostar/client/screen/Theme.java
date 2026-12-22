package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.Protostar;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Colours and small drawings shared by the interfaces. */
final class Theme {
	static final int TITLE = 0xFFF6D88A;
	static final int TEXT = 0xFFC9D3E0;
	static final int DIM = 0xFF8FA3BD;
	static final int ENERGY = 0xFF4DE1FF;
	static final int LINE = 0xFF3B4A66;
	/** Everything magnetic. */
	static final int MAGNETISM = 0xFF9D86FF;

	static final Identifier PANEL = sprite("panel");
	static final Identifier WELL = sprite("well");
	static final Identifier SLOT = sprite("slot");
	static final Identifier SLOT_OUTPUT = sprite("slot_output");
	static final Identifier SLOT_MODULE = sprite("slot_module");
	static final Identifier SLOT_SAMPLE = sprite("slot_sample");
	static final Identifier CRYSTAL = sprite("crystal");
	static final Identifier ENERGY_LIGHT = sprite("energy");
	/** Light swirls, tinted with the colour of what a tank holds. */
	static final Identifier FLUID = sprite("fluid");
	static final Identifier FLAME_ON = sprite("flame_on");
	static final Identifier FLAME_OFF = sprite("flame_off");
	static final Identifier GEAR = sprite("gear");
	static final Identifier RESET = sprite("reset");
	/** The same small marks wherever a star is described. */
	static final Identifier MASS_ICON = sprite("icon_mass");
	static final Identifier HEAT_ICON = sprite("icon_heat");
	static final Identifier STABILITY_ICON = sprite("icon_stability");
	static final int ICON = 7;

	private Theme() {
	}

	static Identifier sprite(String name) {
		return Protostar.id(name);
	}

	static void draw(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
		graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height);
	}

	/** Fills a rectangle from the bottom with moving light. */
	static void energyColumn(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float ratio) {
		int filled = ratio <= 0 ? 0 : Math.max(1, Math.round(height * Math.min(1, ratio)));
		if (filled == 0) {
			return;
		}
		int top = y + height - filled;
		graphics.enableScissor(x, top, x + width, y + height);
		for (int tileY = y + height - 16; tileY > top - 16; tileY -= 16) {
			for (int tileX = x; tileX < x + width; tileX += 16) {
				draw(graphics, ENERGY_LIGHT, tileX, tileY, 16, 16);
			}
		}
		graphics.disableScissor();
		graphics.fill(x, top, x + width, top + 1, 0xFFC4F7FF);
	}

	/** Cuts a long text at the spaces, since tooltips do not wrap. */
	static List<String> wrap(Font font, String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!line.isEmpty() && font.width(line + " " + word) > width) {
				lines.add(line.toString());
				line.setLength(0);
			}
			line.append(line.isEmpty() ? "" : " ").append(word);
		}
		lines.add(line.toString());
		return lines;
	}

	static String number(long value) {
		return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
	}

	static String percent(float ratio) {
		return Integer.toString(Math.round(Math.clamp(ratio, 0F, 1F) * 100));
	}
}
