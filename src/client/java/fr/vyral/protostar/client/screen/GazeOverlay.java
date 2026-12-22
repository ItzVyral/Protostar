package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.gadget.StellarSuit;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.star.Eruption;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;

/** What the helmet whispers: how its star is doing, from the other end of the world, and when it is about to burst out. */
public final class GazeOverlay {
	private static final int X = 8;
	private static final int Y = 8;

	private GazeOverlay() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || client.player.isSpectator() || client.gui.screen() != null || !StellarSuit.has(client.player, SuitModule.GAZE)) {
			return;
		}
		StarLink link = StarLink.of(client.player.getItemBySlot(EquipmentSlot.HEAD));
		ClientStar star = link == null || link.anchor().dimension() != client.level.dimension() ? null : ClientStars.at(link.anchor().pos());
		if (star == null || !star.view().phase().alight()) {
			return;
		}
		StarView view = star.view();
		Font font = client.font;
		Component name = StarWords.name(view);
		StarView.Motion motion = view.motion();
		long left = motion.eruption() < 0 ? -1 : motion.eruption() + Eruption.WARNING - client.level.getGameTime();
		Component eruption = motion.eruption() < 0 ? null : left > 0
				? Component.translatable("overlay.protostar.gaze.eruption", (left + 19) / 20, Component.translatable("direction.protostar." + motion.direction())) : Component.translatable("status.protostar.erupting");
		int width = Math.max(110, Math.max(font.width(name), eruption == null ? 0 : font.width(eruption)) + 4);
		int height = eruption == null ? 38 : 49;
		graphics.fill(X - 4, Y - 4, X + width, Y + height - 4, 0xA0141A2E);
		graphics.fill(X - 4, Y - 4, X - 3, Y + height - 4, 0xFF4FE0A8);
		graphics.text(font, name, X, Y, Theme.TITLE, false);
		StatusOverlay.gauges(graphics, view, X, Y + 11);
		if (eruption != null) {
			graphics.text(font, eruption, X, Y + 35, 0xFF9AD0FF, false);
		}
	}
}
