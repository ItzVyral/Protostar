package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.rail.ItemFamily;
import fr.vyral.protostar.rail.SorterBlockEntity;
import fr.vyral.protostar.rail.SorterMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Five examples around a crystal, one switch, and a line saying what the sorter is doing with them. */
public final class SorterScreen extends AbstractContainerScreen<SorterMenu> {
	private static final int WIDTH = 176;
	private static final int HEIGHT = 178;
	private static final int STATUS_Y = 76;
	private static final int SWITCH_X = 8;
	private static final int SWITCH_Y = 59;
	private static final int HALF_WIDTH = 80;
	private static final int SWITCH_HEIGHT = 13;
	private static final int CRYSTAL_X = 80;
	private static final int CRYSTAL_Y = 40;

	public SorterScreen(SorterMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().translate(leftPos, topPos);
		Theme.draw(graphics, Theme.PANEL, 0, 0, WIDTH, HEIGHT);
		drawField(graphics);
		for (Slot slot : menu.slots) {
			Theme.draw(graphics, slot.index < SorterBlockEntity.SAMPLES ? Theme.SLOT_SAMPLE : Theme.SLOT, slot.x - 1, slot.y - 1, 18, 18);
		}
		drawSwitch(graphics);
		drawStatus(graphics);
		graphics.pose().popMatrix();
	}

	/** Threads of light from the crystal to each example it follows. */
	private void drawField(GuiGraphicsExtractor graphics) {
		float beat = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 350F);
		for (int index = 0; index < SorterBlockEntity.SAMPLES; index++) {
			if (!menu.slots.get(index).hasItem()) {
				continue;
			}
			float dx = SorterMenu.SAMPLE_PLACES[index][0] + 8 - (CRYSTAL_X + 8);
			float dy = SorterMenu.SAMPLE_PLACES[index][1] + 8 - (CRYSTAL_Y + 7);
			graphics.pose().pushMatrix();
			graphics.pose().translate(CRYSTAL_X + 8, CRYSTAL_Y + 7);
			graphics.pose().rotate((float) Mth.atan2(dy, dx));
			graphics.fill(0, 0, Math.round(Mth.sqrt(dx * dx + dy * dy)), 1, (int) (0x60 + 0x70 * beat) << 24 | Theme.MAGNETISM & 0xFFFFFF);
			graphics.pose().popMatrix();
		}
		Theme.draw(graphics, Theme.CRYSTAL, CRYSTAL_X, CRYSTAL_Y, 16, 16);
	}

	private void drawSwitch(GuiGraphicsExtractor graphics) {
		for (int half = 0; half < 2; half++) {
			int x = SWITCH_X + half * HALF_WIDTH;
			boolean chosen = menu.families() == (half == 1);
			Theme.draw(graphics, Theme.WELL, x, SWITCH_Y, HALF_WIDTH, SWITCH_HEIGHT);
			if (chosen) {
				graphics.fill(x + 2, SWITCH_Y + 2, x + HALF_WIDTH - 2, SWITCH_Y + SWITCH_HEIGHT - 2, 0xFF5B45C4);
				graphics.fill(x + 2, SWITCH_Y + 2, x + HALF_WIDTH - 2, SWITCH_Y + 3, Theme.MAGNETISM);
			} else if (overSwitch(graphics.mouseX(), graphics.mouseY()) == half) {
				graphics.fill(x + 2, SWITCH_Y + 2, x + HALF_WIDTH - 2, SWITCH_Y + SWITCH_HEIGHT - 2, 0xFF2B2158);
			}
			Component text = Component.translatable(half == 0 ? "gui.protostar.sorter.exact" : "gui.protostar.sorter.family");
			graphics.text(font, text, x + (HALF_WIDTH - font.width(text)) / 2, SWITCH_Y + 3, chosen ? 0xFFFFFFFF : Theme.DIM, false);
		}
	}

	private Signal signal() {
		return menu.containers() == 0 || !menu.hasSamples() && menu.kinds() == 0 ? Signal.BLOCKED : Signal.ON;
	}

	private String statusKey() {
		return "gui.protostar.sorter." + (menu.containers() == 0 ? "alone" : menu.hasSamples() ? "samples" : menu.kinds() == 0 ? "empty" : "learns");
	}

	private void drawStatus(GuiGraphicsExtractor graphics) {
		Theme.draw(graphics, Theme.WELL, 8, STATUS_Y, 160, 14);
		graphics.fill(12, STATUS_Y + 4, 18, STATUS_Y + 10, signal() == Signal.ON ? Theme.MAGNETISM : signal().color());
		graphics.fill(12, STATUS_Y + 4, 17, STATUS_Y + 5, 0x60FFFFFF);
		graphics.text(font, Component.translatable(statusKey()), 22, STATUS_Y + 3, signal() == Signal.BLOCKED ? 0xFFFFA04A : Theme.TEXT, false);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.text(font, title, 8, 7, Theme.TITLE, false);
		graphics.text(font, Component.translatable("gui.protostar.sorter.examples"), 8, 22, Theme.DIM, false);
	}

	// ---- Explanations

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		List<Component> lines = new ArrayList<>();
		int half = overSwitch(graphics.mouseX(), graphics.mouseY());
		if (half >= 0) {
			lines.add(Component.translatable(half == 0 ? "gui.protostar.sorter.exact" : "gui.protostar.sorter.family"));
			gray(lines, half == 0 ? "gui.protostar.sorter.exact.hint" : "gui.protostar.sorter.family.hint");
		} else if (isHovering(8, STATUS_Y, 160, 14, graphics.mouseX(), graphics.mouseY())) {
			lines.add(Component.translatable(statusKey()));
			gray(lines, statusKey() + ".hint", menu.kinds());
		} else if (getHoveredSlot() != null && getHoveredSlot().slot().index < SorterBlockEntity.SAMPLES) {
			ItemStack example = getHoveredSlot().slot().getItem();
			if (example.isEmpty()) {
				lines.add(Component.translatable("gui.protostar.sorter.slot"));
				gray(lines, "gui.protostar.sorter.slot.hint");
			} else {
				lines.add(example.getHoverName());
				ItemFamily family = menu.families() ? ItemFamily.of(example.getItem()) : null;
				if (family != null) {
					lines.add(Component.translatable("gui.protostar.sorter.family_of", family.title()).withColor(Theme.MAGNETISM & 0xFFFFFF));
				} else if (menu.families()) {
					gray(lines, "gui.protostar.sorter.no_family");
				}
				gray(lines, "gui.protostar.sorter.remove");
			}
		}
		if (!lines.isEmpty() && (menu.getCarried().isEmpty() || half >= 0)) {
			graphics.setTooltipForNextFrame(font, lines, Optional.empty(), graphics.mouseX(), graphics.mouseY());
		}
	}

	private void gray(List<Component> lines, String key, Object... values) {
		for (String line : Theme.wrap(font, Component.translatable(key, values).getString(), 180)) {
			lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
	}

	// ---- Clicks

	/** 0 for exact items, 1 for families, -1 elsewhere. */
	private int overSwitch(double mouseX, double mouseY) {
		for (int half = 0; half < 2; half++) {
			if (isHovering(SWITCH_X + half * HALF_WIDTH, SWITCH_Y, HALF_WIDTH, SWITCH_HEIGHT, mouseX, mouseY)) {
				return half;
			}
		}
		return -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int half = overSwitch(event.x(), event.y());
		if (half >= 0) {
			if (menu.families() != (half == 1)) {
				minecraft.gameMode.handleInventoryButtonClick(menu.containerId, SorterMenu.FAMILY_BUTTON);
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F, 0.25F));
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
}
