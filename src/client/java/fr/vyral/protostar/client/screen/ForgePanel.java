package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.recipe.ForgingRecipe;
import java.util.ArrayList;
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
import net.minecraft.world.item.ItemStack;

/** The forge seen from above: the star in the middle, and the pieces that turn around it. One lamp for each lap. */
final class ForgePanel {
	private static final int WINDOW_X = 52;
	private static final int WINDOW_Y = 18;
	private static final int WINDOW = 54;
	private static final int BUTTON_X = 111;
	private static final int BUTTON_Y = 59;
	private static final int BUTTON_WIDTH = 57;
	private static final int BUTTON_HEIGHT = 13;
	private static final int LAMPS_Y = 46;
	private static final int GOLD = 0xFFFFC65A;

	private final IntConsumer press;

	ForgePanel(IntConsumer press) {
		this.press = press;
	}

	private static int phase(MachineView view) {
		return view.dial(StarForgeBlockEntity.DIAL_PHASE);
	}

	private static boolean over(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	void draw(GuiGraphicsExtractor graphics, MachineMenu menu, Font font, double mouseX, double mouseY) {
		MachineView view = menu.view();
		Theme.draw(graphics, Theme.WELL, WINDOW_X, WINDOW_Y, WINDOW, WINDOW);
		drawSky(graphics, menu, view);
		drawLamps(graphics, view);
		drawButton(graphics, view, font, over(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT));
	}

	private static void drawSky(GuiGraphicsExtractor graphics, MachineMenu menu, MachineView view) {
		int middleX = WINDOW_X + WINDOW / 2;
		int middleY = WINDOW_Y + WINDOW / 2;
		for (int dot = 0; dot < 40; dot++) {
			double angle = Mth.TWO_PI * dot / 40;
			int x = middleX + (int) Math.round(Math.cos(angle) * 20);
			int y = middleY + (int) Math.round(Math.sin(angle) * 20);
			graphics.fill(x, y, x + 1, y + 1, 0xFF3B4A66);
		}
		var player = Minecraft.getInstance().player;
		ClientStar star = player == null || view.dial(StarForgeBlockEntity.DIAL_DISTANCE) == 0 ? null : ClientStars.nearest(player.position());
		if (star != null && star.view().phase().alight()) {
			StarPicture.draw(graphics, StarPicture.look(star.view()), 8, 0.7F, Math.round(graphics.pose().m20()) + WINDOW_X + 2, Math.round(graphics.pose().m21()) + WINDOW_Y + 2, WINDOW - 4, WINDOW - 4);
		} else {
			graphics.outline(middleX - 4, middleY - 4, 9, 9, 0xFF3B4A66);
		}
		List<ItemStack> pieces = new ArrayList<>();
		for (int slot = 0; slot < ForgingRecipe.SLOTS; slot++) {
			ItemStack stack = menu.getSlot(slot).getItem();
			if (!stack.isEmpty()) {
				pieces.add(stack);
			}
		}
		if (phase(view) == StarForgeBlockEntity.IDLE || pieces.isEmpty()) {
			return;
		}
		float part = phase(view) == StarForgeBlockEntity.CIRCLING ? view.progress()[0] : 0;
		// The server says where it is a few times per second: the picture goes on by itself in between.
		double angle = -Mth.HALF_PI + Mth.TWO_PI * part;
		int trail = heat(view);
		for (int step = 0; step < 14; step++) {
			double past = angle - step * 0.09;
			int x = middleX + (int) Math.round(Math.cos(past) * 20);
			int y = middleY + (int) Math.round(Math.sin(past) * 20);
			graphics.fill(x - 1, y - 1, x + 2, y + 2, ARGB.color(0.5F * (1 - step / 14F), trail));
		}
		int index = (int) (Util.getMillis() / 700 % pieces.size());
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) (middleX + Math.cos(angle) * 20), (float) (middleY + Math.sin(angle) * 20));
		graphics.pose().scale(0.75F, 0.75F);
		graphics.item(pieces.get(index), -8, -8);
		graphics.pose().popMatrix();
	}

	private static int heat(MachineView view) {
		int laps = view.dial(StarForgeBlockEntity.DIAL_LAPS);
		int needed = Math.max(1, view.dial(StarForgeBlockEntity.DIAL_NEEDED));
		return laps >= needed ? GOLD : HeatColor.of(0.3F + 0.55F * laps / needed);
	}

	/** One for each lap it needs, then two smaller ones for those who dare. */
	private static void drawLamps(GuiGraphicsExtractor graphics, MachineView view) {
		int needed = view.dial(StarForgeBlockEntity.DIAL_NEEDED);
		if (needed == 0) {
			return;
		}
		int laps = view.dial(StarForgeBlockEntity.DIAL_LAPS);
		int x = BUTTON_X + 1;
		int size = needed > 5 ? 4 : 6;
		for (int lap = 0; lap < needed + StarForgeBlockEntity.BONUS_LAPS; lap++) {
			boolean bonus = lap >= needed;
			int top = LAMPS_Y + (bonus ? 1 : 0);
			int side = bonus ? size - 2 : size;
			boolean lit = lap < laps;
			boolean current = lap == laps && phase(view) == StarForgeBlockEntity.CIRCLING && Util.getMillis() / 250 % 2 == 0;
			int color = bonus ? 0xFFFF6A3D : GOLD;
			graphics.fill(x, top, x + side + 1, top + side + 1, 0xFF090C18);
			graphics.fill(x + 1, top + 1, x + side, top + side, lit ? color : current ? ARGB.linearLerp(0.5F, 0xFF1D2540, color) : 0xFF2A3552);
			x += side + 2 + (lap == needed - 1 ? 2 : 0);
		}
	}

	private static String button(MachineView view) {
		int laps = view.dial(StarForgeBlockEntity.DIAL_LAPS);
		return switch (phase(view)) {
			case StarForgeBlockEntity.IDLE -> "launch";
			case StarForgeBlockEntity.FALLING -> "back";
			default -> laps >= view.dial(StarForgeBlockEntity.DIAL_NEEDED) && laps > 0 ? "call" : "cancel";
		};
	}

	private static void drawButton(GuiGraphicsExtractor graphics, MachineView view, Font font, boolean hovered) {
		String what = button(view);
		boolean useful = what.equals("launch") ? view.status() == MachineStatus.FORGE_READY : !what.equals("back");
		boolean bright = useful && !what.equals("cancel") && Util.getMillis() / 350 % 2 == 0;
		int edge = hovered && useful ? 0xFFFFF7DC : useful ? 0xFFD8A24A : Theme.LINE;
		graphics.fill(BUTTON_X, BUTTON_Y, BUTTON_X + BUTTON_WIDTH, BUTTON_Y + BUTTON_HEIGHT, edge);
		graphics.fill(BUTTON_X + 1, BUTTON_Y + 1, BUTTON_X + BUTTON_WIDTH - 1, BUTTON_Y + BUTTON_HEIGHT - 1, bright ? 0xFF6B4A1E : 0xFF1D2540);
		Component text = Component.translatable("gui.protostar.forge." + what);
		graphics.text(font, text, BUTTON_X + (BUTTON_WIDTH - font.width(text)) / 2 + 1, BUTTON_Y + 3, useful ? bright ? 0xFFFFF7DC : Theme.TITLE : Theme.DIM, false);
	}

	private static void hint(List<Component> lines, Component text) {
		for (String line : Theme.wrap(Minecraft.getInstance().font, text.getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}

	void explain(List<Component> lines, MachineMenu menu, double mouseX, double mouseY) {
		MachineView view = menu.view();
		if (over(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)) {
			String what = button(view);
			lines.add(Component.translatable("gui.protostar.forge." + what).withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable("gui.protostar.forge." + what + ".hint"));
		} else if (over(mouseX, mouseY, WINDOW_X, WINDOW_Y, WINDOW, WINDOW)) {
			int distance = view.dial(StarForgeBlockEntity.DIAL_DISTANCE);
			lines.add(distance == 0 ? Component.translatable("gui.protostar.lens.blind") : Component.translatable("gui.protostar.lens.star", distance));
			hint(lines, Component.translatable("gui.protostar.forge.hint"));
		} else if (view.dial(StarForgeBlockEntity.DIAL_NEEDED) > 0 && over(mouseX, mouseY, BUTTON_X, LAMPS_Y, BUTTON_WIDTH, 8)) {
			lines.add(Component.translatable("gui.protostar.forge.laps", view.dial(StarForgeBlockEntity.DIAL_LAPS), view.dial(StarForgeBlockEntity.DIAL_NEEDED)));
			hint(lines, Component.translatable("gui.protostar.forge.laps.hint"));
		} else if (over(mouseX, mouseY, menu.getSlot(StarForgeBlockEntity.FLASKS).x - 1, menu.getSlot(StarForgeBlockEntity.FLASKS).y - 1, 18, 18) && !menu.getSlot(StarForgeBlockEntity.FLASKS).hasItem()) {
			lines.add(Component.translatable("gui.protostar.forge.flasks"));
			hint(lines, Component.translatable("gui.protostar.forge.flasks.hint"));
		}
	}

	boolean click(double mouseX, double mouseY) {
		if (over(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)) {
			press.accept(MachineMenu.OWN_BUTTONS + StarForgeBlockEntity.LAUNCH_BUTTON);
			return true;
		}
		return false;
	}
}
