package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.multiblock.PartLook;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** The plan of a multiblock: turned with the mouse, taken apart layer by layer, with what the player still lacks. */
public final class BlueprintScreen extends Screen {
	private static final int WIDTH = 312;
	private static final int HEIGHT = 178;
	private static final int PICTURE_X = 8;
	private static final int PICTURE_Y = 20;
	private static final int PICTURE_WIDTH = 160;
	private static final int PICTURE_HEIGHT = 138;
	private static final int LIST_X = 175;
	private static final int ROW = 19;

	private final @Nullable Screen parent;
	private final Blueprint plan;
	private float yaw = 35;
	private float pitch = 28;
	private boolean touched;
	private int layer = BlueprintPicture.ALL_LAYERS;
	private int left;
	private int top;

	private record Need(ItemStack shown, Component name, int wanted, int owned) {
	}

	BlueprintScreen(@Nullable Screen parent, Blueprint plan) {
		super(Component.translatable("screen.protostar.blueprint"));
		this.parent = parent;
		this.plan = plan;
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		Theme.draw(graphics, Theme.PANEL, left, top, WIDTH, HEIGHT);
		Theme.draw(graphics, Theme.WELL, left + PICTURE_X, top + PICTURE_Y, PICTURE_WIDTH, PICTURE_HEIGHT);
		if (!touched) {
			yaw = 35 + Util.getMillis() / 60F % 360;
		}
		BlueprintPicture.draw(graphics, plan, yaw, pitch, layer, left + PICTURE_X + 2, top + PICTURE_Y + 2, PICTURE_WIDTH - 4, PICTURE_HEIGHT - 4);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.text(font, title, left + 9, top + 7, Theme.TITLE, false);
		Component name = layer == BlueprintPicture.ALL_LAYERS ? Component.translatable("screen.protostar.blueprint.all") : Component.translatable("gui.protostar.build.layer", layer - plan.bottom() + 1);
		int middle = left + PICTURE_X + PICTURE_WIDTH / 2;
		graphics.text(font, name, middle - font.width(name) / 2, top + PICTURE_Y + PICTURE_HEIGHT + 6, Theme.TEXT, false);
		arrow(graphics, "‹", left + PICTURE_X + 3);
		arrow(graphics, "›", left + PICTURE_X + PICTURE_WIDTH - 8);
		int y = top + PICTURE_Y;
		for (Need need : needs()) {
			graphics.item(need.shown, left + LIST_X, y);
			boolean enough = need.owned >= need.wanted;
			graphics.text(font, need.name, left + LIST_X + 20, y, Theme.TEXT, false);
			graphics.text(font, Component.translatable("gui.protostar.build.need", Math.min(need.owned, need.wanted), need.wanted), left + LIST_X + 20, y + 9, enough ? 0xFF7FD88F : Theme.DIM, false);
			y += ROW;
		}
		// At the bottom of the list, whatever its length.
		List<FormattedCharSequence> controls = font.split(Component.translatable("screen.protostar.blueprint.controls"), WIDTH - LIST_X - 8);
		for (int line = 0; line < controls.size(); line++) {
			graphics.text(font, controls.get(line), left + LIST_X, top + HEIGHT - 8 - (controls.size() - line) * 10, Theme.DIM, false);
		}
	}

	private void arrow(GuiGraphicsExtractor graphics, String symbol, int x) {
		boolean hovered = overArrow(graphics.mouseX(), graphics.mouseY(), x);
		graphics.text(font, symbol, x, top + PICTURE_Y + PICTURE_HEIGHT + 6, hovered ? 0xFFFFF7DC : Theme.ENERGY, false);
	}

	private boolean overArrow(double mouseX, double mouseY, int x) {
		return Math.abs(mouseX - x - 2) < 8 && Math.abs(mouseY - top - PICTURE_Y - PICTURE_HEIGHT - 10) < 8;
	}

	/** What the shown layers need, and what the player carries. */
	private List<Need> needs() {
		Map<Part, Integer> wanted = new LinkedHashMap<>();
		for (Blueprint.Cell cell : plan.cells()) {
			if (!cell.part().empty() && (layer == BlueprintPicture.ALL_LAYERS || cell.offset().getY() == layer)) {
				wanted.merge(cell.part(), 1, Integer::sum);
			}
		}
		List<Need> needs = new ArrayList<>();
		wanted.forEach((part, count) -> {
			boolean socket = part == ChamberBlueprint.SOCKET;
			// Casing is allowed in the crown, but it is no cooler: it would only blur the count.
			List<Block> blocks = socket ? part.options().subList(0, part.options().size() - 1) : part.options();
			int owned = 0;
			for (Block block : blocks) {
				owned += minecraft.player == null ? 0 : minecraft.player.getInventory().countItem(block.asItem());
			}
			Block shown = blocks.get((int) (Util.getMillis() / 1_500 % blocks.size()));
			needs.add(new Need(new ItemStack(shown), PartLook.name(part), count, owned));
		});
		return needs;
	}

	// ---- Controls

	private void turnLayer(int step) {
		int layers = plan.top() - plan.bottom() + 1;
		// One more position than there are layers: the whole plan.
		int now = layer == BlueprintPicture.ALL_LAYERS ? layers : layer - plan.bottom();
		int next = Math.floorMod(now + step, layers + 1);
		layer = next == layers ? BlueprintPicture.ALL_LAYERS : plan.bottom() + next;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (overArrow(event.x(), event.y(), left + PICTURE_X + 3)) {
			turnLayer(-1);
			return true;
		}
		if (overArrow(event.x(), event.y(), left + PICTURE_X + PICTURE_WIDTH - 8)) {
			turnLayer(1);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		touched = true;
		yaw = (float) ((yaw + dx) % 360);
		pitch = (float) Math.clamp(pitch + dy, -20, 80);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isLeft() || event.isDown()) {
			turnLayer(-1);
			return true;
		}
		if (event.isRight() || event.isUp()) {
			turnLayer(1);
			return true;
		}
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
