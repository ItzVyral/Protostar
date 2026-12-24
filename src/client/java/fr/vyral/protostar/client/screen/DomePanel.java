package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.dome.DomeCoreBlockEntity;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The console of the dome: the dome seen from above, what it still needs, and its shutters. */
final class DomePanel {
	private static final int WINDOW_X = 30;
	private static final int WINDOW_Y = 18;
	private static final int WINDOW = 56;
	private static final int LINES_X = 92;
	private static final int BUTTON_Y = 59;
	private static final int BUTTON_WIDTH = 76;
	private static final int BUTTON_HEIGHT = 14;
	private static final int HALF = 37;
	private static final int ARM_X = LINES_X + BUTTON_WIDTH - HALF;
	private static final int REACH = 23;
	private static final int BRASS = 0xFFD8A24A;
	private static final int CLOSED = 0xFF5B6E92;

	private final IntConsumer press;

	DomePanel(IntConsumer press) {
		this.press = press;
	}

	private static boolean over(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	void draw(GuiGraphicsExtractor graphics, MachineMenu menu, Font font, double mouseX, double mouseY) {
		MachineView view = menu.view();
		Theme.draw(graphics, Theme.WELL, WINDOW_X, WINDOW_Y, WINDOW, WINDOW);
		int middleX = WINDOW_X + WINDOW / 2;
		int middleY = WINDOW_Y + WINDOW / 2;
		ClientStar star = ClientStars.at(new BlockPos(view.dial(DomeCoreBlockEntity.DIAL_PLACE), view.dial(DomeCoreBlockEntity.DIAL_PLACE + 1), view.dial(DomeCoreBlockEntity.DIAL_PLACE + 2)));
		if (star != null && star.view().phase().alight()) {
			int size = Math.clamp(Math.round(star.view().radius() * REACH / 56 * 1.3F), 4, 16);
			StarPicture.draw(graphics, StarPicture.look(star.view()), size, 0.7F, Math.round(graphics.pose().m20()) + WINDOW_X + 2, Math.round(graphics.pose().m21()) + WINDOW_Y + 2, WINDOW - 4, WINDOW - 4);
		}
		int ribs = view.dial(DomeCoreBlockEntity.DIAL_RIBS);
		int cannons = view.dial(DomeCoreBlockEntity.DIAL_CANNONS);
		boolean lit = view.status() != MachineStatus.DOME_DARK;
		float shut = view.dial(DomeCoreBlockEntity.DIAL_SHUT) / 1_000F;
		for (int dot = 0; dot < 64; dot++) {
			double angle = Mth.TWO_PI * dot / 64;
			// Between two ribs, a shutter closes from both ends.
			double inside = Math.abs((angle / (Math.PI / 4)) % 1 - 0.5) * 2;
			int x = middleX + (int) Math.round(Math.sin(angle) * REACH);
			int y = middleY - (int) Math.round(Math.cos(angle) * REACH);
			boolean closed = inside >= 1 - shut * 1.01;
			graphics.fill(x, y, x + (closed ? 2 : 1), y + (closed ? 2 : 1), closed ? CLOSED : 0xFF2A3552);
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			double angle = DomeShape.angle(side);
			int x = middleX + (int) Math.round(Math.sin(angle) * REACH);
			int y = middleY - (int) Math.round(Math.cos(angle) * REACH);
			boolean rib = (ribs >> side & 1) != 0;
			boolean cannon = (cannons >> side & 1) != 0;
			if (cannon) {
				for (int step = 3; step < 8; step++) {
					int px = middleX + (int) Math.round(Math.sin(angle) * (REACH - step));
					int py = middleY - (int) Math.round(Math.cos(angle) * (REACH - step));
					graphics.fill(px, py, px + 1, py + 1, lit ? Theme.ENERGY : Theme.DIM);
				}
			}
			graphics.fill(x - 2, y - 2, x + 3, y + 3, rib ? BRASS : Theme.LINE);
			graphics.fill(x - 1, y - 1, x + 2, y + 2, rib ? lit ? 0xFFDDF3FF : 0xFF3B4A66 : 0xFF12182B);
		}
		if (dares(view)) {
			graphics.text(font, Component.translatable("gui.protostar.dome.chance", view.dial(DomeCoreBlockEntity.DIAL_CHANCE) / 10), LINES_X, WINDOW_Y + 1, Theme.TITLE, false);
			graphics.text(font, Component.translatable("gui.protostar.dome.zone", view.dial(DomeCoreBlockEntity.DIAL_ZONE)), LINES_X, WINDOW_Y + 13, 0xFFFFA04A, false);
		} else if (holdsHole(view)) {
			int appetite = view.dial(DomeCoreBlockEntity.DIAL_APPETITE) - 1;
			graphics.text(font, Component.translatable("gui.protostar.dome.appetite", appetite), LINES_X, WINDOW_Y + 1, appetite >= 100 ? 0xFFFFA04A : Theme.TITLE, false);
			graphics.text(font, Component.translatable("gui.protostar.dome.zone", view.dial(DomeCoreBlockEntity.DIAL_ZONE)), LINES_X, WINDOW_Y + 13, 0xFFFFA04A, false);
		} else {
			line(graphics, font, 0, "ribs", Integer.bitCount(ribs));
			line(graphics, font, 1, "cannons", Integer.bitCount(cannons));
		}
		int reserve = view.capacity() == 0 ? 0 : (int) (view.energy() * 100 / view.capacity());
		graphics.text(font, Component.translatable("gui.protostar.dome.reserve", reserve), LINES_X, WINDOW_Y + 25, reserve >= 50 ? Theme.TEXT : 0xFFFFA04A, false);
		int width = dares(view) ? HALF : BUTTON_WIDTH;
		drawButton(graphics, view, font, width, over(mouseX, mouseY, LINES_X, BUTTON_Y, width, BUTTON_HEIGHT));
		if (dares(view)) {
			drawArm(graphics, view, font, over(mouseX, mouseY, ARM_X, BUTTON_Y, HALF, BUTTON_HEIGHT));
		}
	}

	/** Whether a giant hangs there, and the whole dome around it. */
	private static boolean dares(MachineView view) {
		return view.dial(DomeCoreBlockEntity.DIAL_CHANCE) > 0 && Integer.bitCount(view.dial(DomeCoreBlockEntity.DIAL_CANNONS)) == DomeShape.SIDES;
	}

	/** Whether the whole dome holds a hole: how much it eats matters more than what everybody can count. */
	private static boolean holdsHole(MachineView view) {
		return view.dial(DomeCoreBlockEntity.DIAL_APPETITE) > 0;
	}

	private static void drawArm(GuiGraphicsExtractor graphics, MachineView view, Font font, boolean hovered) {
		int left = view.dial(DomeCoreBlockEntity.DIAL_ARMED);
		boolean bright = left > 0 && Util.getMillis() / 350 % 2 == 0;
		int edge = hovered ? 0xFFFFF7DC : 0xFFFF6A3D;
		graphics.fill(ARM_X, BUTTON_Y, ARM_X + HALF, BUTTON_Y + BUTTON_HEIGHT, edge);
		graphics.fill(ARM_X + 1, BUTTON_Y + 1, ARM_X + HALF - 1, BUTTON_Y + BUTTON_HEIGHT - 1, bright ? 0xFF8E2A2E : 0xFF3A1620);
		Component text = left > 0 ? Component.translatable("gui.protostar.dome.armed", (left + 19) / 20) : Component.translatable("gui.protostar.dome.arm");
		graphics.text(font, text, ARM_X + (HALF - font.width(text)) / 2, BUTTON_Y + 3, 0xFFFFDB7D, false);
	}

	private static void line(GuiGraphicsExtractor graphics, Font font, int row, String what, int count) {
		graphics.text(font, Component.translatable("gui.protostar.dome." + what, count, DomeShape.SIDES), LINES_X, WINDOW_Y + 1 + row * 12, count == DomeShape.SIDES ? Theme.TEXT : Theme.DIM, false);
	}

	private static boolean canMove(MachineView view) {
		return view.dial(DomeCoreBlockEntity.DIAL_CLOSING) != 0 || switch (view.status()) {
			case DOME_CANNONS, DOME_READY, DOME_HOLDS -> true;
			case DOME_ARMED, HOLE_SQUEEZED, HOLE_FIGHTS -> false;
			default -> false;
		};
	}

	private static void drawButton(GuiGraphicsExtractor graphics, MachineView view, Font font, int width, boolean hovered) {
		boolean useful = canMove(view);
		int edge = hovered && useful ? 0xFFFFF7DC : useful ? BRASS : Theme.LINE;
		graphics.fill(LINES_X, BUTTON_Y, LINES_X + width, BUTTON_Y + BUTTON_HEIGHT, edge);
		graphics.fill(LINES_X + 1, BUTTON_Y + 1, LINES_X + width - 1, BUTTON_Y + BUTTON_HEIGHT - 1, 0xFF1D2540);
		Component text = Component.translatable(view.dial(DomeCoreBlockEntity.DIAL_CLOSING) != 0 ? "gui.protostar.dome.open" : "gui.protostar.dome.close");
		graphics.text(font, text, LINES_X + (width - font.width(text)) / 2, BUTTON_Y + 3, useful ? Theme.TITLE : Theme.DIM, false);
	}

	private static void hint(List<Component> lines, Component text) {
		for (String line : Theme.wrap(Minecraft.getInstance().font, text.getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}

	void explain(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (dares(view) && over(mouseX, mouseY, ARM_X, BUTTON_Y, HALF, BUTTON_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.dome.arm.title").withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable("gui.protostar.dome.arm.hint"));
		} else if (dares(view) && over(mouseX, mouseY, LINES_X, WINDOW_Y, BUTTON_WIDTH, 11)) {
			hint(lines, Component.translatable("gui.protostar.dome.chance.hint"));
		} else if (holdsHole(view) && over(mouseX, mouseY, LINES_X, WINDOW_Y, BUTTON_WIDTH, 11)) {
			hint(lines, Component.translatable("gui.protostar.dome.appetite.hint"));
		} else if ((dares(view) || holdsHole(view)) && over(mouseX, mouseY, LINES_X, WINDOW_Y + 12, BUTTON_WIDTH, 11)) {
			hint(lines, Component.translatable("gui.protostar.dome.zone.hint"));
		} else if (over(mouseX, mouseY, LINES_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.dome.shutters").withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable(canMove(view) ? "gui.protostar.dome.shutters.hint" : "gui.protostar.dome.shutters.not_yet"));
		} else if (over(mouseX, mouseY, WINDOW_X, WINDOW_Y, WINDOW, WINDOW)) {
			lines.add(Component.translatable("gui.protostar.dome.plan").withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable("gui.protostar.dome.plan.hint"));
		} else if (over(mouseX, mouseY, LINES_X, WINDOW_Y + 24, BUTTON_WIDTH, 10)) {
			lines.add(Component.translatable("gui.protostar.dome.used", view.dial(DomeCoreBlockEntity.DIAL_USED)).withStyle(ChatFormatting.AQUA));
			hint(lines, Component.translatable("gui.protostar.dome.reserve.hint"));
		}
	}

	boolean click(MachineView view, double mouseX, double mouseY) {
		if (dares(view) && over(mouseX, mouseY, ARM_X, BUTTON_Y, HALF, BUTTON_HEIGHT)) {
			press.accept(MachineMenu.OWN_BUTTONS + DomeCoreBlockEntity.ARM_BUTTON);
			return true;
		}
		if (over(mouseX, mouseY, LINES_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)) {
			press.accept(MachineMenu.OWN_BUTTONS + DomeCoreBlockEntity.SHUTTERS_BUTTON);
			return true;
		}
		return false;
	}
}
