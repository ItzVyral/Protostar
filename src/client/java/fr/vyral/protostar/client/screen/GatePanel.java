package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.lens.ClientGates;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.menu.MachineMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The inside of a gate: what leaves on the left, what has come on the right, and the other side between them. */
final class GatePanel {
	private static final int WINDOW_X = 62;
	private static final int WINDOW_Y = 22;
	private static final int WINDOW_WIDTH = 84;
	private static final int WINDOW_HEIGHT = 46;

	private GatePanel() {
	}

	private static ClientGates.@Nullable Window window(MachineMenu menu) {
		return ClientGates.of(new BlockPos(menu.view().dial(GateCoreBlockEntity.DIAL_PLACE), menu.view().dial(GateCoreBlockEntity.DIAL_PLACE + 1), menu.view().dial(GateCoreBlockEntity.DIAL_PLACE + 2)));
	}

	static void draw(GuiGraphicsExtractor graphics, MachineMenu menu, Font font) {
		Theme.draw(graphics, Theme.WELL, WINDOW_X, WINDOW_Y, WINDOW_WIDTH, WINDOW_HEIGHT);
		ClientGates.Window window = window(menu);
		int x = WINDOW_X + 2;
		int y = WINDOW_Y + 2;
		int width = WINDOW_WIDTH - 4;
		int height = WINDOW_HEIGHT - 4;
		boolean open = menu.view().status() == MachineStatus.GATE_OPEN;
		if (window == null) {
			graphics.centeredText(font, "?", WINDOW_X + WINDOW_WIDTH / 2, WINDOW_Y + WINDOW_HEIGHT / 2 - 4, Theme.DIM);
		} else {
			graphics.fillGradient(x, y, x + width, y + height, window.sky() | 0xFF000000, window.fog() | 0xFF000000);
			// It turns slowly, as if one looked around.
			float turned = Util.getMillis() / 60_000F % 1 * 128;
			graphics.enableScissor(x, y, x + width, y + height);
			for (int copy = 0; copy < 2; copy++) {
				graphics.blit(GuiPipeline.TEXTURED, window.name(), x - Mth.floor(turned) + copy * 128, y, 0, 11, 128, height, 128, 64);
			}
			graphics.disableScissor();
			if (!open) {
				graphics.fill(x, y, x + width, y + height, 0xA0090C18);
			}
		}
		// Two arrows that breathe while something may leave.
		int color = open ? Theme.ENERGY : Theme.DIM;
		graphics.text(font, "›", WINDOW_X - 6, WINDOW_Y + WINDOW_HEIGHT / 2 - 4, color, false);
		graphics.text(font, "›", WINDOW_X + WINDOW_WIDTH, WINDOW_Y + WINDOW_HEIGHT / 2 - 4, color, false);
	}

	static void explain(List<Component> lines, MachineMenu menu, double mouseX, double mouseY) {
		if (mouseX < WINDOW_X || mouseX >= WINDOW_X + WINDOW_WIDTH || mouseY < WINDOW_Y || mouseY >= WINDOW_Y + WINDOW_HEIGHT) {
			return;
		}
		lines.add(Component.translatable("gui.protostar.gate_window").withStyle(ChatFormatting.GOLD));
		for (String line : Theme.wrap(Minecraft.getInstance().font, Component.translatable(window(menu) == null ? "gui.protostar.gate_window.unknown" : "gui.protostar.gate_window.hint").getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}
}
