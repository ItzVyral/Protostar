package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The controls of a star: what is missing before it, then the star itself, its three values, and the hands that hold it. */
final class StarPanel {
	private static final int WINDOW_X = 53;
	private static final int WINDOW_Y = 18;
	private static final int WINDOW = 44;
	private static final int BUTTON_Y = 62;
	private static final int BUTTON_HEIGHT = 11;
	private static final int GAUGE_X = 98;
	private static final int GAUGE_WIDTH = 50;
	private static final int GAUGE_HEIGHT = 9;
	private static final int[] GAUGES_Y = {18, 28, 38};
	private static final int VALVE_Y = 50;
	private static final int SQUEEZE_Y = 61;
	private static final int SLIDER_WIDTH = 36;
	private static final int SLIDER_HEIGHT = 10;
	private static final int HELIUM_X = 137;
	private static final int HELIUM_WIDTH = 11;
	private static final int HELIUM_HEIGHT = 21;
	private static final int MASS = 0xFFC9D3E0;
	private static final int HYDROGEN = 0xFFF08CB4;
	private static final int HELIUM = 0xFFF6C96B;
	private static final int[] STOCKS = {Theme.ENERGY, HYDROGEN, HELIUM, 0xFFFF6A3D};

	private final IntConsumer press;
	private float shownMass;
	private float shownKelvin;
	private float shownStability;

	StarPanel(IntConsumer press) {
		this.press = press;
	}

	private static boolean over(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	private static int dial(MachineView view, int index) {
		return view.dial(index);
	}

	/** 0 when there is no star, otherwise its phase and one more. */
	private static StarPhase phase(MachineView view) {
		int phase = dial(view, StarAnchorBlockEntity.DIAL_PHASE);
		return phase == 0 ? null : StarPhase.values()[Math.min(phase, StarPhase.values().length) - 1];
	}

	private static boolean alight(MachineView view) {
		StarPhase phase = phase(view);
		return phase != null && phase.alight();
	}

	// ---- Drawing

	void draw(GuiGraphicsExtractor graphics, MachineMenu menu, Font font, double mouseX, double mouseY) {
		MachineView view = menu.view();
		Theme.draw(graphics, Theme.WELL, WINDOW_X, WINDOW_Y, WINDOW, WINDOW);
		drawStar(graphics, view);
		drawButton(graphics, view, font, over(mouseX, mouseY, WINDOW_X, BUTTON_Y, WINDOW, BUTTON_HEIGHT));
		if (alight(view)) {
			drawGauges(graphics, view);
		} else {
			drawStocks(graphics, view);
		}
		drawSlider(graphics, VALVE_Y, dial(view, StarAnchorBlockEntity.DIAL_VALVE), HYDROGEN, over(mouseX, mouseY, GAUGE_X, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT));
		drawSlider(graphics, SQUEEZE_Y, dial(view, StarAnchorBlockEntity.DIAL_SQUEEZE), Theme.MAGNETISM, over(mouseX, mouseY, GAUGE_X, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT));
		drawHelium(graphics, dial(view, StarAnchorBlockEntity.DIAL_HELIUM) != 0, over(mouseX, mouseY, HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT));
	}

	private void drawStar(GuiGraphicsExtractor graphics, MachineView view) {
		if (phase(view) == null) {
			// Nothing yet: only the mark of what will be there.
			int middleX = WINDOW_X + WINDOW / 2;
			int middleY = WINDOW_Y + WINDOW / 2;
			float breath = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 700F);
			int color = ARGB.color(0.3F + 0.4F * breath, 0x9D86FF);
			graphics.outline(middleX - 11, middleY - 11, 23, 23, color);
			graphics.fill(middleX, middleY, middleX + 1, middleY + 1, 0xFFFFF7DC);
			return;
		}
		ClientStar star = starOf(view);
		if (star != null) {
			var look = StarPicture.look(star.view());
			float radius = 8 + 5.5F * dial(view, StarAnchorBlockEntity.DIAL_MASS) / 1_000F;
			StarPicture.draw(graphics, look, radius, 0.9F, absoluteX(graphics, WINDOW_X + 2), absoluteY(graphics, WINDOW_Y + 2), WINDOW - 4, WINDOW - 4);
		}
	}

	/** The star of this very anchor. */
	private static ClientStar starOf(MachineView view) {
		return ClientStars.at(new BlockPos(dial(view, StarAnchorBlockEntity.DIAL_PLACE), dial(view, StarAnchorBlockEntity.DIAL_PLACE + 1), dial(view, StarAnchorBlockEntity.DIAL_PLACE + 2)));
	}

	/** Pictures ignore the pose of the interface: they need real coordinates. */
	private static int absoluteX(GuiGraphicsExtractor graphics, int x) {
		return Math.round(graphics.pose().m20()) + x;
	}

	private static int absoluteY(GuiGraphicsExtractor graphics, int y) {
		return Math.round(graphics.pose().m21()) + y;
	}

	private static Component buttonText(MachineView view) {
		StarPhase phase = phase(view);
		return Component.translatable(phase == null ? "gui.protostar.ignite" : phase == StarPhase.IGNITING ? "gui.protostar.ignite.stop" : "gui.protostar.vent");
	}

	private void drawButton(GuiGraphicsExtractor graphics, MachineView view, Font font, boolean hovered) {
		StarPhase phase = phase(view);
		boolean ready = phase == null && view.status() == MachineStatus.STAR_READY;
		boolean urgent = phase == StarPhase.ALARM;
		boolean useful = ready || phase != null && phase != StarPhase.COLLAPSING;
		boolean bright = (ready || urgent) && Util.getMillis() / 350 % 2 == 0;
		int edge = urgent ? 0xFFFF6A3D : useful ? 0xFFD8A24A : Theme.LINE;
		graphics.fill(WINDOW_X, BUTTON_Y, WINDOW_X + WINDOW, BUTTON_Y + BUTTON_HEIGHT, hovered && useful ? 0xFFFFF7DC : edge);
		graphics.fill(WINDOW_X + 1, BUTTON_Y + 1, WINDOW_X + WINDOW - 1, BUTTON_Y + BUTTON_HEIGHT - 1, bright ? urgent ? 0xFF7A2A24 : 0xFF6B4A1E : 0xFF1D2540);
		Component text = buttonText(view);
		graphics.text(font, text, WINDOW_X + (WINDOW - font.width(text)) / 2 + 1, BUTTON_Y + 2, useful ? bright ? 0xFFFFF7DC : Theme.TITLE : Theme.DIM, false);
	}

	/** Four bars to fill before the ignition. */
	private static void drawStocks(GuiGraphicsExtractor graphics, MachineView view) {
		for (int stock = 0; stock < 4; stock++) {
			int y = GAUGES_Y[0] + stock * 7;
			float filled = stock(view, stock);
			graphics.fill(GAUGE_X, y, GAUGE_X + GAUGE_WIDTH, y + 6, 0xFF090C18);
			int end = Math.round((GAUGE_WIDTH - 2) * filled);
			graphics.fill(GAUGE_X + 1, y + 1, GAUGE_X + 1 + end, y + 5, filled >= 1 ? STOCKS[stock] : ARGB.linearLerp(0.45F, STOCKS[stock], 0xFF1D2540));
			if (filled >= 1) {
				graphics.fill(GAUGE_X + 1, y + 1, GAUGE_X + 1 + end, y + 2, 0x70FFFFFF);
			}
		}
	}

	private static float stock(MachineView view, int stock) {
		return stock == 3 ? dial(view, StarAnchorBlockEntity.DIAL_AMPOULES) / 8F : dial(view, StarAnchorBlockEntity.DIAL_READY + stock) / 1_000F;
	}

	private void drawGauges(GuiGraphicsExtractor graphics, MachineView view) {
		shownMass += (dial(view, StarAnchorBlockEntity.DIAL_MASS) / 1_000F - shownMass) * 0.25F;
		shownKelvin += ((float) (dial(view, StarAnchorBlockEntity.DIAL_KELVIN) / StarBalance.HOTTEST) - shownKelvin) * 0.25F;
		shownStability += (dial(view, StarAnchorBlockEntity.DIAL_STABILITY) / 1_000F - shownStability) * 0.25F;
		bar(graphics, GAUGES_Y[0], shownMass, x -> MASS);
		needle(graphics, GAUGES_Y[0], dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS) / 100F);
		bar(graphics, GAUGES_Y[1], shownKelvin, x -> HeatColor.of(x));
		mark(graphics, GAUGES_Y[1], (float) (StarBalance.DWARF_KELVIN / StarBalance.HOTTEST));
		needle(graphics, GAUGES_Y[1], (float) (dial(view, StarAnchorBlockEntity.DIAL_SETTLED_KELVIN) / StarBalance.HOTTEST));
		boolean danger = shownStability < 0.25F && Util.getMillis() / 300 % 2 == 0;
		bar(graphics, GAUGES_Y[2], shownStability, x -> danger ? 0xFFFF6A3D : Theme.MAGNETISM);
		mark(graphics, GAUGES_Y[2], (float) StarBalance.RESCUED);
	}

	private interface Paint {
		int at(float place);
	}

	private static void bar(GuiGraphicsExtractor graphics, int y, float filled, Paint paint) {
		Theme.draw(graphics, Theme.WELL, GAUGE_X, y, GAUGE_WIDTH, GAUGE_HEIGHT);
		int inner = GAUGE_WIDTH - 4;
		int end = Math.round(inner * Math.clamp(filled, 0F, 1F));
		for (int x = 0; x < end; x++) {
			int color = paint.at((float) x / inner);
			graphics.fill(GAUGE_X + 2 + x, y + 2, GAUGE_X + 3 + x, y + GAUGE_HEIGHT - 2, color);
		}
		if (end > 0) {
			graphics.fill(GAUGE_X + 2, y + 2, GAUGE_X + 2 + end, y + 3, 0x40FFFFFF);
		}
	}

	/** Where the value goes if nothing changes. */
	private static void needle(GuiGraphicsExtractor graphics, int y, float place) {
		int x = GAUGE_X + 2 + Math.round((GAUGE_WIDTH - 5) * Math.clamp(place, 0F, 1F));
		graphics.fill(x, y, x + 1, y + GAUGE_HEIGHT, 0xFFFFFFFF);
		graphics.fill(x - 1, y, x + 2, y + 1, 0xFFFFFFFF);
	}

	private static void mark(GuiGraphicsExtractor graphics, int y, float place) {
		int x = GAUGE_X + 2 + Math.round((GAUGE_WIDTH - 5) * place);
		graphics.fill(x, y + 2, x + 1, y + GAUGE_HEIGHT - 2, 0x90090C18);
		graphics.fill(x, y + GAUGE_HEIGHT - 2, x + 1, y + GAUGE_HEIGHT - 1, 0xFFD8A24A);
	}

	private static void drawSlider(GuiGraphicsExtractor graphics, int y, int position, int color, boolean hovered) {
		Theme.draw(graphics, Theme.WELL, GAUGE_X, y, SLIDER_WIDTH, SLIDER_HEIGHT);
		for (int notch = 0; notch <= StarBalance.NOTCHES; notch++) {
			int x = notchX(notch);
			boolean lit = notch <= position && position > 0;
			graphics.fill(x, y + 3, x + 5, y + 7, lit ? color : 0xFF2A3552);
			if (lit) {
				graphics.fill(x, y + 3, x + 5, y + 4, 0x60FFFFFF);
			}
		}
		int handle = notchX(position);
		graphics.outline(handle - 1, y + 2, 7, 6, 0xFFF6D88A);
		if (hovered) {
			graphics.outline(GAUGE_X, y, SLIDER_WIDTH, SLIDER_HEIGHT, 0xFFFFF7DC);
		}
	}

	private static int notchX(int notch) {
		return GAUGE_X + 3 + notch * 6 + notch / 2;
	}

	/** A switch: up when the helium burns. */
	private static void drawHelium(GuiGraphicsExtractor graphics, boolean open, boolean hovered) {
		Theme.draw(graphics, Theme.WELL, HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT);
		graphics.fill(HELIUM_X + 5, VALVE_Y + 3, HELIUM_X + 6, VALVE_Y + HELIUM_HEIGHT - 3, 0xFF3B4A66);
		int y = open ? VALVE_Y + 3 : VALVE_Y + HELIUM_HEIGHT - 9;
		graphics.fill(HELIUM_X + 2, y, HELIUM_X + 9, y + 6, open ? HELIUM : 0xFF5B7090);
		graphics.fill(HELIUM_X + 2, y, HELIUM_X + 9, y + 1, 0x70FFFFFF);
		if (hovered) {
			graphics.outline(HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT, 0xFFFFF7DC);
		}
	}

	// ---- Words

	private static void hint(List<Component> lines, Component text) {
		for (String line : Theme.wrap(Minecraft.getInstance().font, text.getString(), 190)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}

	void explain(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (over(mouseX, mouseY, WINDOW_X, WINDOW_Y, WINDOW, WINDOW) && phase(view) != null) {
			explainStar(lines, view);
		} else if (over(mouseX, mouseY, WINDOW_X, BUTTON_Y, WINDOW, BUTTON_HEIGHT)) {
			StarPhase phase = phase(view);
			String key = phase == null ? "gui.protostar.ignite.hint" : phase == StarPhase.IGNITING ? "gui.protostar.ignite.stop.hint" : "gui.protostar.vent.hint";
			lines.add(buttonText(view).copy().withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable(key));
		} else if (over(mouseX, mouseY, GAUGE_X, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			int valve = dial(view, StarAnchorBlockEntity.DIAL_VALVE);
			lines.add(Component.translatable("gui.protostar.valve", valve, Math.round(StarBalance.hydrogenUse(valve))));
			hint(lines, Component.translatable("gui.protostar.valve.hint", dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS)));
		} else if (over(mouseX, mouseY, GAUGE_X, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			int squeeze = dial(view, StarAnchorBlockEntity.DIAL_SQUEEZE);
			lines.add(Component.translatable("gui.protostar.squeeze", squeeze));
			hint(lines, Component.translatable("gui.protostar.squeeze.hint"));
			if (squeeze >= 3) {
				lines.add(Component.translatable("gui.protostar.squeeze.danger").withStyle(ChatFormatting.GOLD));
			}
		} else if (over(mouseX, mouseY, HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT)) {
			lines.add(Component.translatable(dial(view, StarAnchorBlockEntity.DIAL_HELIUM) != 0 ? "gui.protostar.helium.open" : "gui.protostar.helium.closed"));
			hint(lines, Component.translatable("gui.protostar.helium.hint"));
		} else if (alight(view)) {
			explainGauges(lines, view, mouseX, mouseY);
		} else {
			for (int stock = 0; stock < 4; stock++) {
				if (over(mouseX, mouseY, GAUGE_X, GAUGES_Y[0] + stock * 7, GAUGE_WIDTH, 7)) {
					lines.add(Component.translatable("gui.protostar.stock" + stock, Theme.percent(stock(view, stock))));
					hint(lines, Component.translatable("gui.protostar.stock" + stock + ".hint"));
				}
			}
		}
	}

	private static void explainStar(List<Component> lines, MachineView view) {
		ClientStar star = starOf(view);
		if (star != null && !star.view().name().isEmpty()) {
			lines.add(Component.literal(star.view().name()).withStyle(ChatFormatting.GOLD));
		}
		StarStage stage = StarStage.values()[Math.min(dial(view, StarAnchorBlockEntity.DIAL_STAGE), StarStage.values().length - 1)];
		lines.add(Component.translatable(stage.translationKey()));
		lines.add(Component.translatable("gui.protostar.star_light", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_LIGHT))).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("gui.protostar.star_field", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_FIELD))).withStyle(ChatFormatting.GRAY));
		hint(lines, Component.translatable(stage == StarStage.PROTOSTAR ? "gui.protostar.next_stage.protostar" : "gui.protostar.next_stage.yellow_dwarf"));
	}

	private static void explainGauges(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (over(mouseX, mouseY, GAUGE_X, GAUGES_Y[0], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.mass", String.format(Locale.ROOT, "%.1f", dial(view, StarAnchorBlockEntity.DIAL_MASS) / 10F)));
			hint(lines, Component.translatable("gui.protostar.mass.hint", dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS)));
		} else if (over(mouseX, mouseY, GAUGE_X, GAUGES_Y[1], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.kelvin", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_KELVIN))));
			hint(lines, Component.translatable("gui.protostar.star_kelvin.hint", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_SETTLED_KELVIN))));
		} else if (over(mouseX, mouseY, GAUGE_X, GAUGES_Y[2], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.stability", dial(view, StarAnchorBlockEntity.DIAL_STABILITY) / 10));
			hint(lines, Component.translatable("gui.protostar.stability.hint"));
		}
	}

	// ---- Clicks

	boolean click(double mouseX, double mouseY, MachineView view) {
		if (over(mouseX, mouseY, WINDOW_X, BUTTON_Y, WINDOW, BUTTON_HEIGHT)) {
			StarPhase phase = phase(view);
			send(phase == null || phase == StarPhase.IGNITING ? StarAnchorBlockEntity.IGNITE_BUTTON : StarAnchorBlockEntity.VENT_BUTTON);
			return true;
		}
		if (over(mouseX, mouseY, GAUGE_X, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			send(StarAnchorBlockEntity.VALVE_BUTTONS + notchAt(mouseX));
			return true;
		}
		if (over(mouseX, mouseY, GAUGE_X, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			send(StarAnchorBlockEntity.SQUEEZE_BUTTONS + notchAt(mouseX));
			return true;
		}
		if (over(mouseX, mouseY, HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT)) {
			send(StarAnchorBlockEntity.HELIUM_BUTTON);
			return true;
		}
		return false;
	}

	private static int notchAt(double mouseX) {
		int best = 0;
		for (int notch = 1; notch <= StarBalance.NOTCHES; notch++) {
			if (Math.abs(mouseX - notchX(notch) - 2.5) < Math.abs(mouseX - notchX(best) - 2.5)) {
				best = notch;
			}
		}
		return best;
	}

	private void send(int button) {
		press.accept(MachineMenu.OWN_BUTTONS + button);
	}

	boolean scroll(MachineView view, double mouseX, double mouseY, double amount) {
		boolean valve = over(mouseX, mouseY, GAUGE_X, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT);
		if (amount == 0 || !valve && !over(mouseX, mouseY, GAUGE_X, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			return false;
		}
		int position = dial(view, valve ? StarAnchorBlockEntity.DIAL_VALVE : StarAnchorBlockEntity.DIAL_SQUEEZE);
		int wanted = Math.clamp(position + (amount > 0 ? 1 : -1), 0, StarBalance.NOTCHES);
		if (wanted != position) {
			send((valve ? StarAnchorBlockEntity.VALVE_BUTTONS : StarAnchorBlockEntity.SQUEEZE_BUTTONS) + wanted);
		}
		return true;
	}
}
