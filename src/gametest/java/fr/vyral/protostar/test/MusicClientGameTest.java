package fr.vyral.protostar.test;

import fr.vyral.protostar.client.music.MusicStream;
import fr.vyral.protostar.client.music.ProtostarMusic;
import fr.vyral.protostar.client.music.Score;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;

/** The music goes through the sound engine of the game, with the volume at zero: nobody hears a test. */
@SuppressWarnings("UnstableApiUsage")
public class MusicClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> pieces = List.of("theme", "night", "ignition", "fight", "hole", "ending");
		context.runOnClient(client -> {
			for (String piece : pieces) {
				load(client.getResourceManager(), piece);
			}
			read(load(client.getResourceManager(), "ignition"));
			client.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
		});
		ProtostarMusic music = context.computeOnClient(client -> {
			ProtostarMusic started = new ProtostarMusic(load(client.getResourceManager(), "ignition"), synth -> synth.start("ignition", 0));
			SoundEngine.PlayResult result = client.getSoundManager().play(started);
			check(result != SoundEngine.PlayResult.NOT_STARTED, "the sound engine refused the music: " + result);
			return started;
		});
		// Longer than everything it had computed in advance: the engine really takes one piece after another.
		context.waitTicks(100);
		context.runOnClient(client -> {
			check(client.getSoundManager().isActive(music), "the music stopped by itself");
			music.end();
		});
		context.waitTicks(5);
		context.runOnClient(client -> check(!client.getSoundManager().isActive(music), "the music goes on after its end"));
	}

	private static Score load(net.minecraft.server.packs.resources.ResourceManager resources, String piece) {
		try {
			return ProtostarMusic.load(resources, piece);
		} catch (IOException e) {
			throw new AssertionError("No score " + piece, e);
		}
	}

	private static void read(Score score) {
		try (MusicStream stream = new MusicStream(score, synth -> synth.start("ignition", 0))) {
			int second = (int) stream.getFormat().getSampleRate() * stream.getFormat().getChannels() * stream.getFormat().getSampleSizeInBits() / 8;
			int bytes = 0;
			int loudest = 0;
			for (int i = 0; i < 8; i++) {
				ByteBuffer piece = stream.read(second);
				check(piece != null && piece.isDirect(), "the engine can only read memory outside of Java's");
				bytes += piece.remaining();
				for (int at = 0; at < piece.remaining(); at += 2) {
					loudest = Math.max(loudest, Math.abs(piece.order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort(at)));
				}
			}
			check(bytes > 2 * second, "the music is late: " + bytes + " bytes in 8 pieces");
			check(loudest > 300, "the music is silent: " + loudest);
		}
	}

	private static void check(boolean right, String wrong) {
		if (!right) {
			throw new AssertionError(wrong);
		}
	}
}
