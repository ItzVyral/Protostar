package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.Signal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;

/** Says why the machine under the crosshair runs or not, without opening it. */
public final class StatusOverlay {
	private static final int MAX_WIDTH = 210;

	private StatusOverlay() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ProtostarConfig.get().statusOverlay() || minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit)
				|| !(minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof MachineBlockEntity machine)) {
			return;
		}
		Font font = minecraft.font;
		Signal signal = machine.visual().status().signal();
		Component text = machine.visual().status().text(machine.visual().statusValue());
		var hint = signal == Signal.BLOCKED ? font.split(machine.visual().status().hint(machine.visual().statusValue()), MAX_WIDTH) : java.util.List.<net.minecraft.util.FormattedCharSequence>of();
		int width = font.width(text) + 10;
		for (var line : hint) {
			width = Math.max(width, font.width(line));
		}
		int x = graphics.guiWidth() / 2 - width / 2;
		int y = graphics.guiHeight() / 2 + 14;
		int height = 11 + hint.size() * 10;
		graphics.fill(x - 5, y - 4, x + width + 5, y + height, 0xC0141A2E);
		graphics.fill(x - 5, y - 4, x + width + 5, y - 3, 0xFF3B4A66);
		int start = graphics.guiWidth() / 2 - (font.width(text) + 10) / 2;
		graphics.fill(start, y + 1, start + 6, y + 7, signal.color());
		graphics.text(font, text, start + 10, y, signal == Signal.BLOCKED ? 0xFFFFA04A : Theme.TEXT, false);
		for (int index = 0; index < hint.size(); index++) {
			graphics.text(font, hint.get(index), graphics.guiWidth() / 2 - font.width(hint.get(index)) / 2, y + 11 + index * 10, Theme.DIM, false);
		}
	}
}
