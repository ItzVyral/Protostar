package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.machine.Bank;
import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.SlotSpec;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.registry.ModFluids;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/** The interface of all machines: the work in the middle, the reason of a stop below it, modules and sides on the right. */
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
	private static final int WIDTH = 176;
	private static final int HEIGHT = 178;
	private static final int PANEL_WIDTH = 62;
	private static final int PANEL_HEIGHT = 124;
	private static final int CELL = 14;
	private static final int SIDES_X = MachineMenu.PANEL_X + 8;
	private static final int SIDES_Y = 72;
	private static final int STATUS_Y = 76;
	private static final int PRESSURE_X = 69;
	private static final int PRESSURE_Y = 40;
	private static final int PRESSURE_WIDTH = 38;

	/** The six sides laid flat, like an unfolded box. */
	private enum Cell {
		TOP(RelativeSide.TOP, 1, 0), LEFT(RelativeSide.LEFT, 0, 1), FRONT(RelativeSide.FRONT, 1, 1), RIGHT(RelativeSide.RIGHT, 2, 1),
		BOTTOM(RelativeSide.BOTTOM, 1, 2), BACK(RelativeSide.BACK, 2, 2);

		private final RelativeSide side;
		private final int x;
		private final int y;

		Cell(RelativeSide side, int column, int row) {
			this.side = side;
			this.x = SIDES_X + column * (CELL + 1);
			this.y = SIDES_Y + row * (CELL + 1);
		}
	}

	private static final int RESET_X = SIDES_X + 2;
	private static final int RESET_Y = SIDES_Y + 2 * (CELL + 1) + 3;

	private float gearAngle;
	private long lastFrame = Util.getMillis();
	/** Only for the plasma chamber, which has a lever and a thermometer of its own. */
	private final @Nullable PlasmaPanel plasma;
	private final @Nullable StarPanel star;
	private final @Nullable ForgePanel forge;
	private final @Nullable OutfallPanel outfall;
	private final @Nullable DomePanel dome;

	public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		plasma = menu.kind() == MachineKind.PLASMA_CHAMBER ? new PlasmaPanel(this::press) : null;
		star = menu.kind() == MachineKind.STAR_ANCHOR ? new StarPanel(this::press) : null;
		forge = menu.kind() == MachineKind.STAR_FORGE ? new ForgePanel(this::press) : null;
		outfall = menu.kind() == MachineKind.OUTFALL ? new OutfallPanel(this::press) : null;
		dome = menu.kind() == MachineKind.DOME_CORE ? new DomePanel(this::press) : null;
	}

	@Override
	protected void init() {
		super.init();
		// Centre both panels together, so that nothing leaves a small window.
		leftPos = Math.max(2, (width - MachineMenu.PANEL_X - PANEL_WIDTH) / 2);
		updateSlotWidgets();
	}

	// ---- Drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().translate(leftPos, topPos);
		Theme.draw(graphics, Theme.PANEL, 0, 0, WIDTH, HEIGHT);
		Theme.draw(graphics, Theme.PANEL, MachineMenu.PANEL_X, 0, PANEL_WIDTH, PANEL_HEIGHT);
		for (Slot slot : menu.slots) {
			drawSlot(graphics, slot);
		}
		MachineView view = menu.view();
		if (view.capacity() > 0) {
			Theme.draw(graphics, Theme.WELL, 8, 18, 16, 54);
		Theme.energyColumn(graphics, 10, 20, 12, 50, view.capacity() == 0 ? 0 : (float) view.energy() / view.capacity());
		for (int mark = 1; mark < 4; mark++) {
			graphics.fill(18, 20 + mark * 25 / 2, 22, 21 + mark * 25 / 2, 0x80090C18);
		}
		}
		drawTanks(graphics, view);
		switch (menu.kind()) {
			case FIREBOX_GENERATOR -> drawGenerator(graphics, view);
			case ROLLER_MILL -> drawMill(graphics, view);
			case COIL_FURNACE -> drawFurnace(graphics, view);
			case BATTERY -> drawBattery(graphics, view);
			case FLUID_TANK -> drawTankContent(graphics, view);
			case HOSE_PUMP -> drawSpinner(graphics, view, 81, 44);
			case ELECTROLYZER -> drawElectrolyzer(graphics, view);
			case CENTRIFUGE -> drawSpinner(graphics, view, 98, 45);
			case OUTFALL -> outfall.draw(graphics, view, font, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case PLASMA_CHAMBER -> plasma.draw(graphics, menu, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case STAR_ANCHOR -> star.draw(graphics, menu, font, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case STAR_LENS -> drawLens(graphics, view);
			case GATE_CORE -> GatePanel.draw(graphics, menu, font);
			case DOME_CORE -> dome.draw(graphics, menu, font, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case STAR_FORGE -> forge.draw(graphics, menu, font, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
		}
		drawStatus(graphics, view);
		drawSides(graphics, view);
		graphics.pose().popMatrix();
	}

	/** Where the tanks of each machine are drawn. */
	private record Gauge(int x, int y, int width, int height) {
	}

	private List<Gauge> gauges() {
		return switch (menu.kind()) {
			case FLUID_TANK -> List.of(new Gauge(8, 18, 64, 54));
			case HOSE_PUMP -> List.of(new Gauge(138, 18, 30, 54));
			case ELECTROLYZER -> List.of(new Gauge(40, 18, 26, 54), new Gauge(110, 18, 26, 54), new Gauge(142, 18, 26, 54));
			case CENTRIFUGE -> List.of(new Gauge(30, 18, 14, 54), new Gauge(46, 18, 14, 54), new Gauge(138, 18, 14, 54), new Gauge(154, 18, 14, 54));
			case STAR_ANCHOR -> List.of(new Gauge(27, 18, 12, 54), new Gauge(40, 18, 12, 54));
			case PLASMA_CHAMBER -> List.of(new Gauge(27, 18, 12, 54), new Gauge(40, 18, 12, 54), new Gauge(53, 18, 12, 54));
			default -> List.of();
		};
	}

	private void drawTanks(GuiGraphicsExtractor graphics, MachineView view) {
		List<Gauge> gauges = gauges();
		for (int index = 0; index < Math.min(gauges.size(), view.tanks().size()); index++) {
			Gauge gauge = gauges.get(index);
			MachineView.TankView tank = view.tanks().get(index);
			Theme.draw(graphics, Theme.WELL, gauge.x, gauge.y, gauge.width, gauge.height);
			int inner = gauge.height - 4;
			int filled = tank.amount() == 0 ? 0 : Math.max(1, Math.round(inner * Math.min(1F, (float) tank.amount() / tank.capacity())));
			if (filled > 0) {
				int color = FluidColors.of(tank.fluid());
				int bottom = gauge.y + gauge.height - 2;
				graphics.enableScissor(gauge.x + 2, bottom - filled, gauge.x + gauge.width - 2, bottom);
				for (int y = bottom - 16; y > bottom - filled - 16; y -= 16) {
					for (int x = gauge.x + 2; x < gauge.x + gauge.width - 2; x += 16) {
						graphics.blitSprite(GuiPipeline.TEXTURED, Theme.FLUID, x, y, 16, 16, color);
					}
				}
				graphics.disableScissor();
			}
			for (int mark = 1; mark < 4; mark++) {
				int y = gauge.y + 2 + mark * inner / 4;
				graphics.fill(gauge.x + gauge.width - 7, y, gauge.x + gauge.width - 2, y + 1, 0x80090C18);
			}
		}
	}

	private void explainTanks(GuiGraphicsExtractor graphics, MachineView view, List<Component> lines) {
		List<Gauge> gauges = gauges();
		for (int index = 0; index < Math.min(gauges.size(), view.tanks().size()); index++) {
			Gauge gauge = gauges.get(index);
			MachineView.TankView tank = view.tanks().get(index);
			if (over(graphics, gauge.x, gauge.y, gauge.width, gauge.height)) {
				lines.add(tank.amount() == 0 ? Component.translatable("gui.protostar.tank_empty")
						: FluidVariantAttributes.getName(tank.fluid()).copy().withColor(FluidColors.of(tank.fluid()) & 0xFFFFFF));
				lines.add(Component.translatable("gui.protostar.tank", Theme.number(tank.amount() / 81), Theme.number(tank.capacity() / 81)).withStyle(ChatFormatting.GRAY));
				String use = tankUse(index, tank.fluid());
				if (use != null) {
					for (String line : Theme.wrap(font, Component.translatable("gui.protostar.tank_use." + use).getString(), 180)) {
						lines.add(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY));
					}
				}
			}
		}
	}

	/** What a tank is for, where its place alone does not say it. */
	private @Nullable String tankUse(int index, FluidVariant fluid) {
		boolean spoiled = fluid.isOf(ModFluids.CONTAMINATED_WATER);
		return switch (menu.kind()) {
			case CENTRIFUGE -> new String[] {"oxygen", "spoiled", "clean", "rescued"}[index];
			case ELECTROLYZER -> spoiled ? "mixed" : null;
			case PLASMA_CHAMBER -> index == PlasmaChamberBlockEntity.WATER ? "coolant" : null;
			case HOSE_PUMP, FLUID_TANK -> spoiled ? "beware" : null;
			default -> null;
		};
	}

	/** The arrow of the work, and under it the pressure of the mixed gases, once there is any. */
	private void drawElectrolyzer(GuiGraphicsExtractor graphics, MachineView view) {
		int pressure = view.dial(ElectrolyzerBlockEntity.DIAL_PRESSURE);
		boolean pressed = pressure > 0 || view.status() == MachineStatus.CHOKED || view.status() == MachineStatus.PRESSURE_HELD;
		graphics.text(font, "→", 85, pressed ? 26 : 41, view.intensity() > 0.05F ? Theme.ENERGY : Theme.DIM, false);
		if (!pressed) {
			return;
		}
		boolean alarm = view.status() == MachineStatus.PRESSURE_ALARM;
		boolean blink = alarm && Util.getMillis() / 200 % 2 == 0;
		Theme.draw(graphics, Theme.WELL, PRESSURE_X, PRESSURE_Y, PRESSURE_WIDTH, 11);
		int inner = PRESSURE_WIDTH - 4;
		int end = Math.round(inner * pressure / 1000F);
		for (int column = 0; column < inner; column++) {
			float place = (float) column / inner;
			int color = place < 0.5F ? ARGB.srgbLerp(place * 2, 0xFF7A5BE0, 0xFFFF8FD2) : ARGB.srgbLerp(place * 2 - 1, 0xFFFF8FD2, 0xFFFF5A3D);
			graphics.fill(PRESSURE_X + 2 + column, PRESSURE_Y + 2, PRESSURE_X + 3 + column, PRESSURE_Y + 9, column < end ? blink ? 0xFFFFF7DC : color : ARGB.srgbLerp(0.82F, color, 0xFF090C18));
		}
		if (alarm) {
			graphics.outline(PRESSURE_X - 1, PRESSURE_Y - 1, PRESSURE_WIDTH + 2, 13, blink ? 0xFFFFF7DC : 0xFFFF6A3D);
		}
		String percent = pressure / 10 + " %";
		graphics.text(font, percent, PRESSURE_X + (PRESSURE_WIDTH - font.width(percent)) / 2, PRESSURE_Y + 14, alarm ? 0xFFFFA04A : Theme.DIM, false);
	}

	private void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
		int index = slot.index;
		int machineSlots = menu.kind().slots().size();
		if (index < machineSlots) {
			boolean output = menu.kind().slots().get(index).role() == SlotSpec.Role.OUTPUT;
			Theme.draw(graphics, output ? Theme.SLOT_OUTPUT : Theme.SLOT, slot.x - 1, slot.y - 1, 18, 18);
		} else {
			Theme.draw(graphics, index < machineSlots + MachineKind.UPGRADE_SLOTS ? Theme.SLOT_MODULE : Theme.SLOT, slot.x - 1, slot.y - 1, 18, 18);
		}
	}

	private void drawGenerator(GuiGraphicsExtractor graphics, MachineView view) {
		Theme.draw(graphics, Theme.FLAME_OFF, 57, 34, 14, 14);
		int burning = Mth.ceil(view.secondary() * 14);
		if (burning > 0) {
			graphics.enableScissor(57, 48 - burning, 71, 48);
			Theme.draw(graphics, Theme.FLAME_ON, 57, 34, 14, 14);
			graphics.disableScissor();
		}
		// The thermometer: the hotter, the more energy.
		Theme.draw(graphics, Theme.WELL, 84, 40, 58, 12);
		gradient(graphics, 86, 42, 54, 8, view.intensity());
	}

	private static void gradient(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float filled) {
		int end = Math.round(width * Math.clamp(filled, 0F, 1F));
		for (int column = 0; column < end; column++) {
			graphics.fill(x + column, y, x + column + 1, y + height, HeatColor.of((float) column / width));
		}
	}

	private void drawMill(GuiGraphicsExtractor graphics, MachineView view) {
		long now = Util.getMillis();
		gearAngle = (gearAngle + (now - lastFrame) * 0.006F * view.intensity()) % (Mth.PI * 2);
		lastFrame = now;
		gear(graphics, 80, 38, gearAngle);
		gear(graphics, 94, 38, -gearAngle + 0.39F);
		Theme.draw(graphics, Theme.WELL, 66, 50, 42, 8);
		int done = Math.round(38 * view.progress()[0]);
		if (done > 0) {
			graphics.fill(68, 52, 68 + done, 56, 0xFFD8A24A);
			graphics.fill(68, 52, 68 + done, 53, 0xFFF6D88A);
		}
	}

	/** One big gear for what turns, with the progress below. */
	private void drawSpinner(GuiGraphicsExtractor graphics, MachineView view, int x, int y) {
		long now = Util.getMillis();
		gearAngle = (gearAngle + (now - lastFrame) * 0.008F * view.intensity()) % (Mth.PI * 2);
		lastFrame = now;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y - 5);
		graphics.pose().scale(1.5F, 1.5F);
		gear(graphics, 0, 0, gearAngle);
		graphics.pose().popMatrix();
		Theme.draw(graphics, Theme.WELL, x - 15, y + 12, 30, 7);
		int done = Math.round(26 * view.progress()[0]);
		if (done > 0) {
			graphics.fill(x - 13, y + 14, x - 13 + done, y + 17, 0xFFD8A24A);
		}
	}

	private void drawTankContent(GuiGraphicsExtractor graphics, MachineView view) {
		MachineView.TankView tank = view.tanks().getFirst();
		Component name = tank.amount() == 0 ? Component.translatable("gui.protostar.tank_empty") : FluidVariantAttributes.getName(tank.fluid());
		int count = view.dial(FluidTankBlockEntity.DIAL_COUNT);
		int step = count > 1 ? 11 : 14;
		int y = count > 1 ? 18 : 24;
		graphics.text(font, name, 80, y, tank.amount() == 0 ? Theme.DIM : FluidColors.of(tank.fluid()), false);
		graphics.text(font, Theme.number(tank.amount() / 81) + " mB", 80, y + step, Theme.TEXT, false);
		graphics.text(font, "/ " + Theme.number(tank.capacity() / 81) + " mB", 80, y + 2 * step, Theme.DIM, false);
		if (count > 1) {
			graphics.text(font, Component.translatable("gui.protostar.bank.joined", count), 80, y + 3 * step, Theme.TITLE, false);
			graphics.text(font, Component.translatable("gui.protostar.bank.own", Theme.number(view.dial(FluidTankBlockEntity.DIAL_OWN)) + " mB"), 80, y + 4 * step, Theme.DIM, false);
		}
	}

	/** What a group of tanks or batteries is, for whoever points at its numbers. */
	private void explainBank(List<Component> lines, String kind, int count, boolean limited, @Nullable Component rate) {
		if (count > 1) {
			lines.add(Component.translatable("gui.protostar.bank." + kind, count));
		}
		if (rate != null) {
			lines.add(rate);
		}
		for (String line : Theme.wrap(font, Component.translatable(limited ? "gui.protostar.bank.limited" : "gui.protostar.bank.hint", Bank.MOST).getString(), 190)) {
			lines.add(Component.literal(line).withStyle(limited ? ChatFormatting.GOLD : ChatFormatting.GRAY));
		}
	}

	private static void gear(GuiGraphicsExtractor graphics, int centerX, int centerY, float angle) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(centerX, centerY);
		graphics.pose().rotate(angle);
		Theme.draw(graphics, Theme.GEAR, -8, -8, 16, 16);
		graphics.pose().popMatrix();
	}

	private void drawFurnace(GuiGraphicsExtractor graphics, MachineView view) {
		int color = HeatColor.of(view.intensity() * 0.5F);
		for (int lane = 0; lane < view.progress().length; lane++) {
			int x = 63 + lane * 27;
			// The coil above the lane shares its heat, the bar below shows how far the item is.
			for (int turn = 0; turn < 4; turn++) {
				graphics.fill(x + turn * 4, 38, x + turn * 4 + 3, 41, view.intensity() < 0.02F ? 0xFF5E2B25 : color);
			}
			Theme.draw(graphics, Theme.WELL, x + 4, 43, 8, 11);
			int done = Math.round(7 * view.progress()[lane]);
			if (done > 0) {
				graphics.fill(x + 6, 45, x + 10, 45 + done, color);
			}
		}
	}

	private void drawBattery(GuiGraphicsExtractor graphics, MachineView view) {
		int count = view.dial(BatteryBlockEntity.DIAL_COUNT);
		int y = count > 1 ? 18 : 22;
		graphics.text(font, Component.literal(Theme.number(view.energy()) + " E"), 34, y, Theme.ENERGY, false);
		graphics.text(font, Component.literal("/ " + Theme.number(view.capacity()) + " E"), 34, y + (count > 1 ? 11 : 12), Theme.DIM, false);
		if (count > 1) {
			graphics.text(font, Component.translatable("gui.protostar.bank.batteries", count), 34, 41, Theme.TITLE, false);
			graphics.text(font, Component.translatable("gui.protostar.bank.own", Theme.number(view.dial(BatteryBlockEntity.DIAL_OWN)) + " E"), 34, 52, Theme.DIM, false);
		}
		Component time = remainingTime(view);
		if (time != null) {
			graphics.text(font, time, 34, count > 1 ? 63 : 52, Theme.DIM, false);
		}
	}

	private static @Nullable Component remainingTime(MachineView view) {
		int rate = view.rate();
		long missing = rate > 0 ? view.capacity() - view.energy() : view.energy();
		if (rate == 0 || missing <= 0) {
			return null;
		}
		long seconds = missing / Math.abs(rate) / 20;
		String text = seconds >= 3600 ? seconds / 3600 + " h " + seconds % 3600 / 60 + " min" : seconds >= 60 ? seconds / 60 + " min " + seconds % 60 + " s" : seconds + " s";
		return Component.translatable(rate > 0 ? "gui.protostar.battery_time_full" : "gui.protostar.battery_time_empty", text);
	}

	/** What a lens gathers, what it sends on, and how to aim it. */
	private void drawLens(GuiGraphicsExtractor graphics, MachineView view) {
		int distance = view.dial(2);
		graphics.text(font, distance == 0 ? Component.translatable("gui.protostar.lens.blind") : Component.translatable("gui.protostar.lens.star", distance), 34, 20, distance == 0 ? Theme.DIM : Theme.TITLE, false);
		graphics.text(font, Component.translatable("gui.protostar.lens.gathers", view.rate()), 34, 32, view.rate() > 0 ? Theme.ENERGY : Theme.DIM, false);
		Component beam = switch (view.dial(1)) {
			case 0 -> Component.translatable("gui.protostar.lens.no_target");
			case 1 -> Component.translatable("gui.protostar.lens.sends", view.dial(0));
			default -> Component.translatable("gui.protostar.lens.hidden");
		};
		int y = 46;
		for (var line : font.split(beam, 132)) {
			graphics.text(font, line, 34, y, view.dial(1) == 2 ? 0xFFFFA04A : Theme.DIM, false);
			y += 10;
		}
	}

	private void drawStatus(GuiGraphicsExtractor graphics, MachineView view) {
		Theme.draw(graphics, Theme.WELL, 8, STATUS_Y, 160, 14);
		Signal signal = view.status().signal();
		boolean lit = signal != Signal.BLOCKED || Util.getMillis() / 400 % 2 == 0;
		graphics.fill(12, STATUS_Y + 4, 18, STATUS_Y + 10, lit ? signal.color() : 0xFF6E1F2E);
		graphics.fill(12, STATUS_Y + 4, 17, STATUS_Y + 5, 0x60FFFFFF);
		graphics.text(font, StarPanel.statusLine(view), 22, STATUS_Y + 3, signal == Signal.BLOCKED ? 0xFFFFA04A : Theme.TEXT, false);
	}

	private void drawSides(GuiGraphicsExtractor graphics, MachineView view) {
		for (Cell cell : Cell.values()) {
			FaceMode mode = view.faces().get(cell.side);
			graphics.fill(cell.x, cell.y, cell.x + CELL, cell.y + CELL, 0xFF090C18);
			graphics.fill(cell.x + 1, cell.y + 1, cell.x + CELL - 1, cell.y + CELL - 1, mode.color());
			graphics.fill(cell.x + 1, cell.y + 1, cell.x + CELL - 1, cell.y + 2, 0x50FFFFFF);
			graphics.fill(cell.x + 1, cell.y + CELL - 2, cell.x + CELL - 1, cell.y + CELL - 1, 0x50000000);
			graphics.fill(cell.x + 3, cell.y + 3, cell.x + CELL - 3, cell.y + CELL - 3, 0xFF1D2540);
			if (cell.side == RelativeSide.FRONT) {
				graphics.fill(cell.x + 5, cell.y + 5, cell.x + CELL - 5, cell.y + CELL - 5, mode.color());
			}
			if (over(graphics, cell.x, cell.y, CELL, CELL)) {
				graphics.outline(cell.x, cell.y, CELL, CELL, 0xFFFFF7DC);
			}
		}
		Theme.draw(graphics, Theme.RESET, RESET_X, RESET_Y, 9, 9);
		if (over(graphics, RESET_X, RESET_Y, 9, 9)) {
			graphics.outline(RESET_X - 1, RESET_Y - 1, 11, 11, 0xFFFFF7DC);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.text(font, title, menu.remote() ? 18 : 8, 7, Theme.TITLE, false);
		if (menu.remote()) {
			graphics.text(font, "‹", 9, 7, over(graphics, 5, 4, 12, 12) ? 0xFFFFF7DC : Theme.MAGNETISM, false);
			Component afar = Component.translatable("gui.protostar.remote");
			graphics.text(font, afar, WIDTH - 9 - font.width(afar), 7 + (menu.view().rate() == 0 ? 0 : 10), Theme.MAGNETISM, false);
		}
		MachineView view = menu.view();
		if (view.rate() != 0) {
			Component rate = Component.translatable("gui.protostar.rate", view.rate() > 0 ? "+" + view.rate() : Integer.toString(view.rate()));
			graphics.text(font, rate, WIDTH - 9 - font.width(rate), 7, Theme.ENERGY, false);
		}
		centered(graphics, Component.translatable("gui.protostar.modules"), 7);
		centered(graphics, Component.translatable("gui.protostar.sides"), SIDES_Y - 12);
	}

	private void centered(GuiGraphicsExtractor graphics, Component text, int y) {
		graphics.text(font, text, MachineMenu.PANEL_X + (PANEL_WIDTH - font.width(text)) / 2, y, Theme.TITLE, false);
	}

	// ---- Explanations

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		if (menu.getCarried().isEmpty()) {
			List<Component> lines = explain(graphics);
			if (!lines.isEmpty()) {
				graphics.setTooltipForNextFrame(font, lines, Optional.empty(), graphics.mouseX(), graphics.mouseY());
			}
		}
	}

	private List<Component> explain(GuiGraphicsExtractor graphics) {
		MachineView view = menu.view();
		List<Component> lines = new ArrayList<>();
		if (view.capacity() > 0 && over(graphics, 8, 18, 16, 54)) {
			lines.add(Component.translatable("gui.protostar.energy", Theme.number(view.energy()), Theme.number(view.capacity())));
			lines.add(Component.translatable("gui.protostar.rate", view.rate() > 0 ? "+" + view.rate() : Integer.toString(view.rate())).withStyle(ChatFormatting.GRAY));
		} else if (over(graphics, 8, STATUS_Y, 160, 14)) {
			lines.add(view.status().text(view.statusValue()));
			for (String line : Theme.wrap(font, view.status().hint(view.statusValue()).getString(), 180)) {
				lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
			}
		} else if (menu.remote() && over(graphics, 5, 4, 12, 12)) {
			lines.add(Component.translatable("gui.protostar.remote.back"));
		} else if (menu.remote() && getHoveredSlot() != null && !(getHoveredSlot().slot().container instanceof Inventory)) {
			lines.add(Component.translatable("gui.protostar.remote.locked"));
		} else if (over(graphics, RESET_X, RESET_Y, 9, 9)) {
			lines.add(Component.translatable("gui.protostar.reset_sides"));
		} else if (over(graphics, MachineMenu.MODULES_X - 1, MachineMenu.MODULES_Y - 1, 36, 36)) {
			if (getHoveredSlot() != null && !getHoveredSlot().slot().hasItem()) {
				lines.add(Component.translatable("gui.protostar.module_slot"));
			}
		} else {
			explainWork(graphics, view, lines);
			explainTanks(graphics, view, lines);
			for (Cell cell : Cell.values()) {
				if (over(graphics, cell.x, cell.y, CELL, CELL)) {
					FaceMode mode = view.faces().get(cell.side);
					lines.add(Component.translatable("message.protostar.side", Component.translatable(cell.side.translationKey()),
							Component.translatable(mode.translationKey()).withColor(mode == FaceMode.CLOSED ? 0x8FA3BD : mode.color() & 0xFFFFFF)));
					lines.add(Component.translatable(mode.translationKey() + ".hint").withStyle(ChatFormatting.GRAY));
					lines.add(Component.translatable("gui.protostar.side_controls").withStyle(ChatFormatting.DARK_GRAY));
				}
			}
		}
		return lines;
	}

	private void explainWork(GuiGraphicsExtractor graphics, MachineView view, List<Component> lines) {
		switch (menu.kind()) {
			case FIREBOX_GENERATOR -> {
				if (over(graphics, 84, 40, 58, 12)) {
					lines.add(Component.translatable("gui.protostar.heat", Theme.percent(view.intensity())));
				} else if (over(graphics, 57, 34, 14, 14)) {
					lines.add(Component.translatable("gui.protostar.fuel", Theme.percent(view.secondary())));
				}
			}
			case ROLLER_MILL -> {
				if (over(graphics, 66, 28, 42, 32)) {
					lines.add(Component.translatable("gui.protostar.speed", Theme.percent(view.intensity())));
					lines.add(Component.translatable("gui.protostar.progress", Theme.percent(view.progress()[0])).withStyle(ChatFormatting.GRAY));
				}
			}
			case COIL_FURNACE -> {
				for (int lane = 0; lane < view.progress().length; lane++) {
					if (over(graphics, 63 + lane * 27, 37, 16, 18)) {
						lines.add(Component.translatable("gui.protostar.heat", Theme.percent(view.intensity())));
						lines.add(Component.translatable("gui.protostar.progress", Theme.percent(view.progress()[lane])).withStyle(ChatFormatting.GRAY));
					}
				}
			}
			case HOSE_PUMP, CENTRIFUGE -> {
				int x = menu.kind() == MachineKind.HOSE_PUMP ? 81 : 98;
				if (over(graphics, x - 16, 26, 32, 40)) {
					lines.add(Component.translatable("gui.protostar.speed", Theme.percent(view.intensity())));
					lines.add(Component.translatable("gui.protostar.progress", Theme.percent(view.progress()[0])).withStyle(ChatFormatting.GRAY));
				}
			}
			case STAR_ANCHOR -> star.explain(lines, view, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case PLASMA_CHAMBER -> plasma.explain(lines, view, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case DOME_CORE -> dome.explain(lines, view, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case STAR_FORGE -> forge.explain(lines, menu, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case GATE_CORE -> GatePanel.explain(lines, menu, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case OUTFALL -> outfall.explain(lines, view, graphics.mouseX() - leftPos, graphics.mouseY() - topPos);
			case ELECTROLYZER -> {
				if (view.dial(ElectrolyzerBlockEntity.DIAL_PRESSURE) > 0 && over(graphics, PRESSURE_X, PRESSURE_Y, PRESSURE_WIDTH, 24)) {
					lines.add(Component.translatable("gui.protostar.pressure", view.dial(ElectrolyzerBlockEntity.DIAL_PRESSURE) / 10));
					for (String line : Theme.wrap(font, Component.translatable("gui.protostar.pressure.hint").getString(), 180)) {
						lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
					}
				}
			}
			case FLUID_TANK -> {
				if (over(graphics, 78, 18, 90, 56)) {
					int rate = view.dial(FluidTankBlockEntity.DIAL_RATE);
					explainBank(lines, "tanks", view.dial(FluidTankBlockEntity.DIAL_COUNT), view.dial(FluidTankBlockEntity.DIAL_LIMITED) > 0,
							rate == 0 ? null : Component.translatable("gui.protostar.bank.rate", (rate > 0 ? "+" : "") + rate).withStyle(ChatFormatting.GRAY));
				}
			}
			case BATTERY -> {
				if (over(graphics, 32, 18, 136, 56)) {
					explainBank(lines, "batteries", view.dial(BatteryBlockEntity.DIAL_COUNT), view.dial(BatteryBlockEntity.DIAL_LIMITED) > 0, null);
				}
			}
			case STAR_LENS -> {
			}
		}
	}

	private boolean over(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		return isHovering(x, y, width, height, graphics.mouseX(), graphics.mouseY());
	}

	// ---- Clicks

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse() || event.isRightMouse()) {
			if (menu.remote() && isHovering(5, 4, 12, 12, event.x(), event.y())) {
				press(MachineMenu.BACK_BUTTON);
				return true;
			}
			for (Cell cell : Cell.values()) {
				if (isHovering(cell.x, cell.y, CELL, CELL, event.x(), event.y())) {
					press(MachineMenu.buttonFor(cell.side, event.isRightMouse()));
					return true;
				}
			}
			if (plasma != null && plasma.click(event.x() - leftPos, event.y() - topPos)) {
				return true;
			}
			if (star != null && star.click(event.x() - leftPos, event.y() - topPos, menu.view())) {
				return true;
			}
			if (forge != null && forge.click(event.x() - leftPos, event.y() - topPos)) {
				return true;
			}
			if (dome != null && dome.click(menu.view(), event.x() - leftPos, event.y() - topPos)) {
				return true;
			}
			if (outfall != null && outfall.click(event.x() - leftPos, event.y() - topPos)) {
				return true;
			}
			if (isHovering(RESET_X, RESET_Y, 9, 9, event.x(), event.y())) {
				press(MachineMenu.RESET_BUTTON);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
		return plasma != null && plasma.scroll(menu.view(), mouseX - leftPos, mouseY - topPos, vertical)
				|| outfall != null && outfall.scroll(mouseX - leftPos, mouseY - topPos, vertical)
				|| star != null && star.scroll(menu.view(), mouseX - leftPos, mouseY - topPos, vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
	}

	private void press(int button) {
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F, 0.25F));
	}

	@Override
	protected boolean hasClickedOutside(double mouseX, double mouseY) {
		boolean inPanel = mouseX >= leftPos + MachineMenu.PANEL_X && mouseX < leftPos + MachineMenu.PANEL_X + PANEL_WIDTH && mouseY >= topPos && mouseY < topPos + PANEL_HEIGHT;
		return !inPanel && super.hasClickedOutside(mouseX, mouseY);
	}
}
