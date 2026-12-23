package fr.vyral.protostar.client.screen;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A shield adds a row of hearts, which pushes the armour onto the name of the held item. The words then go up by one row. */
public final class RaisedWords {
	private static final int ROW = 10;

	private RaisedWords() {
	}

	public static void initialize() {
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, Raised::new);
		HudElementRegistry.replaceElement(VanillaHudElements.OVERLAY_MESSAGE, Raised::new);
	}

	private static boolean needed() {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && client.gameMode != null && client.gameMode.canHurtPlayer() && client.player.getAbsorptionAmount() > 0 && client.player.getArmorValue() > 0;
	}

	private record Raised(HudElement words) implements HudElement {
		@Override
		public void update(DeltaTracker deltaTracker) {
			words.update(deltaTracker);
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor graphics) {
			if (!needed()) {
				words.extractRenderState(graphics);
				return;
			}
			graphics.pose().pushMatrix();
			graphics.pose().translate(0, -ROW);
			words.extractRenderState(graphics);
			graphics.pose().popMatrix();
		}
	}
}
