package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarAdvice;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.star.Rhythm;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
	/** Each row starts with its mark. */
	private static final int ICON_X = 98;
	private static final int GAUGE_X = 106;
	private static final int GAUGE_WIDTH = 42;
	private static final int GAUGE_HEIGHT = 9;
	private static final int[] GAUGES_Y = {18, 28, 38};
	private static final int VALVE_Y = 50;
	private static final int SQUEEZE_Y = 61;
	private static final int SLIDER_WIDTH = 29;
	private static final int SLIDER_HEIGHT = 10;
	private static final int NOTCH = 4;
	private static final int HELIUM_X = 137;
	private static final int HELIUM_WIDTH = 11;
	private static final int HELIUM_HEIGHT = 21;
	private static final int MASS = 0xFFC9D3E0;
	private static final int HYDROGEN = 0xFFF08CB4;
	private static final int HELIUM = 0xFFF6C96B;
	private static final int DANGER = 0xFFFF6A3D;
	private static final int[] STOCKS = {Theme.ENERGY, HYDROGEN, HELIUM, 0xFFFF6A3D};
	private static final Identifier HYDROGEN_ICON = Theme.sprite("icon_hydrogen");
	private static final Identifier HELIUM_ICON = Theme.sprite("icon_helium");
	private static final Identifier DANGER_ICON = Theme.sprite("icon_danger");
	private static final Identifier SQUEEZE_ICON = Theme.sprite("icon_squeeze");
	private static final Identifier[] STOCK_ICONS = {Theme.sprite("icon_energy"), HYDROGEN_ICON, HELIUM_ICON, Theme.sprite("icon_ampoule")};
	private static final Identifier[] GAUGE_ICONS = {Theme.MASS_ICON, Theme.HEAT_ICON, Theme.STABILITY_ICON};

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

	/** A row, with its mark. */
	private static boolean overRow(double x, double y, int top, int width, int height) {
		return over(x, y, ICON_X, top, GAUGE_X - ICON_X + width, height);
	}

	private static void icon(GuiGraphicsExtractor graphics, Identifier icon, int x, int y) {
		Theme.draw(graphics, icon, x, y, Theme.ICON, Theme.ICON);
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
		// While it changes, its three values are still what everybody looks at.
		return phase != null && (phase.alight() || phase == StarPhase.TURNING);
	}

	// ---- Drawing

	void draw(GuiGraphicsExtractor graphics, MachineMenu menu, Font font, double mouseX, double mouseY) {
		MachineView view = menu.view();
		Theme.draw(graphics, Theme.WELL, WINDOW_X, WINDOW_Y, WINDOW, WINDOW);
		drawStar(graphics, view);
		drawDanger(graphics, view, font);
		drawButton(graphics, view, font, over(mouseX, mouseY, WINDOW_X, BUTTON_Y, WINDOW, BUTTON_HEIGHT));
		if (alight(view)) {
			drawGauges(graphics, view);
		} else {
			drawStocks(graphics, view);
		}
		drawSlider(graphics, VALVE_Y, dial(view, StarAnchorBlockEntity.DIAL_VALVE), HYDROGEN, HYDROGEN, over(mouseX, mouseY, GAUGE_X, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT));
		drawSlider(graphics, SQUEEZE_Y, dial(view, StarAnchorBlockEntity.DIAL_SQUEEZE), Theme.MAGNETISM, DANGER, over(mouseX, mouseY, GAUGE_X, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT));
		icon(graphics, HYDROGEN_ICON, ICON_X, VALVE_Y + 1);
		icon(graphics, SQUEEZE_ICON, ICON_X, SQUEEZE_Y + 1);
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

	/** How far everything would be destroyed: never a surprise, before the ignition as well as after. */
	private static void drawDanger(GuiGraphicsExtractor graphics, MachineView view, Font font) {
		int danger = dial(view, StarAnchorBlockEntity.DIAL_DANGER);
		if (danger > 0) {
			icon(graphics, DANGER_ICON, WINDOW_X + 2, WINDOW_Y + WINDOW - 9);
			graphics.text(font, Integer.toString(danger), WINDOW_X + 11, WINDOW_Y + WINDOW - 9, 0xFFFFA04A, true);
		}
	}

	private static void explainDanger(List<Component> lines, MachineView view) {
		int danger = dial(view, StarAnchorBlockEntity.DIAL_DANGER);
		if (danger > 0) {
			lines.add(Component.translatable("gui.protostar.danger", danger).withColor(0xFFA04A));
			hint(lines, Component.translatable("gui.protostar.danger.hint"));
		}
	}

	/** What the status line says: during the alarm, how long is left and the one thing to do. */
	static Component statusLine(MachineView view) {
		ClientStar star = view.status() == MachineStatus.STAR_ALARM ? starOf(view) : null;
		return star == null ? PlasmaPanel.statusLine(view) : Component.translatable("gui.protostar.star_alarm", view.statusValue(), StarAdvice.of(star.view(), view.statusValue()));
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
			icon(graphics, STOCK_ICONS[stock], ICON_X, y);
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

	private static StarStage stage(MachineView view) {
		return StarStage.values()[Math.min(dial(view, StarAnchorBlockEntity.DIAL_STAGE), StarStage.values().length - 1)];
	}

	private void drawGauges(GuiGraphicsExtractor graphics, MachineView view) {
		shownMass += (dial(view, StarAnchorBlockEntity.DIAL_MASS) / 1_000F - shownMass) * 0.25F;
		shownKelvin += (stage(view).heat(dial(view, StarAnchorBlockEntity.DIAL_KELVIN)) - shownKelvin) * 0.25F;
		shownStability += (dial(view, StarAnchorBlockEntity.DIAL_STABILITY) / 1_000F - shownStability) * 0.25F;
		for (int gauge = 0; gauge < GAUGES_Y.length; gauge++) {
			icon(graphics, GAUGE_ICONS[gauge], ICON_X, GAUGES_Y[gauge] + 1);
		}
		bar(graphics, GAUGES_Y[0], shownMass, x -> MASS);
		needle(graphics, GAUGES_Y[0], dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS) / 100F);
		StarStage stage = stage(view);
		bar(graphics, GAUGES_Y[1], shownKelvin, x -> StarTint.of(stage.tint(), x));
		if (stage != StarStage.PULSAR) {
			// The disc of a hole may go as cold as it likes.
			if (stage != StarStage.BLACK_HOLE) {
				mark(graphics, GAUGES_Y[1], stage.heat(stage == StarStage.BLUE_GIANT ? StarBalance.GIANT_LEAST_KELVIN : StarBalance.DWARF_KELVIN));
			}
			needle(graphics, GAUGES_Y[1], stage.heat(dial(view, StarAnchorBlockEntity.DIAL_SETTLED_KELVIN)));
		}
		if (stage.ordinal() > StarStage.YELLOW_DWARF.ordinal()) {
			// Under this mark, it is only a dwarf again.
			mark(graphics, GAUGES_Y[0], (float) (stage == StarStage.BLUE_GIANT ? StarBalance.GIANT_LEAST_MASS : stage == StarStage.PULSAR ? StarBalance.PULSAR_LEAST_MASS : StarBalance.HOLE_LEAST_MASS) / 100);
		}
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

	/** @param high the colour of the last two notches, those that ask for care */
	private static void drawSlider(GuiGraphicsExtractor graphics, int y, int position, int color, int high, boolean hovered) {
		Theme.draw(graphics, Theme.WELL, GAUGE_X, y, SLIDER_WIDTH, SLIDER_HEIGHT);
		for (int notch = 0; notch <= StarBalance.NOTCHES; notch++) {
			int x = notchX(notch);
			boolean lit = notch <= position && position > 0;
			int own = notch >= StarBalance.NOTCHES - 1 ? high : color;
			graphics.fill(x, y + 3, x + NOTCH, y + 7, lit ? own : ARGB.linearLerp(own == color ? 0 : 0.25F, 0xFF2A3552, own));
			if (lit) {
				graphics.fill(x, y + 3, x + NOTCH, y + 4, 0x60FFFFFF);
			}
		}
		int handle = notchX(position);
		graphics.outline(handle - 1, y + 2, NOTCH + 2, 6, 0xFFF6D88A);
		if (hovered) {
			graphics.outline(GAUGE_X, y, SLIDER_WIDTH, SLIDER_HEIGHT, 0xFFFFF7DC);
		}
	}

	private static int notchX(int notch) {
		return GAUGE_X + 3 + notch * (NOTCH + 1);
	}

	/** A switch under its mark: up when the helium burns. */
	private static void drawHelium(GuiGraphicsExtractor graphics, boolean open, boolean hovered) {
		Theme.draw(graphics, Theme.WELL, HELIUM_X, VALVE_Y, HELIUM_WIDTH, HELIUM_HEIGHT);
		icon(graphics, HELIUM_ICON, HELIUM_X + 2, VALVE_Y + 2);
		graphics.fill(HELIUM_X + 3, VALVE_Y + 10, HELIUM_X + 8, VALVE_Y + HELIUM_HEIGHT - 2, 0xFF2A3552);
		int y = open ? VALVE_Y + 10 : VALVE_Y + HELIUM_HEIGHT - 6;
		graphics.fill(HELIUM_X + 2, y, HELIUM_X + 9, y + 4, open ? HELIUM : 0xFF5B7090);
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
		if (over(mouseX, mouseY, WINDOW_X, WINDOW_Y, WINDOW, WINDOW)) {
			if (phase(view) != null) {
				explainStar(lines, view);
			}
			explainDanger(lines, view);
		} else if (over(mouseX, mouseY, WINDOW_X, BUTTON_Y, WINDOW, BUTTON_HEIGHT)) {
			StarPhase phase = phase(view);
			String key = phase == null ? "gui.protostar.ignite.hint" : phase == StarPhase.IGNITING ? "gui.protostar.ignite.stop.hint" : "gui.protostar.vent.hint";
			lines.add(buttonText(view).copy().withStyle(ChatFormatting.GOLD));
			hint(lines, Component.translatable(key));
			int danger = dial(view, StarAnchorBlockEntity.DIAL_DANGER);
			if (phase == null && danger > 0) {
				for (String line : Theme.wrap(Minecraft.getInstance().font, Component.translatable("gui.protostar.ignite.danger", danger).getString(), 190)) {
					lines.add(Component.literal(line).withColor(0xFFA04A));
				}
			}
		} else if (overRow(mouseX, mouseY, VALVE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
			int valve = dial(view, StarAnchorBlockEntity.DIAL_VALVE);
			if (alight(view) && stage(view) == StarStage.PULSAR) {
				lines.add(Component.translatable("gui.protostar.valve.pulsar", valve));
				hint(lines, Component.translatable("gui.protostar.valve.pulsar.hint", Rhythm.period(valve)));
				return;
			}
			lines.add(Component.translatable("gui.protostar.valve", valve, Math.round(StarBalance.hydrogenUse(stage(view), valve))));
			hint(lines, alight(view) && stage(view) == StarStage.BLACK_HOLE ? Component.translatable("gui.protostar.valve.hole.hint") : Component.translatable("gui.protostar.valve.hint", dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS)));
		} else if (overRow(mouseX, mouseY, SQUEEZE_Y, SLIDER_WIDTH, SLIDER_HEIGHT)) {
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
				if (overRow(mouseX, mouseY, GAUGES_Y[0] + stock * 7, GAUGE_WIDTH, 7)) {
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
		StarStage stage = stage(view);
		lines.add(Component.translatable(stage.translationKey()));
		lines.add(Component.translatable("gui.protostar.star_light", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_LIGHT))).withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("gui.protostar.star_field", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_FIELD))).withStyle(ChatFormatting.GRAY));
		if (stage == StarStage.PULSAR) {
			lines.add(Component.translatable("gui.protostar.pulse_period", Rhythm.period(star == null ? 0 : star.view().motion().spin())).withStyle(ChatFormatting.GRAY));
		}
		hint(lines, Component.translatable("gui.protostar.next_stage." + stage.id()));
	}

	private static void explainGauges(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (overRow(mouseX, mouseY, GAUGES_Y[0], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.mass", String.format(Locale.ROOT, "%.1f", dial(view, StarAnchorBlockEntity.DIAL_MASS) / 10F)));
			hint(lines, Component.translatable("gui.protostar.mass.hint", dial(view, StarAnchorBlockEntity.DIAL_SETTLED_MASS)));
		} else if (overRow(mouseX, mouseY, GAUGES_Y[1], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.kelvin", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_KELVIN))));
			hint(lines, Component.translatable("gui.protostar.star_kelvin.hint", Theme.number(dial(view, StarAnchorBlockEntity.DIAL_SETTLED_KELVIN))));
		} else if (overRow(mouseX, mouseY, GAUGES_Y[2], GAUGE_WIDTH, GAUGE_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.stability", dial(view, StarAnchorBlockEntity.DIAL_STABILITY) / 10));
			hint(lines, Component.translatable("gui.protostar.stability.hint", StarBalance.ALARM_TICKS / 20));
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
			if (Math.abs(mouseX - notchX(notch) - NOTCH / 2.0) < Math.abs(mouseX - notchX(best) - NOTCH / 2.0)) {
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
