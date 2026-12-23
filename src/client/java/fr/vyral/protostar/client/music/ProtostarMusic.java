package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModSounds;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundSource;

/** A piece of our music as the game knows it: a sound without a file, on the slider "Music", that comes from nowhere in particular. */
public final class ProtostarMusic extends AbstractTickableSoundInstance implements FabricSoundInstance {
	/** In ticks. Short, but never a click. */
	private static final float FADING = 10;
	private final MusicStream stream;
	private boolean fading;

	/** {@code opening} chooses the first section and its layers. */
	public ProtostarMusic(Score score, Consumer<Synth> opening) {
		super(ModSounds.MUSIC, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		stream = new MusicStream(score, opening);
		relative = true;
		attenuation = Attenuation.NONE;
	}

	/** Reads assets/protostar/music/{@code name}.score. */
	public static Score load(ResourceManager resources, String name) throws IOException {
		Identifier file = Protostar.id("music/" + name + ".score");
		try (BufferedReader reader = resources.openAsReader(file)) {
			return Score.parse(reader.lines().collect(Collectors.joining("\n")));
		}
	}

	public MusicStream stream() {
		return stream;
	}

	@Override
	public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean repeatInstantly) {
		return CompletableFuture.completedFuture(stream);
	}

	@Override
	public void tick() {
		if (fading) {
			volume -= 1 / FADING;
			if (volume <= 0) {
				volume = 0;
				end();
			}
		}
	}

	/** Something went wrong with what it was for: it goes away in half a second. */
	public void fade() {
		fading = true;
	}

	public boolean isFading() {
		return fading;
	}

	/** Stops it for good, at the next tick. */
	public void end() {
		stream.close();
		stop();
	}
}
