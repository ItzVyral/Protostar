package fr.vyral.protostar.client.lens;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.star.StarPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** The dark that closes for a moment on somebody who goes through a hole or a gate, and opens on the other side. */
public final class Iris {
	/** In milliseconds. The one of a hole lasts longer: one should wonder. */
	private static final float CLOSING = 90;
	private static final float OPENING_GATE = 420;
	private static final float OPENING_HOLE = 1_100;
	private static final int ROW = 2;

	private static long since = Long.MIN_VALUE / 2;
	private static boolean hole;

	private Iris() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Iris.TYPE, (payload, context) -> {
			since = Util.getMillis();
			hole = payload.hole();
		});
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Protostar.id("iris"), Iris::draw);
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		float age = Util.getMillis() - since;
		float opening = hole ? OPENING_HOLE : OPENING_GATE;
		if (age < 0 || age > CLOSING + opening || Minecraft.getInstance().level == null) {
			return;
		}
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float open = age < CLOSING ? 1 - age / CLOSING : (float) Math.pow((age - CLOSING) / opening, 1.6);
		double radius = open * Math.sqrt(width * width + height * height) / 2;
		for (int y = 0; y < height; y += ROW) {
			double high = y + ROW / 2.0 - height / 2.0;
			int half = Math.abs(high) >= radius ? 0 : (int) Math.sqrt(radius * radius - high * high);
			graphics.fill(0, y, width / 2 - half, y + ROW, 0xFF05060C);
			graphics.fill(width / 2 + half, y, width, y + ROW, 0xFF05060C);
		}
	}
}
