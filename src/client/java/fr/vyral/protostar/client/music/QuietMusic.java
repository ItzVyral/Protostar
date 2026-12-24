package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Two pieces that never insist: a piano alone, now and then, under one's own star, and almost nothing at all close to a black hole.
 * They wait for a long while of peace, and leave as soon as something happens.
 */
public final class QuietMusic {
	private static final double UNDER = 110;
	/** Of peace before the first one, then between two of them, in ticks. */
	private static final int FIRST = 3 * 60 * 20;
	private static final int LEAST_WAIT = 12 * 60 * 20;
	private static final int MORE_WAIT = 8 * 60 * 20;
	private static final int VANILLA_CHECK = 100;

	private static final Map<String, Score> SCORES = new HashMap<>();
	private static @Nullable ProtostarMusic playing;
	private static String piece = "";
	private static int wait = FIRST;
	private static int clock;

	private QuietMusic() {
	}

	public static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(QuietMusic::tick);
	}

	/** The piece of this place, or null when there is no peace here. */
	private static @Nullable String wanted(Minecraft client) {
		if (Overture.isPlaying() || FightMusic.isPlaying() || QuasarMusic.isWanted()) {
			return null;
		}
		ClientStar star = ClientStars.nearest(client.player.position());
		if (star == null || star.view().asleep() || star.view().phase() != StarPhase.BURNING || !star.view().centre().closerThan(client.player.position(), UNDER) || star.view().motion().eruption() >= 0) {
			return null;
		}
		return star.view().stage() == StarStage.BLACK_HOLE ? "hole" : "theme";
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || !ProtostarConfig.get().starMusic()) {
			stop();
			return;
		}
		if (client.isPaused()) {
			return;
		}
		String wanted = wanted(client);
		if (playing != null) {
			if (!client.getSoundManager().isActive(playing) && playing.stream().isHeard()) {
				playing.end();
				playing = null;
			} else if (!piece.equals(wanted)) {
				stop();
			} else if (++clock % VANILLA_CHECK == 0) {
				client.getMusicManager().stopPlaying();
			}
			return;
		}
		if (wanted == null) {
			wait = Math.max(wait, FIRST / 3);
			return;
		}
		if (--wait <= 0) {
			wait = LEAST_WAIT + client.level.getRandom().nextInt(MORE_WAIT);
			start(client, wanted);
		}
	}

	private static void start(Minecraft client, String name) {
		try {
			Score score = SCORES.get(name);
			if (score == null) {
				score = ProtostarMusic.load(client.getResourceManager(), name);
				SCORES.put(name, score);
			}
			String section = score.sections.keySet().iterator().next();
			client.getMusicManager().stopPlaying();
			piece = name;
			playing = new ProtostarMusic(score, synth -> {
				synth.start(section, 0);
				synth.finish();
			});
			client.getSoundManager().play(playing);
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("The piece {} cannot be read", name, wrong);
			wait = Integer.MAX_VALUE;
		}
	}

	private static void stop() {
		if (playing != null) {
			playing.fade();
			playing = null;
		}
	}

	/** For the tests: the next piece comes now. */
	public static void soon() {
		wait = 1;
	}

	/** For the tests: what is heard, or an empty word. */
	public static String heard() {
		return playing == null ? "" : piece;
	}
}
