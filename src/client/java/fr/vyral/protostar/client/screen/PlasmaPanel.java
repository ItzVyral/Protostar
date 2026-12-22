package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.plasma.HeatBalance;
import fr.vyral.protostar.registry.ModRecipes;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The controls of the plasma chamber: a lever, a thermometer that says where it is going, and the purge valve. */
public final class PlasmaPanel {
	private static final Identifier VALVE = Theme.sprite("valve");
	private static final Identifier HANDLE = Theme.sprite("lever_handle");
	private static final int LEVER_X = 113;
	private static final int LEVER_Y = 18;
	private static final int LEVER_WIDTH = 16;
	private static final int LEVER_HEIGHT = 37;
	private static final int NOTCH = 7;
	private static final int HEAT_X = 66;
	private static final int HEAT_Y = 58;
	private static final int HEAT_WIDTH = 86;
	private static final int HEAT_HEIGHT = 14;
	private static final int VALVE_X = 155;
	private static final int VALVE_Y = 59;
	private static final int VALVE_SIZE = 12;

	private final IntConsumer press;
	private float shownKelvin = HeatBalance.COLD;

	/** @param press sends the number of a button to the server */
	PlasmaPanel(IntConsumer press) {
		this.press = press;
	}

	/** What the status line says: during the alarm it also says what to do, one after the other. */
	static Component statusLine(MachineView view) {
		boolean advice = view.status() == MachineStatus.OVERHEATING && Util.getMillis() / 2_000 % 2 == 1;
		return advice ? Component.translatable("gui.protostar.lower_the_lever") : view.status().text(view.statusValue());
	}

	private static boolean over(double x, double y, int left, int top, int width, int height) {
		return x >= left && x < left + width && y >= top && y < top + height;
	}

	/** The middle of a notch, the highest one on top. */
	private static int notchY(int notch) {
		return LEVER_Y + LEVER_HEIGHT - 5 - notch * NOTCH;
	}

	private static int heatX(float kelvin) {
		return HEAT_X + 2 + Math.round((HEAT_WIDTH - 4) * Math.clamp(kelvin / HeatBalance.HOTTEST, 0F, 1F));
	}

	void draw(GuiGraphicsExtractor graphics, MachineMenu menu, double mouseX, double mouseY) {
		MachineView view = menu.view();
		drawLanes(graphics, view, menu);
		drawLever(graphics, view, over(mouseX, mouseY, LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT));
		drawHeat(graphics, view);
		boolean purging = over(mouseX, mouseY, VALVE_X, VALVE_Y, VALVE_SIZE, VALVE_SIZE);
		boolean urgent = view.dial(PlasmaChamberBlockEntity.DIAL_STRAIN) > 0 && Util.getMillis() / 300 % 2 == 0;
		if (purging || urgent) {
			graphics.fill(VALVE_X - 1, VALVE_Y - 1, VALVE_X + VALVE_SIZE + 1, VALVE_Y + VALVE_SIZE + 1, purging ? 0x60FFF7DC : 0x70FF6A3D);
		}
		if (urgent) {
			graphics.outline(LEVER_X - 1, LEVER_Y - 1, LEVER_WIDTH + 2, LEVER_HEIGHT + 2, 0xFFFF6A3D);
		}
		Theme.draw(graphics, VALVE, VALVE_X, VALVE_Y, VALVE_SIZE, VALVE_SIZE);
	}

	/** Beside each ore, how far it is. Blue when the plasma is still too cold for it. */
	private static void drawLanes(GuiGraphicsExtractor graphics, MachineView view, MachineMenu menu) {
		int kelvin = view.dial(PlasmaChamberBlockEntity.DIAL_KELVIN);
		for (int lane = 0; lane < PlasmaChamberBlockEntity.LANES; lane++) {
			Slot slot = menu.getSlot(lane);
			int least = slot.hasItem() ? ModRecipes.kelvinFor(Minecraft.getInstance().level, slot.getItem()) : 0;
			if (least == 0) {
				continue;
			}
			boolean cold = kelvin < least;
			// On the left edge: the number of items covers the bottom.
			int done = cold ? 16 : Math.round(16 * Math.min(1, view.progress()[lane]));
			graphics.fill(slot.x, slot.y, slot.x + 2, slot.y + 16, 0xFF090C18);
			graphics.fill(slot.x, slot.y + 16 - done, slot.x + 2, slot.y + 16, cold ? 0xFF3B6FB0 : HeatColor.of(kelvin / HeatBalance.HOTTEST));
		}
	}

	/** Says how hot a plasma must be for an item, while its interface is open. */
	public static void explainItem(ItemStack stack, List<Component> lines) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null || !(client.player.containerMenu instanceof MachineMenu menu) || menu.kind() != MachineKind.PLASMA_CHAMBER) {
			return;
		}
		int least = ModRecipes.kelvinFor(client.level, stack);
		if (least > 0) {
			lines.add(Component.translatable("gui.protostar.least_kelvin", Theme.number(least)).withStyle(menu.view().dial(PlasmaChamberBlockEntity.DIAL_KELVIN) < least ? ChatFormatting.BLUE : ChatFormatting.GOLD));
		}
	}

	private static void drawLever(GuiGraphicsExtractor graphics, MachineView view, boolean hovered) {
		int position = view.dial(PlasmaChamberBlockEntity.DIAL_LEVER);
		Theme.draw(graphics, Theme.WELL, LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT);
		for (int notch = 0; notch <= HeatBalance.NOTCHES; notch++) {
			int y = notchY(notch);
			boolean lit = notch <= position && position > 0;
			graphics.fill(LEVER_X + 3, y, LEVER_X + LEVER_WIDTH - 3, y + 1, lit ? HeatColor.of(0.3F + 0.16F * notch) : 0xFF3B4A66);
		}
		graphics.fill(LEVER_X + 7, notchY(HeatBalance.NOTCHES), LEVER_X + 9, notchY(0) + 1, 0xFF0D1020);
		Theme.draw(graphics, HANDLE, LEVER_X + 1, notchY(position) - 2, 14, 5);
		if (hovered) {
			graphics.outline(LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT, 0xFFFFF7DC);
		}
	}

	private void drawHeat(GuiGraphicsExtractor graphics, MachineView view) {
		shownKelvin += (view.dial(PlasmaChamberBlockEntity.DIAL_KELVIN) - shownKelvin) * 0.3F;
		Theme.draw(graphics, Theme.WELL, HEAT_X, HEAT_Y, HEAT_WIDTH, HEAT_HEIGHT);
		int top = HEAT_Y + 2;
		int bottom = HEAT_Y + HEAT_HEIGHT - 4;
		int limit = heatX(HeatBalance.LIMIT);
		graphics.fill(limit, top, HEAT_X + HEAT_WIDTH - 2, bottom, 0xFF3A1420);
		int end = heatX(shownKelvin);
		for (int x = HEAT_X + 2; x < end; x++) {
			graphics.fill(x, top, x + 1, bottom, HeatColor.of((float) (x - HEAT_X - 2) / (HEAT_WIDTH - 4)));
		}
		mark(graphics, heatX(HeatBalance.WORKING), top, bottom, end);
		mark(graphics, heatX(HeatBalance.FUSION), top, bottom, end);
		graphics.fill(limit, top - 1, limit + 1, bottom + 1, 0xFFFF6A3D);
		// The white needle: where the heat will settle if nothing changes.
		if (view.dial(PlasmaChamberBlockEntity.DIAL_LEVER) > 0) {
			int needle = heatX(view.dial(PlasmaChamberBlockEntity.DIAL_SETTLING));
			graphics.fill(needle, top - 2, needle + 1, bottom + 1, 0xFFFFFFFF);
			graphics.fill(needle - 1, top - 2, needle + 2, top - 1, 0xFFFFFFFF);
		}
		int strain = Math.round((HEAT_WIDTH - 4) * view.dial(PlasmaChamberBlockEntity.DIAL_STRAIN) / 1000F);
		if (strain > 0) {
			graphics.fill(HEAT_X + 2, bottom + 1, HEAT_X + 2 + strain, bottom + 2, Util.getMillis() / 200 % 2 == 0 ? 0xFFFF6A3D : 0xFFFFDB7D);
		}
	}

	/** Dark on the light, light on the dark. */
	private static void mark(GuiGraphicsExtractor graphics, int x, int top, int bottom, int end) {
		graphics.fill(x, top, x + 1, bottom, x < end ? 0x90090C18 : 0xFF5B7090);
	}

	void explain(List<Component> lines, MachineView view, double mouseX, double mouseY) {
		if (over(mouseX, mouseY, LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT)) {
			int position = view.dial(PlasmaChamberBlockEntity.DIAL_LEVER);
			lines.add(Component.translatable("gui.protostar.lever", position));
			lines.add(Component.translatable("gui.protostar.lever.hint").withStyle(ChatFormatting.GRAY));
		} else if (over(mouseX, mouseY, HEAT_X, HEAT_Y, HEAT_WIDTH, HEAT_HEIGHT)) {
			lines.add(Component.translatable("gui.protostar.kelvin", Theme.number(view.dial(PlasmaChamberBlockEntity.DIAL_KELVIN))));
			lines.add(Component.translatable("gui.protostar.speed", view.dial(PlasmaChamberBlockEntity.DIAL_SPEED)).withStyle(ChatFormatting.GRAY));
			if (view.dial(PlasmaChamberBlockEntity.DIAL_LEVER) > 0) {
				int settling = view.dial(PlasmaChamberBlockEntity.DIAL_SETTLING);
				boolean danger = settling > HeatBalance.LIMIT;
				lines.add(Component.translatable(danger ? "gui.protostar.settling.danger" : "gui.protostar.settling", Theme.number(settling)).withStyle(danger ? ChatFormatting.GOLD : ChatFormatting.WHITE));
			}
			if (view.dial(PlasmaChamberBlockEntity.DIAL_STRAIN) > 0) {
				lines.add(Component.translatable("gui.protostar.strain", view.dial(PlasmaChamberBlockEntity.DIAL_STRAIN) / 10).withStyle(ChatFormatting.GOLD));
			}
			for (String line : Theme.wrap(Minecraft.getInstance().font, Component.translatable("gui.protostar.marks").getString(), 180)) {
				lines.add(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY));
			}
		} else if (over(mouseX, mouseY, VALVE_X, VALVE_Y, VALVE_SIZE, VALVE_SIZE)) {
			lines.add(Component.translatable("gui.protostar.purge").withStyle(ChatFormatting.GOLD));
			for (String line : Theme.wrap(Minecraft.getInstance().font, Component.translatable("gui.protostar.purge.hint").getString(), 180)) {
				lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
			}
		}
	}

	/** Returns whether something was there. */
	boolean click(double mouseX, double mouseY) {
		if (over(mouseX, mouseY, LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT)) {
			int notch = Math.clamp(Math.round((notchY(0) - (float) mouseY + 0.5F) / NOTCH), 0, HeatBalance.NOTCHES);
			press.accept(MachineMenu.OWN_BUTTONS + notch);
			return true;
		}
		if (over(mouseX, mouseY, VALVE_X, VALVE_Y, VALVE_SIZE, VALVE_SIZE)) {
			press.accept(MachineMenu.OWN_BUTTONS + PlasmaChamberBlockEntity.PURGE_BUTTON);
			return true;
		}
		return false;
	}

	boolean scroll(MachineView view, double mouseX, double mouseY, double amount) {
		if (amount == 0 || !over(mouseX, mouseY, LEVER_X, LEVER_Y, LEVER_WIDTH, LEVER_HEIGHT)) {
			return false;
		}
		int position = view.dial(PlasmaChamberBlockEntity.DIAL_LEVER);
		int wanted = Math.clamp(position + (amount > 0 ? 1 : -1), 0, HeatBalance.NOTCHES);
		if (wanted != position) {
			press.accept(MachineMenu.OWN_BUTTONS + wanted);
		}
		return true;
	}
}
