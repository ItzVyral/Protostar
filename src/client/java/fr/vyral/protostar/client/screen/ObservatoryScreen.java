package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.ProtostarClient;
import fr.vyral.protostar.client.screen.Constellation.Star;
import fr.vyral.protostar.client.star.ApheliaSky;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.progress.WholeSky;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The guide of the mod: a map of the sky where each achievement lights a star, and where the next one shines in blue. */
public final class ObservatoryScreen extends Screen {
	private static final int WIDTH = 308;
	private static final int HEIGHT = 170;
	private static final int MAP_WIDTH = 204;
	private static final int DETAIL_X = MAP_WIDTH + 8;
	private static final int DETAIL_WIDTH = WIDTH - DETAIL_X - 8;
	private static final Identifier STAR_OFF = Theme.sprite("star_off");
	private static final Identifier STAR_NEXT = Theme.sprite("star_next");
	private static final Identifier STAR_LIT = Theme.sprite("star_lit");
	private static final Identifier SLEEPING_STAR = Theme.sprite("sleeping_star");
	private static final Identifier STAR_FIRE = Theme.sprite("sleeping_star_fire");
	private static final int STAR_SIZE = 56;
	/** Awake, it is as big as it was in its sleep: its glow comes on top. */
	private static final float LIVING_RADIUS = STAR_SIZE * 0.47F;
	/** Between the living star and the links that leave it. */
	private static final int LINK_GAP = 4;
	/** The tiers of the mod, from the first spark to the singularity. */
	private static final int TIERS = WholeSky.TIERS.size();

	private final List<Constellation> constellations = new ArrayList<>(WholeSky.TIERS.stream().map(Constellation::load).toList());
	private final Constellation secret = Constellation.load(WholeSky.SECRET);
	private Constellation constellation = constellations.getFirst();
	private @Nullable Star selected;
	private int left;
	private int top;
	/** Where the plan of a multiblock starts in the page of a star. */
	private int blueprintTop;

	private enum State {
		LIT, NEXT, FAR
	}

	public ObservatoryScreen() {
		super(Component.translatable("screen.protostar.observatory"));
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
		if (!constellations.contains(secret) && secret.stars().stream().anyMatch(this::lit)) {
			constellations.add(secret);
		}
		if (selected == null) {
			// Opens on the furthest tier the player has reached.
			for (int index = 1; index < TIERS && goalLit(index - 1); index++) {
				constellation = constellations.get(index);
			}
			selectNext();
		}
	}

	private void selectNext() {
		// A complete constellation opens on its goal, which tells how the tier ends.
		selected = constellation.stars().stream().filter(star -> state(star) == State.NEXT).findFirst()
					.or(() -> constellation.stars().stream().filter(star -> star.goal() && constellation.stars().stream().allMatch(this::lit)).findFirst())
					.orElse(constellation.stars().isEmpty() ? null : constellation.stars().getLast());
	}

	private boolean lit(Star star) {
		if (minecraft.getConnection() == null) {
			return false;
		}
		var advancements = minecraft.getConnection().getAdvancements();
		var holder = advancements.get(star.advancement());
		var progress = holder == null ? null : advancements.progress().get(holder);
		return progress != null && progress.isDone();
	}

	private boolean goalLit(int tier) {
		return constellations.get(tier).stars().stream().filter(Star::goal).allMatch(this::lit);
	}

	private int tier() {
		return constellations.indexOf(constellation);
	}

	/** For the tests: the last page. */
	public void last() {
		turnTo(constellations.size() - 1);
	}

	private void turnTo(int tier) {
		if (tier >= 0 && tier < constellations.size() && tier != tier()) {
			constellation = constellations.get(tier);
			selectNext();
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.OBSERVATORY, 0.7F, 0.4F));
		}
	}

	private @Nullable Star find(String name) {
		return constellation.stars().stream().filter(star -> star.name().equals(name)).findFirst().orElse(null);
	}

	private State state(Star star) {
		if (lit(star)) {
			return State.LIT;
		}
		if (star.parents().isEmpty() && tier() > 0 && !goalLit(tier() - 1)) {
			return State.FAR;
		}
		return star.parents().stream().map(this::find).allMatch(parent -> parent == null || lit(parent)) ? State.NEXT : State.FAR;
	}

	// ---- Drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		Theme.draw(graphics, Theme.PANEL, left, top, WIDTH, HEIGHT);
		Theme.draw(graphics, Theme.WELL, left + 6, top + 18, MAP_WIDTH - 6, HEIGHT - 24);
		graphics.enableScissor(left + 8, top + 20, left + MAP_WIDTH - 2, top + HEIGHT - 8);
		drawSky(graphics);
		drawSleepingStar(graphics);
		for (Star star : constellation.stars()) {
			for (String name : star.parents()) {
				Star parent = find(name);
				if (parent != null) {
					drawLink(graphics, parent, star);
				}
			}
		}
		constellation.stars().forEach(star -> drawStar(graphics, star));
		graphics.disableScissor();
	}

	private int mapX(Star star) {
		return left + star.x() - 4;
	}

	private int mapY(Star star) {
		return top + star.y() + 16;
	}

	/** Always the same sky, softly twinkling. */
	private void drawSky(GuiGraphicsExtractor graphics) {
		RandomSource random = RandomSource.createThreadLocalInstance(42);
		float time = Util.getMillis() / 1000F;
		for (int index = 0; index < 90; index++) {
			int x = left + 8 + random.nextInt(MAP_WIDTH - 10);
			int y = top + 20 + random.nextInt(HEIGHT - 28);
			float twinkle = 0.25F + 0.2F * Mth.sin(time * (0.5F + random.nextFloat()) + random.nextFloat() * 6);
			graphics.fill(x, y, x + 1, y + 1, ARGB.color(twinkle, random.nextInt(4) == 0 ? 0xF6D88A : 0xC9D3E0));
		}
	}

	/**
	 * The goal of the whole mod, always in sight: the player's own star, asleep behind the constellation.
	 * Its cracks light up star after star. Each tier wakes it a little more, up to the ignition.
	 */
	private void drawSleepingStar(GuiGraphicsExtractor graphics) {
		int x = starX() - STAR_SIZE / 2;
		int y = starY() - STAR_SIZE / 2;
		if (awake()) {
			// The same star as in the sky, in the colour it has right now.
			StarPicture.draw(graphics, StarPicture.look(livingStar()), LIVING_RADIUS, 0.95F, starX() - 92, starY() - 70, 184, 140);
			return;
		}
		Theme.draw(graphics, SLEEPING_STAR, x, y, STAR_SIZE, STAR_SIZE);
		float heartbeat = 0.5F + 0.5F * Mth.sin(Util.getMillis() / 1100F);
		float fire = (1 - (float) Math.pow(0.45, awakening())) * (0.8F + 0.2F * heartbeat);
		if (fire > 0) {
			graphics.blitSprite(GuiPipeline.TEXTURED, STAR_FIRE, x, y, STAR_SIZE, STAR_SIZE, fire);
		}
	}

	/** Whether the player has already lit a star, even if it is out now. */
	private boolean awake() {
		return constellations.stream().filter(tier -> tier.name().equals("ignition")).flatMap(tier -> tier.stars().stream()).filter(Star::goal).anyMatch(this::lit);
	}

	/** The goal in the middle of the map becomes the living star itself: no small mark on top of it. */
	private boolean living(Star star) {
		return star.goal() && lit(star) && awake() && Math.abs(mapX(star) - starX()) < 3 && Math.abs(mapY(star) - starY()) < 3;
	}

	/** The closest one, or the memory of a young one when none is in this world. */
	private StarView livingStar() {
		ClientStar nearest = minecraft.player == null ? null : ClientStars.nearest(minecraft.player.position());
		return nearest != null && nearest.view().phase().alight() ? nearest.view()
				: new StarView(BlockPos.ZERO, "", StarStage.PROTOSTAR, (float) StarBalance.BIRTH_MASS, (float) StarBalance.BIRTH_KELVIN, 1, StarPhase.BURNING, 0, 417, StarView.ALL_PYLONS, 0, false, 0);
	}

	private List<Component> explainLivingStar() {
		ClientStar nearest = minecraft.player == null ? null : ClientStars.nearest(minecraft.player.position());
		if (nearest == null || !nearest.view().phase().alight()) {
			return List.of(Component.translatable("screen.protostar.observatory.star.gone").withColor(Theme.TITLE & 0xFFFFFF), Component.translatable("screen.protostar.observatory.star.gone.hint").withColor(Theme.DIM & 0xFFFFFF));
		}
		return StarWords.describe(nearest.view());
	}

	private int starX() {
		return left + 6 + (MAP_WIDTH - 6) / 2;
	}

	private int starY() {
		return top + 18 + (HEIGHT - 24) / 2;
	}

	/** Tiers completed so far, with the part already done of the current ones. */
	private float awakening() {
		float sum = 0;
		for (Constellation tier : constellations.subList(0, TIERS)) {
			sum += tier.stars().isEmpty() ? 0 : (float) tier.stars().stream().filter(this::lit).count() / tier.stars().size();
		}
		return sum;
	}

	private boolean overSleepingStar(double mouseX, double mouseY) {
		return Mth.square(mouseX - starX()) + Mth.square(mouseY - starY()) < Mth.square(STAR_SIZE / 2.0);
	}

	private List<Component> explainSleepingStar() {
		return List.of(Component.translatable("screen.protostar.observatory.star").withColor(Theme.TITLE & 0xFFFFFF),
				Component.translatable("screen.protostar.observatory.star.awakening", Theme.percent(awakening() / TIERS)).withColor(0xFFA04A),
				Component.translatable("screen.protostar.observatory.star.hint").withColor(Theme.DIM & 0xFFFFFF),
				Component.translatable("screen.protostar.observatory.star.how").withColor(Theme.DIM & 0xFFFFFF));
	}

	private void drawLink(GuiGraphicsExtractor graphics, Star from, Star to) {
		boolean bright = lit(from) && lit(to);
		boolean open = lit(from) && state(to) == State.NEXT;
		float dx = mapX(to) - mapX(from);
		float dy = mapY(to) - mapY(from);
		int away = Math.round(LIVING_RADIUS) + LINK_GAP;
		int start = living(from) ? away : 0;
		int length = Math.round(Mth.sqrt(dx * dx + dy * dy)) - (living(to) ? away : 0);
		if (length <= start) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(mapX(from) + 0.5F, mapY(from) + 0.5F);
		graphics.pose().rotate((float) Mth.atan2(dy, dx));
		if (bright) {
			graphics.fill(start, -1, length, 1, 0x40D8A24A);
			graphics.fill(start, 0, length, 1, 0xFFD8A24A);
		} else {
			int shift = open ? (int) (Util.getMillis() / 120 % 6) : 0;
			for (int step = start + shift - 6; step < length; step += 6) {
				graphics.fill(Math.max(start, step), 0, Math.clamp(step + 3, start, length), 1, open ? 0xFF2BA9D1 : 0xFF5B7090);
			}
		}
		graphics.pose().popMatrix();
	}

	private void drawStar(GuiGraphicsExtractor graphics, Star star) {
		State state = state(star);
		boolean living = living(star);
		float scale = star.goal() ? 1.6F : 1;
		if (state == State.NEXT) {
			scale *= 1.1F + 0.12F * Mth.sin(Util.getMillis() / 250F);
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(mapX(star) + 0.5F, mapY(star) + 0.5F);
		if (star == selected) {
			float turn = Util.getMillis() / 900F;
			int around = living ? -Math.round(LIVING_RADIUS) - 7 : Math.round(-9 * Math.max(1, scale * 0.9F));
			for (int corner = 0; corner < 4; corner++) {
				graphics.pose().pushMatrix();
				graphics.pose().rotate(turn + corner * Mth.HALF_PI);
				graphics.fill(-3, around, 3, around + 1, 0xFFF6D88A);
				graphics.pose().popMatrix();
			}
		}
		if (!living) {
			graphics.pose().scale(scale, scale);
			graphics.pose().translate(-6.5F, -6.5F);
			Theme.draw(graphics, state == State.LIT ? STAR_LIT : state == State.NEXT ? STAR_NEXT : STAR_OFF, 0, 0, 13, 13);
		}
		graphics.pose().popMatrix();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		drawAphelia(graphics);
		super.extractRenderState(graphics);
		long done = constellation.stars().stream().filter(this::lit).count();
		int total = constellation.stars().size();
		graphics.text(font, Component.translatable("screen.protostar.observatory." + constellation.name()), left + 20, top + 7, Theme.TITLE, false);
		arrow(graphics, "‹", left + 9, tier() > 0);
		arrow(graphics, "›", left + MAP_WIDTH - 8, tier() < constellations.size() - 1);
		Component count = Component.translatable("screen.protostar.observatory.progress", done, total);
		graphics.text(font, count, left + WIDTH - 9 - font.width(count), top + 7, done == total ? Theme.TITLE : Theme.DIM, false);
		if (selected != null) {
			drawDetail(graphics, selected, done == total);
		}
		Star hovered = starAt(graphics.mouseX(), graphics.mouseY());
		if (hovered != null && !living(hovered)) {
			graphics.setTooltipForNextFrame(hovered.title(), graphics.mouseX(), graphics.mouseY());
		} else if (overSleepingStar(graphics.mouseX(), graphics.mouseY())) {
			graphics.setTooltipForNextFrame(font, awake() ? explainLivingStar() : explainSleepingStar(), Optional.empty(), graphics.mouseX(), graphics.mouseY());
		}
	}

	/** Under the map, once the first hole of this world is born. */
	private void drawAphelia(GuiGraphicsExtractor graphics) {
		Component way = minecraft.level == null || minecraft.player == null ? null : ApheliaSky.way(minecraft.level, minecraft.player.position());
		if (way != null) {
			graphics.text(font, way, width / 2 - font.width(way) / 2, Math.min(height - 11, top + HEIGHT + 5), 0xFFE9E4FF, true);
		}
	}

	private void arrow(GuiGraphicsExtractor graphics, String symbol, int x, boolean active) {
		boolean hovered = active && Math.abs(graphics.mouseX() - x - 2) < 7 && Math.abs(graphics.mouseY() - top - 11) < 7;
		graphics.text(font, symbol, x, top + 7, !active ? Theme.LINE : hovered ? 0xFFFFF7DC : Theme.ENERGY, false);
	}

	private void drawDetail(GuiGraphicsExtractor graphics, Star star, boolean complete) {
		int x = left + DETAIL_X;
		int y = top + 20;
		State state = state(star);
		MutableComponent label = switch (state) {
			case LIT -> Component.translatable("screen.protostar.observatory.lit");
			case NEXT -> Component.translatable("screen.protostar.observatory.next");
			case FAR -> Component.translatable("screen.protostar.observatory.far", star.parents().isEmpty() ? goalTitle(tier() - 1) : star.parents().stream().map(this::find)
					.filter(parent -> parent != null && !lit(parent)).map(parent -> parent.title().getString()).collect(Collectors.joining(", ")));
		};
		y = paragraph(graphics, label, x, y, state == State.LIT ? Theme.TITLE : state == State.NEXT ? Theme.ENERGY : Theme.DIM) + 2;
		y = paragraph(graphics, star.title(), x, y, 0xFFFFF7DC) + 3;
		y = paragraph(graphics, complete && star.goal() ? Component.translatable("screen.protostar.observatory.complete." + constellation.name()) : star.description(), x, y, Theme.TEXT) + 4;
		if (star.recipe() != null) {
			drawRecipe(graphics, star.recipe(), x, Math.max(y, top + HEIGHT - 8 - star.recipe().rows().size() * 17));
		} else if (star.blueprint() != null) {
			drawBlueprint(graphics, star.blueprint(), y);
		}
	}

	/** The plan turns by itself. A click opens it for real. */
	private void drawBlueprint(GuiGraphicsExtractor graphics, Blueprint blueprint, int y) {
		blueprintTop = Math.max(y, top + HEIGHT - 8 - DETAIL_WIDTH);
		int height = top + HEIGHT - 8 - blueprintTop;
		boolean hovered = overBlueprint(graphics.mouseX(), graphics.mouseY());
		Theme.draw(graphics, Theme.WELL, left + DETAIL_X, blueprintTop, DETAIL_WIDTH, height);
		BlueprintPicture.draw(graphics, blueprint, 35 + Util.getMillis() / 60F % 360, 28, BlueprintPicture.ALL_LAYERS, left + DETAIL_X + 2, blueprintTop + 2, DETAIL_WIDTH - 4, height - 4);
		if (hovered) {
			graphics.outline(left + DETAIL_X, blueprintTop, DETAIL_WIDTH, height, 0xFFFFF7DC);
			graphics.setTooltipForNextFrame(Component.translatable("screen.protostar.observatory.blueprint"), graphics.mouseX(), graphics.mouseY());
		}
	}

	private boolean overBlueprint(double mouseX, double mouseY) {
		return selected != null && selected.recipe() == null && selected.blueprint() != null && mouseX >= left + DETAIL_X && mouseX < left + DETAIL_X + DETAIL_WIDTH && mouseY >= blueprintTop && mouseY < top + HEIGHT - 8;
	}

	private String goalTitle(int tier) {
		return constellations.get(tier).stars().stream().filter(Star::goal).map(star -> star.title().getString()).collect(Collectors.joining(", "));
	}

	private int paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
		for (var line : font.split(text, DETAIL_WIDTH)) {
			graphics.text(font, line, x, y, color, false);
			y += 9;
		}
		return y;
	}

	private void drawRecipe(GuiGraphicsExtractor graphics, Constellation.Recipe recipe, int x, int y) {
		if (recipe.laps() > 0) {
			graphics.text(font, Component.translatable("screen.protostar.observatory.forge", recipe.laps()), x, y - 11, Theme.MAGNETISM, false);
		}
		List<List<ItemStack>> rows = recipe.rows();
		for (int row = 0; row < rows.size(); row++) {
			for (int column = 0; column < rows.get(row).size(); column++) {
				int cellX = x + column * 17;
				int cellY = y + row * 17;
				graphics.fill(cellX, cellY, cellX + 16, cellY + 16, 0xFF1D2540);
				ingredient(graphics, rows.get(row).get(column), cellX, cellY);
				if (rows.get(row).get(column).getCount() > 1) {
					graphics.itemDecorations(font, rows.get(row).get(column), cellX, cellY);
				}
			}
		}
		int resultX = x + DETAIL_WIDTH - 20;
		int resultY = y + rows.size() * 17 / 2 - 9;
		Theme.draw(graphics, Theme.SLOT_OUTPUT, resultX, resultY, 18, 18);
		ingredient(graphics, recipe.result(), resultX + 1, resultY + 1);
		graphics.itemDecorations(font, recipe.result(), resultX + 1, resultY + 1);
		graphics.text(font, "→", x + 54, resultY + 5, Theme.DIM, false);
	}

	private void ingredient(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) {
			return;
		}
		graphics.item(stack, x, y);
		if (graphics.mouseX() >= x && graphics.mouseX() < x + 16 && graphics.mouseY() >= y && graphics.mouseY() < y + 16) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
		}
	}

	// ---- Controls

	private @Nullable Star starAt(double mouseX, double mouseY) {
		return constellation.stars().stream().filter(star -> Math.abs(mapX(star) - mouseX) <= 8 && Math.abs(mapY(star) - mouseY) <= 8).findFirst().orElse(null);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (Math.abs(event.y() - top - 11) < 7) {
			if (Math.abs(event.x() - left - 11) < 7) {
				turnTo(tier() - 1);
				return true;
			}
			if (Math.abs(event.x() - left - MAP_WIDTH + 6) < 7) {
				turnTo(tier() + 1);
				return true;
			}
		}
		if (overBlueprint(event.x(), event.y())) {
			minecraft.gui.setScreen(new BlueprintScreen(this, selected.blueprint()));
			return true;
		}
		Star star = starAt(event.x(), event.y());
		if (star != null) {
			selected = star;
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.OBSERVATORY, lit(star) ? 1.2F : 0.9F, 0.6F));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyInventory.matches(event) || ProtostarClient.OBSERVATORY_KEY.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
