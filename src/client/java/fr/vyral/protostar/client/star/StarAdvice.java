package fr.vyral.protostar.client.star;

import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import net.minecraft.network.chat.Component;

/** The one thing to do for a star in alarm: what is wrong with it, never a list to try. */
public final class StarAdvice {
	/** The time to read, to walk to the anchor and to click, in ticks. */
	private static final int REACTION = 40;
	/** From this notch on, the squeeze costs more than most bases can give. */
	private static final int HARD_SQUEEZE = 3;

	private static final int FAST = 2;

	private StarAdvice() {
	}

	/** @param left in seconds, before the end */
	public static Component of(StarView star, int left) {
		return Component.translatable("message.protostar.star_alarm." + cause(star, left));
	}

	private static String cause(StarView star, int left) {
		ClientFights.ClientFight fight = ClientFights.at(star.anchor());
		if (fight != null && fight.view().fighting()) {
			return "helm";
		}
		if (fight != null && fight.view().lastChance()) {
			return "loose";
		}
		int ticks = left * 20;
		// It started from nothing: if it has some again, the player has already found an answer. Still, it must be quick enough.
		if (star.stability() > 0.02F && StarBalance.rescueTicks(star.stability(), star.squeeze()) <= ticks) {
			return "hold";
		}
		if (StarBalance.rescueTicks(star.stability(), 0) + REACTION > ticks) {
			return "purge";
		}
		if (star.stability() > 0.02F) {
			return "squeeze";
		}
		if (star.pylons() != StarView.ALL_PYLONS) {
			return "ring";
		}
		if (star.squeeze() >= HARD_SQUEEZE) {
			return "squeeze";
		}
		// The beams of a fast pulsar shake it more than anything else.
		return star.stage() == StarStage.PULSAR && star.motion().spin() >= FAST ? "valve" : star.stage() == StarStage.BLUE_GIANT ? "giant" : star.stage() == StarStage.BLACK_HOLE ? "hole" : "energy";
	}
}
