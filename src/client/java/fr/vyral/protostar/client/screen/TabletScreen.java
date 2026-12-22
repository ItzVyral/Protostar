package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.remote.RemoteAccess;
import fr.vyral.protostar.remote.TabletMenu;
import fr.vyral.protostar.remote.TabletView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The whole factory at a glance: the machines in trouble come first, each with the reason of its stop. */
public final class TabletScreen extends AbstractContainerScreen<TabletMenu> {
	private static final int WIDTH = 236;
	private static final int HEIGHT = 176;
	private static final int LIST_X = 8;
	private static final int LIST_Y = 20;
	private static final int LIST_WIDTH = WIDTH - 16;
	private static final int ROW = 21;
	private static final int VISIBLE = 7;

	private int scroll;

	public TabletScreen(TabletMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	private List<TabletView.Row> rows() {
		return menu.view().rows();
	}

	/** The numbers of the lines, trouble first. The server only knows the number, so it must stay with its line. */
	private List<Integer> order() {
		return IntStream.range(0, rows().size()).boxed().sorted(Comparator.comparingInt(index -> urgency(rows().get(index)))).toList();
	}

	private static int urgency(TabletView.Row row) {
		if (row.answer() != RemoteAccess.Answer.OK) {
			return row.answer() == RemoteAccess.Answer.GONE ? 1 : 4;
		}
		return switch (row.status().signal()) {
			case BLOCKED -> 0;
			case ON -> 2;
			case OFF -> 3;
		};
	}

	private int lastScroll() {
		return Math.max(0, rows().size() - VISIBLE);
	}

	/** The place in the list under the mouse, or -1. */
	private int placeAt(double mouseX, double mouseY) {
		for (int place = 0; place < Math.min(VISIBLE, rows().size() - scroll); place++) {
			if (isHovering(LIST_X, LIST_Y + place * ROW, LIST_WIDTH - 6, ROW - 1, mouseX, mouseY)) {
				return place;
			}
		}
		return -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		scroll = Math.clamp(scroll, 0, lastScroll());
		graphics.pose().pushMatrix();
		graphics.pose().translate(leftPos, topPos);
		Theme.draw(graphics, Theme.PANEL, 0, 0, WIDTH, HEIGHT);
		Theme.draw(graphics, Theme.WELL, LIST_X - 2, LIST_Y - 2, LIST_WIDTH + 4, VISIBLE * ROW + 3);
		List<Integer> order = order();
		int hovered = placeAt(graphics.mouseX(), graphics.mouseY());
		for (int place = 0; place < Math.min(VISIBLE, order.size() - scroll); place++) {
			drawRow(graphics, rows().get(order.get(scroll + place)), LIST_Y + place * ROW, place == hovered);
		}
		if (order.isEmpty()) {
			drawHelp(graphics);
		} else if (order.size() < VISIBLE) {
			// In the place of the last line, as long as it is free.
			Component controls = Component.translatable("gui.protostar.tablet.controls");
			graphics.text(font, controls, WIDTH / 2 - font.width(controls) / 2, LIST_Y + (VISIBLE - 1) * ROW + 9, Theme.DIM, false);
		}
		if (lastScroll() > 0) {
			int track = VISIBLE * ROW - 1;
			int size = Math.max(12, track * VISIBLE / order.size());
			int y = LIST_Y + (track - size) * scroll / lastScroll();
			graphics.fill(LIST_X + LIST_WIDTH - 4, LIST_Y, LIST_X + LIST_WIDTH - 1, LIST_Y + track, 0xFF1D2540);
			graphics.fill(LIST_X + LIST_WIDTH - 4, y, LIST_X + LIST_WIDTH - 1, y + size, 0xFF5B7090);
		}
		graphics.pose().popMatrix();
	}

	private void drawHelp(GuiGraphicsExtractor graphics) {
		int y = LIST_Y + 40;
		for (String key : new String[] {"gui.protostar.tablet.empty", "gui.protostar.tablet.empty.machine", "gui.protostar.tablet.empty.network"}) {
			for (String line : Theme.wrap(font, Component.translatable(key).getString(), LIST_WIDTH - 24)) {
				graphics.text(font, line, WIDTH / 2 - font.width(line) / 2, y, key.endsWith("empty") ? Theme.TITLE : Theme.DIM, false);
				y += 11;
			}
			y += 4;
		}
	}

	private void drawRow(GuiGraphicsExtractor graphics, TabletView.Row row, int y, boolean hovered) {
		boolean reachable = row.answer() == RemoteAccess.Answer.OK;
		Signal signal = row.status().signal();
		int right = LIST_X + LIST_WIDTH - 6;
		graphics.fill(LIST_X, y, right, y + ROW - 1, hovered ? 0xFF2A3553 : 0xFF141A2E);
		boolean alarm = reachable && signal == Signal.BLOCKED;
		boolean lit = !alarm || Util.getMillis() / 400 % 2 == 0;
		graphics.fill(LIST_X, y, LIST_X + 2, y + ROW - 1, !reachable ? 0xFF2A3553 : lit ? signal.color() : 0xFF6E1F2E);
		graphics.item(new ItemStack(row.block()), LIST_X + 5, y + 2);
		graphics.text(font, row.block().getName(), LIST_X + 26, y + 2, reachable ? Theme.TEXT : Theme.DIM, false);
		Component state = reachable ? row.status().text(row.statusValue()) : row.answer().text();
		graphics.text(font, state, LIST_X + 26, y + 11, !reachable ? 0xFF5B7090 : alarm ? 0xFFFFA04A : signal == Signal.ON ? Theme.ENERGY : Theme.DIM, false);
		if (row.answer() != RemoteAccess.Answer.OTHER_DIMENSION) {
			Component distance = Component.translatable("gui.protostar.tablet.distance", row.distance());
			graphics.text(font, distance, right - 14 - font.width(distance), y + 2, Theme.DIM, false);
		}
		if (row.energy() >= 0) {
			graphics.fill(right - 9, y + 2, right - 3, y + ROW - 3, 0xFF090C18);
			int height = Math.round((ROW - 7) * row.energy());
			graphics.fill(right - 8, y + ROW - 4 - height, right - 4, y + ROW - 4, Theme.ENERGY);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.text(font, title, 8, 7, Theme.TITLE, false);
		long blocked = rows().stream().filter(row -> urgency(row) == 0).count();
		long running = rows().stream().filter(row -> urgency(row) == 2).count();
		Component summary = Component.translatable(blocked == 0 ? "gui.protostar.tablet.summary" : "gui.protostar.tablet.summary_blocked", running, blocked);
		if (!rows().isEmpty()) {
			graphics.text(font, summary, WIDTH - 9 - font.width(summary), 7, blocked == 0 ? Theme.ENERGY : 0xFFFFA04A, false);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int place = placeAt(graphics.mouseX(), graphics.mouseY());
		if (place < 0) {
			return;
		}
		TabletView.Row row = rows().get(order().get(scroll + place));
		List<Component> lines = new ArrayList<>();
		lines.add(row.block().getName());
		boolean reachable = row.answer() == RemoteAccess.Answer.OK;
		Component hint = reachable ? row.status().hint(row.statusValue()) : Component.translatable("remote.protostar." + row.answer().name().toLowerCase(java.util.Locale.ROOT) + ".hint", RemoteAccess.RANGE);
		for (String line : Theme.wrap(font, hint.getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
		lines.add(Component.literal(row.pos().getX() + " " + row.pos().getY() + " " + row.pos().getZ()).withStyle(ChatFormatting.DARK_GRAY));
		lines.add(Component.translatable(reachable ? "gui.protostar.tablet.controls" : "gui.protostar.tablet.controls_forget").withStyle(ChatFormatting.DARK_GRAY));
		graphics.setTooltipForNextFrame(font, lines, Optional.empty(), graphics.mouseX(), graphics.mouseY());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int place = placeAt(event.x(), event.y());
		if (place >= 0 && (event.isLeftMouse() || event.isRightMouse())) {
			int number = order().get(scroll + place);
			if (event.isRightMouse() || rows().get(number).answer() == RemoteAccess.Answer.OK) {
				minecraft.gameMode.handleInventoryButtonClick(menu.containerId, event.isRightMouse() ? TabletMenu.FORGET + number : number);
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, event.isRightMouse() ? 0.8F : 1.2F, 0.25F));
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		scroll = Math.clamp(scroll - (int) Math.signum(vertical), 0, lastScroll());
		return true;
	}
}
