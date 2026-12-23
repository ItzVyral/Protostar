package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarPhase;
import java.io.IOException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import org.jspecify.annotations.Nullable;

/**
 * The music of an ignition, for whoever is close enough to hear it, with the cinematic or without. It follows the great moment and
 * not its own watch: who arrives late hears it from there on, and it catches up with a server that slows down. A second of real
 * silence is written in it, just before the birth. Then it goes on to its last note, unless the star fails.
 */
public final class Overture {
	private static final String PIECE = "ignition";
	private static final int PER_TICK = Score.RATE / 20;
	private static final double HEARD = 128;
	/** Whoever walks away keeps it a little longer than whoever comes. */
	private static final double KEPT = 176;
	/** From the order to the first sound: the engine wants two seconds of music in hand before it starts. In ticks. */
	private static final int LEAD = 3;
	/** Further from the great moment than this, in ticks, it starts again at the right place. */
	private static final float MOST_DRIFT = 8;
	/** Nobody would hear the difference any more, and a cut so close to the silence would spoil it. */
	private static final int LAST_CORRECTION = Ignition.COUNTDOWN;
	private static final int PATIENCE = 40;
	private static final int VANILLA_CHECK = 100;

	private static @Nullable Score score;
	private static @Nullable ProtostarMusic playing;
	private static @Nullable BlockPos anchor;
	private static int startedAt;
	private static int wait;
	private static int clock;

	private Overture() {
	}

	public static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(Overture::tick);
	}

	/** Whether our own music is heard: then the rest of the music must stop, and not this one. */
	public static boolean isPlaying() {
		return playing != null && !playing.isFading();
	}

	/** For the tests: how far the music is from the great moment, in ticks, or NaN when nothing can be heard. */
	public static float drift() {
		ClientStar star = anchor == null ? null : ClientStars.at(anchor);
		Minecraft client = Minecraft.getInstance();
		if (playing == null || star == null || client.level == null || !playing.stream().isHeard()) {
			return Float.NaN;
		}
		return startedAt + playing.stream().heardFor() * 20 - age(star, client.level.getGameTime());
	}

	/** Counted from the first pylon, also after the birth. */
	private static float age(ClientStar star, long gameTime) {
		return star.view().phase() == StarPhase.IGNITING ? star.age(gameTime, 0) : Ignition.BIRTH + star.sinceBirth(gameTime, 0);
	}

	private static void tick(Minecraft client) {
		wait = Math.max(0, wait - 1);
		if (client.level == null || client.player == null || client.isPaused() || !ProtostarConfig.get().starMusic()) {
			// In a paused game, the great moment waits: so does its music.
			stop(client.level == null);
			return;
		}
		if (playing != null) {
			follow(client);
		}
		if (playing == null && wait == 0) {
			for (ClientStar star : ClientStars.all()) {
				if (star.view().phase() == StarPhase.IGNITING && star.age(client.level.getGameTime(), 0) < Ignition.SILENCE && star.view().centre().closerThan(client.player.position(), HEARD)) {
					start(client, star);
					return;
				}
			}
		}
	}

	private static void follow(Minecraft client) {
		ClientStar star = ClientStars.at(anchor);
		StarPhase phase = star == null ? null : star.view().phase();
		if (phase != StarPhase.IGNITING && phase != StarPhase.BURNING || !star.view().centre().closerThan(client.player.position(), KEPT)) {
			stop(false);
			return;
		}
		if (!client.getSoundManager().isActive(playing)) {
			// Its last echo has died, or the sounds of the game were loaded again in the middle of it.
			playing.end();
			playing = null;
			wait = PATIENCE;
			return;
		}
		float age = age(star, client.level.getGameTime());
		if (phase == StarPhase.IGNITING && age < LAST_CORRECTION && wait == 0 && Math.abs(drift()) > MOST_DRIFT) {
			stop(false);
			start(client, star);
			return;
		}
		if (++clock % VANILLA_CHECK == 0) {
			client.getMusicManager().stopPlaying();
		}
	}

	private static void start(Minecraft client, ClientStar star) {
		wait = PATIENCE;
		try {
			if (score == null) {
				score = ProtostarMusic.load(client.getResourceManager(), PIECE);
			}
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("The music of the ignition cannot be read", wrong);
			return;
		}
		client.getMusicManager().stopPlaying();
		anchor = star.view().anchor();
		startedAt = Math.round(star.age(client.level.getGameTime(), 0)) + LEAD;
		int from = startedAt * PER_TICK;
		playing = new ProtostarMusic(score, synth -> {
			synth.startAt(PIECE, from);
			synth.finish();
		});
		client.getSoundManager().play(playing);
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
	}

	/** The whole world holds its breath, except this music: its own silence is written in it. */
	public static void hushTheOthers(Minecraft client) {
		client.getMusicManager().stopPlaying();
		if (!isPlaying()) {
			client.getSoundManager().stop(null, SoundSource.MUSIC);
		}
	}
}
