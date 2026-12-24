package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.FightView;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * The music of a fight. It never follows a clock, but the danger: a pulse as soon as the giant is squeezed, the bass when the hole
 * slides, the strings when the grip is half gone, the bells when it is nearly lost, the choir with each lock. Nobody breathes while the
 * alarm rings. Then one of two ends. Every change falls on a bar.
 */
public final class FightMusic {
	private static final String PIECE = "fight";
	private static final int VANILLA_CHECK = 100;
	private static final int PATIENCE = 20;
	private static final String[] LAYERS = {"bass", "strings", "bells", "choir"};

	private enum Part {
		NONE, LOOP, HELD, ENDING
	}

	private static @Nullable Score score;
	private static @Nullable ProtostarMusic playing;
	private static @Nullable BlockPos anchor;
	private static Part part = Part.NONE;
	private static final Map<String, Float> LEVELS = new HashMap<>();
	private static int clock;
	private static int undecided;
	private static boolean unreadable;

	private FightMusic() {
	}

	public static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(FightMusic::tick);
	}

	public static boolean isPlaying() {
		return playing != null;
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || !ProtostarConfig.get().starMusic()) {
			stop(client.level == null);
			return;
		}
		if (client.isPaused()) {
			return;
		}
		if (playing != null && !client.getSoundManager().isActive(playing) && playing.stream().isHeard()) {
			// Its last echo has died, or the sounds were loaded again.
			playing.end();
			playing = null;
			part = Part.NONE;
		}
		ClientFights.ClientFight fight = ClientFights.around(client.player.position());
		if (fight != null && (fight.view().fighting() || fight.view().squeezing())) {
			anchor = fight.view().anchor();
			follow(client, fight);
		} else if (part == Part.LOOP || part == Part.HELD) {
			end();
		}
		if (playing != null && ++clock % VANILLA_CHECK == 0) {
			client.getMusicManager().stopPlaying();
		}
	}

	private static void follow(Minecraft client, ClientFights.ClientFight fight) {
		FightView view = fight.view();
		ClientStar star = ClientStars.at(view.anchor());
		boolean alarm = star != null && star.view().phase() == StarPhase.ALARM;
		if (playing == null || part == Part.ENDING) {
			stop(false);
			start(client);
		}
		if (playing == null) {
			return;
		}
		if (alarm && part == Part.LOOP) {
			part = Part.HELD;
			playing.stream().order(synth -> synth.queue("break", true));
			playing.stream().order(synth -> synth.queueAfter("held"));
		} else if (!alarm && part == Part.HELD) {
			part = Part.LOOP;
			playing.stream().order(synth -> synth.queue("loop", true));
		}
		if (part == Part.LOOP) {
			float grip = view.fighting() ? view.grip() : 1;
			boolean moves = view.fighting() && (Math.hypot(view.x(), view.z()) > 0.35 || !view.threats().isEmpty());
			layer("bass", moves ? 1 : 0);
			layer("strings", grip < 0.5F ? 1 : 0);
			layer("bells", grip < 0.25F ? 1 : 0);
			layer("choir", view.fighting() ? Math.min(1, view.wave() * 0.5F) : 0);
		}
	}

	private static void layer(String name, float level) {
		if (playing != null && LEVELS.getOrDefault(name, -1F) != level) {
			LEVELS.put(name, level);
			playing.stream().order(synth -> synth.layer(name, level));
		}
	}

	private static void start(Minecraft client) {
		if (unreadable) {
			return;
		}
		try {
			if (score == null) {
				score = ProtostarMusic.load(client.getResourceManager(), PIECE);
			}
		} catch (IOException | RuntimeException wrong) {
			unreadable = true;
			Protostar.LOGGER.error("The music of the fight cannot be read", wrong);
			return;
		}
		client.getMusicManager().stopPlaying();
		LEVELS.clear();
		part = Part.LOOP;
		playing = new ProtostarMusic(score, synth -> {
			synth.layer("pulse", 1);
			for (String layer : LAYERS) {
				synth.layer(layer, 0);
			}
			synth.start("loop", 0);
		});
		client.getSoundManager().play(playing);
	}

	/** For the tests: what is heard, and which layers. */
	public static String heard() {
		StringBuilder heard = new StringBuilder(playing == null ? "nothing" : part.name().toLowerCase(Locale.ROOT));
		for (String layer : LAYERS) {
			heard.append(part == Part.LOOP && LEVELS.getOrDefault(layer, 0F) > 0 ? " " + layer : "");
		}
		return heard.toString();
	}

	/** The fight is over: the star says how, sometimes a moment later. */
	private static void end() {
		ClientStar star = anchor == null ? null : ClientStars.at(anchor);
		StarPhase phase = star == null ? null : star.view().phase();
		boolean won = phase == StarPhase.BURNING && star.view().stage() == StarStage.BLACK_HOLE;
		boolean lost = phase == StarPhase.COLLAPSING || phase == StarPhase.DEVOURING;
		if (playing != null && !won && !lost && phase != StarPhase.TURNING && ++undecided < PATIENCE) {
			return;
		}
		undecided = 0;
		if (playing == null || !won && !lost) {
			// The draw: nothing at all may be heard but the giant that dies.
			stop(false);
			return;
		}
		part = Part.ENDING;
		playing.stream().order(synth -> {
			synth.layer("pulse", 1);
			synth.layer("choir", 1);
			synth.queue(won ? "won" : "lost", true);
			synth.finish();
		});
	}

	private static void stop(boolean atOnce) {
		if (playing != null) {
			if (atOnce) {
				playing.end();
			} else {
				playing.fade();
			}
			playing = null;
		}
		part = Part.NONE;
	}
}
