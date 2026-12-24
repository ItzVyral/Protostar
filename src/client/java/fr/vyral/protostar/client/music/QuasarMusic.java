package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.hole.Precession;
import fr.vyral.protostar.star.Quasar;
import fr.vyral.protostar.star.StarPhase;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** The music of a quasar: nothing at all during the omen, the question asked by everything, then a drone that beats faster as the jet leans. */
public final class QuasarMusic {
	private static final double HEARD = 260;
	/** Whoever arrives later than this has missed the great moment, in ticks. */
	private static final int LATE = 60;
	private static final int VANILLA_CHECK = 100;
	private static @Nullable Score score;
	private static @Nullable ProtostarMusic playing;
	private static final Map<String, Float> LEVELS = new HashMap<>();
	private static boolean unreadable;
	private static int clock;

	private QuasarMusic() {
	}

	public static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(QuasarMusic::tick);
	}

	/** Whether it plays, or whether it wants the silence before it. */
	public static boolean isWanted() {
		return playing != null || star(Minecraft.getInstance()) != null;
	}

	private static @Nullable ClientStar star(Minecraft client) {
		ClientStar star = client.player == null ? null : ClientStars.nearest(client.player.position());
		return star != null && star.view().phase() == StarPhase.BURNING && star.view().quasar().stage() != Quasar.Stage.CALM && star.view().centre().closerThan(client.player.position(), HEARD) ? star : null;
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || !ProtostarConfig.get().starMusic()) {
			stop();
			return;
		}
		if (client.isPaused()) {
			return;
		}
		ClientStar star = star(client);
		if (star == null) {
			stop();
			return;
		}
		if (++clock % VANILLA_CHECK == 0 || star.omen() == 1) {
			client.getMusicManager().stopPlaying();
		}
		if (star.view().quasar().stage() != Quasar.Stage.BURNING) {
			return;
		}
		if (playing == null) {
			start(client, star.lit() > LATE);
		}
		double lean = Math.hypot(star.view().quasar().leanX(), star.view().quasar().leanZ());
		layer("slow", lean > 1.5 ? 1 : 0);
		layer("quick", lean > 0.6 * Precession.LICKS ? 1 : 0);
		layer("wild", lean > Precession.LICKS ? 1 : 0);
	}

	private static void layer(String name, float level) {
		if (playing != null && LEVELS.getOrDefault(name, -1F) != level) {
			LEVELS.put(name, level);
			playing.stream().order(synth -> synth.layer(name, level));
		}
	}

	private static void start(Minecraft client, boolean late) {
		if (unreadable) {
			return;
		}
		try {
			if (score == null) {
				score = ProtostarMusic.load(client.getResourceManager(), "quasar");
			}
		} catch (IOException | RuntimeException wrong) {
			unreadable = true;
			Protostar.LOGGER.error("The music of the quasar cannot be read", wrong);
			return;
		}
		client.getMusicManager().stopPlaying();
		LEVELS.clear();
		playing = new ProtostarMusic(score, synth -> {
			synth.layer("drone", 1);
			synth.start(late ? "loop" : "lit", 0);
			if (!late) {
				synth.queueAfter("loop");
			}
		});
		client.getSoundManager().play(playing);
	}

	/** For the tests: what is heard, and which layers. */
	public static String heard() {
		StringBuilder heard = new StringBuilder(playing == null ? "nothing" : "quasar");
		for (String layer : new String[] {"slow", "quick", "wild"}) {
			heard.append(playing != null && LEVELS.getOrDefault(layer, 0F) > 0 ? " " + layer : "");
		}
		return heard.toString();
	}

	private static void stop() {
		if (playing != null) {
			playing.fade();
			playing = null;
		}
	}
}
