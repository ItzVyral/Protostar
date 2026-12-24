package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.client.star.StarComfort;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.Experiment;
import fr.vyral.protostar.dome.FightView;
import fr.vyral.protostar.dome.HelmItem;
import fr.vyral.protostar.dome.Laboratory;
import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.hole.Precession;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

/**
 * What somebody needs to know during a fight, and nothing more: how well it is held, what it is about to do and how to answer, and
 * where it is. The small map turns with the eyes: what is at its top is what one looks at.
 */
public final class FightOverlay {
	private static final int WIDTH = 182;
	private static final int TOP = 8;
	private static final int MAP = 30;
	private static final int CALM = 0xFF4DE1FF;
	private static final int AMBER = 0xFFFFA04A;
	private static final int RED = 0xFFFF4B3A;
	private static final int WELL = 0xB0090C18;

	private record Line(Component text, float left, int color) {
	}

	private FightOverlay() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level == null || player.isSpectator()) {
			return;
		}
		ClientFights.ClientFight fight = ClientFights.around(player.position());
		if (fight == null) {
			return;
		}
		float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		FightView view = fight.view();
		Font font = client.font;
		int middle = graphics.guiWidth() / 2;
		int y = TOP;
		if (view.fighting()) {
			y = grip(graphics, font, view, fight.grip(partialTick), middle, y);
		} else if (view.leaning()) {
			y = quasar(graphics, font, view, middle, y);
		} else if (view.squeezing()) {
			y = squeeze(graphics, font, view, middle, y);
		}
		for (Line line : lines(view)) {
			y = line(graphics, font, line, middle, y);
		}
		map(graphics, font, view, fight, player, partialTick);
	}

	private static Component towards(int side) {
		return Component.translatable("towards.protostar." + Math.floorMod(side, DomeShape.SIDES));
	}

	private static int seconds(int ticks) {
		return Math.max(0, (ticks + 19) / 20);
	}

	private static int colorOf(float grip) {
		return grip > 0.5F ? ARGB.linearLerp((grip - 0.5F) * 2, 0xFF9AD0FF, CALM) : grip > 0.25F ? ARGB.linearLerp((grip - 0.25F) * 4, AMBER, 0xFF9AD0FF) : ARGB.linearLerp(grip * 4, RED, AMBER);
	}

	/** The bar, the name of its temper, and the three locks. */
	private static int grip(GuiGraphicsExtractor graphics, Font font, FightView view, float grip, int middle, int y) {
		int left = middle - WIDTH / 2;
		Component name = Component.translatable("overlay.protostar.fight.name", Component.translatable("temper.protostar." + view.mood().id()));
		graphics.text(font, name, left, y, Theme.TITLE, true);
		for (int lock = 0; lock < HoleFight.WAVES; lock++) {
			int x = left + WIDTH - 9 * (HoleFight.WAVES - lock) + 1;
			boolean closed = lock < view.wave() || view.step() == HoleFight.Stage.WON;
			graphics.fill(x, y, x + 7, y + 7, 0xFFD8A24A);
			graphics.fill(x + 1, y + 1, x + 6, y + 6, closed ? CALM : lock == view.wave() && view.step() == HoleFight.Stage.LOCK ? ARGB.color(StarComfort.flashing(0.6F, 0.5F + 0.5F * Mth.sin(Util.getMillis() / 160F)), CALM) : 0xFF12182B);
		}
		y += 11;
		graphics.fill(left - 1, y - 1, left + WIDTH + 1, y + 8, 0xFF3B4A66);
		graphics.fill(left, y, left + WIDTH, y + 7, 0xFF090C18);
		int filled = Math.round(WIDTH * Math.clamp(grip, 0F, 1F));
		int color = colorOf(grip);
		graphics.fill(left, y, left + filled, y + 7, color);
		graphics.fill(left, y, left + filled, y + 2, ARGB.linearLerp(0.45F, color, 0xFFFFFFFF));
		for (int mark = 1; mark < 4; mark++) {
			graphics.fill(left + WIDTH * mark / 4, y, left + WIDTH * mark / 4 + 1, y + 7, 0x80090C18);
		}
		if (view.locking() > 0) {
			int half = WIDTH * view.locking() / 510;
			graphics.fill(middle - half, y + 9, middle + half, y + 11, 0xFFFFF7DC);
		}
		return y + 14;
	}

	/** What its jet has cut so far. */
	private static int quasar(GuiGraphicsExtractor graphics, Font font, FightView view, int middle, int y) {
		int left = middle - WIDTH / 2;
		graphics.text(font, Component.translatable("overlay.protostar.quasar"), left, y, Theme.TITLE, true);
		for (int rib = 0; rib < Precession.MOST_CUT; rib++) {
			int x = left + WIDTH - 9 * (Precession.MOST_CUT - rib) + 1;
			graphics.fill(x, y, x + 7, y + 7, 0xFFD8A24A);
			graphics.fill(x + 1, y + 1, x + 6, y + 6, rib < view.caught() ? RED : CALM);
		}
		return y + 12;
	}

	private static int squeeze(GuiGraphicsExtractor graphics, Font font, FightView view, int middle, int y) {
		int left = middle - WIDTH / 2;
		graphics.text(font, Component.translatable("overlay.protostar.squeeze"), left, y, Theme.TITLE, true);
		for (int bulge = 0; bulge < Experiment.BULGES; bulge++) {
			int x = left + WIDTH - 9 * (Experiment.BULGES - bulge) + 1;
			graphics.fill(x, y, x + 7, y + 7, 0xFFD8A24A);
			graphics.fill(x + 1, y + 1, x + 6, y + 6, bulge < view.caught() ? CALM : 0xFF12182B);
		}
		return y + 12;
	}

	/** What is going on and what to do about it, the most urgent first. */
	private static List<Line> lines(FightView view) {
		List<Line> lines = new ArrayList<>();
		if (view.leaning()) {
			if (view.frozen()) {
				lines.add(new Line(Component.translatable("overlay.protostar.quasar.fades"), 0, Theme.TEXT));
			} else if (view.clock() > 0 && view.bulge() >= 0) {
				int left = Math.max(0, Precession.WARNING - view.clock());
				lines.add(new Line(left > 0 ? Component.translatable("overlay.protostar.quasar.licks", towards(view.bulge()), seconds(left)) : Component.translatable("overlay.protostar.quasar.cuts", towards(view.bulge())), (float) left / Precession.WARNING, RED));
			} else if (view.bulge() >= 0) {
				lines.add(new Line(Component.translatable("overlay.protostar.quasar.leans", towards(view.bulge())), 0, AMBER));
			}
			return lines;
		}
		if (view.lastChance()) {
			lines.add(new Line(Component.translatable("overlay.protostar.quasar.last"), view.locking() / 255F, CALM));
			view.threats().forEach(threat -> lines.add(new Line(Component.translatable("overlay.protostar.fight.wave", seconds(threat.kind().warning() - threat.age())), 1 - (float) threat.age() / threat.kind().warning(), RED)));
			return lines;
		}
		if (view.frozen()) {
			lines.add(new Line(Component.translatable("overlay.protostar.fight.waits"), 0, Theme.TEXT));
			return lines;
		}
		if (view.jolting()) {
			int left = 600 - view.clock();
			lines.add(new Line(left > 0 ? Component.translatable("overlay.protostar.jolt", towards(view.bulge()), seconds(left)) : Component.translatable("overlay.protostar.fight.drift_now", towards(view.bulge())), Math.max(0, left / 600F), left > 0 ? AMBER : RED));
			return lines;
		}
		if (!view.fighting()) {
			if (view.bulge() >= 0) {
				lines.add(new Line(Component.translatable("overlay.protostar.bulge", towards(view.bulge())), 1 - (float) view.clock() / Experiment.BULGE_TICKS, AMBER));
			}
			return lines;
		}
		for (FightView.Threat threat : view.threats()) {
			int left = threat.kind().warning() - threat.age();
			float part = (float) left / threat.kind().warning();
			switch (threat.kind()) {
				case DRIFT -> lines.add(left > 0 ? new Line(Component.translatable("overlay.protostar.fight.drift", towards(threat.side()), seconds(left)), part, AMBER) : new Line(Component.translatable("overlay.protostar.fight.drift_now", towards(threat.side())), 0, RED));
				case HUNGER -> lines.add(new Line(Component.translatable("overlay.protostar.fight.hunger", threat.wanted()), left > 0 ? part : (float) (threat.kind().warning() + threat.kind().lasting() - threat.age()) / threat.kind().lasting(), left > 0 ? AMBER : RED));
				case SLAG -> lines.add(new Line(Component.translatable("overlay.protostar.fight.slag", towards(threat.side()), seconds(left)), part, AMBER));
				case WAVE -> lines.add(new Line(Component.translatable("overlay.protostar.fight.wave", seconds(left)), part, RED));
			}
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if ((view.slag() >> side & 1) != 0) {
				boolean blind = (view.blind() >> side & 1) != 0;
				lines.add(new Line(Component.translatable(blind ? "overlay.protostar.fight.blind" : "overlay.protostar.fight.dirty", towards(side)), 0, blind ? RED : AMBER));
			}
		}
		if (view.step() == HoleFight.Stage.LOCK) {
			lines.add(new Line(Component.translatable("overlay.protostar.fight.lock"), 1 - view.clock() / 160F, CALM));
		}
		return lines;
	}

	private static int line(GuiGraphicsExtractor graphics, Font font, Line line, int middle, int y) {
		int wide = font.width(line.text);
		graphics.fill(middle - wide / 2 - 5, y, middle + wide / 2 + 5, y + 13, WELL);
		graphics.fill(middle - wide / 2 - 5, y, middle - wide / 2 - 3, y + 13, line.color);
		graphics.text(font, line.text, middle - wide / 2, y + 2, 0xFFF3E6C8, false);
		int left = Math.round((wide + 6) * Math.clamp(line.left, 0F, 1F));
		graphics.fill(middle - wide / 2 - 3, y + 12, middle - wide / 2 - 3 + left, y + 13, line.color);
		return y + 15;
	}

	/** The hall seen from above, turned with the eyes. */
	private static void map(GuiGraphicsExtractor graphics, Font font, FightView view, ClientFights.ClientFight fight, LocalPlayer player, float partialTick) {
		int x = graphics.guiWidth() - MAP - 14;
		int y = MAP + 16;
		disc(graphics, x, y, MAP + 3, WELL);
		boolean reaches = HelmItem.reaches(view.anchor(), player.position());
		int aimed = HelmItem.side(view.anchor(), player);
		// What the helm sees is always at the top.
		double turn = Math.toRadians(player.getViewYRot(partialTick) + 180);
		boolean held = HelmItem.isUsedBy(player) && reaches && !HelmItem.isRaised(player);
		for (int side = 0; side < DomeShape.SIDES; side++) {
			double angle = DomeShape.angle(side) - turn;
			int px = x + (int) Math.round(Math.sin(angle) * MAP);
			int py = y - (int) Math.round(Math.cos(angle) * MAP);
			boolean burnt = (view.burnt() >> side & 1) != 0;
			boolean slag = (view.slag() >> side & 1) != 0;
			float heat = view.heat(side);
			int color = burnt || slag ? 0xFF6E1F2E : ARGB.linearLerp(Math.min(1, heat * 1.3F), CALM, 0xFFFF6A3D);
			int size = side == aimed && reaches ? 4 : 3;
			graphics.fill(px - size, py - size, px + size, py + size, side == aimed && reaches ? held ? 0xFFFFF7DC : 0xFFD8A24A : 0xFF3B4A66);
			graphics.fill(px - size + 1, py - size + 1, px + size - 1, py + size - 1, color);
			if (threatened(view, side)) {
				float beat = StarComfort.flashing(0.8F, 0.5F + 0.5F * Mth.sin(Util.getMillis() / 110F));
				arrow(graphics, x, y, angle, ARGB.color(beat, RED));
			}
		}
		if (view.fighting()) {
			ring(graphics, x, y, (int) (MAP * HoleFight.CENTRED), 0xFF3B4A66);
			Vec3 slid = fight.slid(partialTick).scale(1 / Laboratory.SLIDE);
			double angle = DomeShape.angleOf(slid.x, slid.z) - turn;
			double away = Math.min(1, slid.horizontalDistance()) * (MAP - 5);
			int px = x + (int) Math.round(Math.sin(angle) * away);
			int py = y - (int) Math.round(Math.cos(angle) * away);
			disc(graphics, px, py, 5, 0xFFFF9A4A);
			disc(graphics, px, py, 3, 0xFF000000);
		}
		if (view.leaning()) {
			// The crown, where a rib is cut, and the jet that passes through it.
			ring(graphics, x, y, (int) (MAP * Precession.LICKS / FightView.WIDEST), 0xFF3B4A66);
			ring(graphics, x, y, (int) (MAP * Precession.CUTS / FightView.WIDEST), 0xFF8E2A2E);
			Vec3 lean = fight.slid(partialTick).scale(1 / Laboratory.SLIDE);
			double angle = DomeShape.angleOf(lean.x, lean.z) - turn;
			double away = Math.min(1, lean.horizontalDistance()) * MAP;
			int px = x + (int) Math.round(Math.sin(angle) * away);
			int py = y - (int) Math.round(Math.cos(angle) * away);
			disc(graphics, px, py, 4, 0xFF8FC7FF);
			disc(graphics, px, py, 2, 0xFFF1ECFF);
		}
		String key = !reaches ? "overlay.protostar.helm.far" : !HelmItem.isUsedBy(player) ? "overlay.protostar.helm.take" : HelmItem.isRaised(player) ? "overlay.protostar.helm.raised" : "overlay.protostar.helm.pushes";
		Component hint = Component.translatable(key);
		graphics.text(font, hint, Math.min(x - font.width(hint) / 2, graphics.guiWidth() - font.width(hint) - 4), y + MAP + 8, reaches ? Theme.TEXT : AMBER, true);
	}

	private static boolean threatened(FightView view, int side) {
		return view.bulge() == side && (!view.leaning() || view.clock() > 0) || view.threats().stream().anyMatch(threat -> threat.kind() == HoleFight.Kind.DRIFT && threat.side() == side);
	}

	/** From the middle towards a rib. */
	private static void arrow(GuiGraphicsExtractor graphics, int x, int y, double angle, int color) {
		for (int row = -MAP; row <= MAP; row++) {
			for (int column = -MAP; column <= MAP; column++) {
				double along = column * Math.sin(angle) - row * Math.cos(angle);
				double beside = Math.abs(column * Math.cos(angle) + row * Math.sin(angle));
				if (along > 11 && along < MAP - 12 && beside < 1.1 || along >= MAP - 12 && along < MAP - 4 && beside < (MAP - 4 - along) * 0.75) {
					graphics.fill(x + column, y + row, x + column + 1, y + row + 1, color);
				}
			}
		}
	}

	private static void disc(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
		for (int row = -radius; row <= radius; row++) {
			int half = (int) Math.round(Math.sqrt(radius * radius - row * row));
			graphics.fill(x - half, y + row, x + half + 1, y + row + 1, color);
		}
	}

	private static void ring(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
		for (int dot = 0; dot < 28; dot++) {
			double angle = Mth.TWO_PI * dot / 28;
			int px = x + (int) Math.round(Math.sin(angle) * radius);
			int py = y - (int) Math.round(Math.cos(angle) * radius);
			graphics.fill(px, py, px + 1, py + 1, color);
		}
	}
}
