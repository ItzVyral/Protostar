package fr.vyral.protostar.client.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarPhase;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The sounds, the words and the flashes that go with a star. Each one is played once, when its time comes. */
public final class StarCues {
	/** In blocks for each tick: the noise of the birth comes after its light. */
	static final float SOUND_SPEED = 9;
	private static final double SEEN = 192;
	private static final double HEARD = 128;
	private static final double HUM_RANGE = 44;
	/** Whoever arrives late does not get everything at once. */
	private static final int LATE = 10;
	private static final int FLASH_TICKS = 34;
	private static final int BREATH = 40;
	private static final int EMBER_TICKS = 90;
	/** The notes of the eight pylons: a scale that ends where it started, higher. */
	private static final float[] NOTES = {0.5F, 0.561F, 0.63F, 0.749F, 0.841F, 0.944F, 1.122F, 1.5F};

	/** What has been played for a star. */
	private static final class Memory {
		private StarPhase phase;
		private long since = Long.MIN_VALUE;
		private int played;
		private int bornPlayed = Integer.MAX_VALUE;
		private Hum hum;
	}

	private static final Map<ClientStar, Memory> MEMORIES = new HashMap<>();

	private StarCues() {
	}

	public static void initialize() {
		ClientTickEvents.END_LEVEL_TICK.register(StarCues::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(MEMORIES::clear));
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Protostar.id("star_flash"), StarCues::drawFlash);
	}

	public static boolean flashesAllowed() {
		return ProtostarConfig.get().flashes() && !Minecraft.getInstance().options.hideLightningFlash().get();
	}

	private static void tick(ClientLevel level) {
		LocalPlayer player = Minecraft.getInstance().player;
		MEMORIES.keySet().removeIf(star -> !ClientStars.all().contains(star));
		if (player == null) {
			return;
		}
		for (ClientStar star : ClientStars.all()) {
			double distance = star.view().centre().distanceTo(player.position());
			if (distance < SEEN) {
				follow(star, MEMORIES.computeIfAbsent(star, key -> new Memory()), level.getGameTime(), distance);
			}
		}
	}

	private static void follow(ClientStar star, Memory memory, long gameTime, double distance) {
		StarPhase phase = star.view().phase();
		int age = (int) star.age(gameTime, 0);
		if (memory.phase != phase || memory.since != star.view().since()) {
			memory.phase = phase;
			memory.since = star.view().since();
			memory.played = -1;
		}
		for (int tick = Math.max(memory.played + 1, age - LATE); tick <= age; tick++) {
			switch (phase) {
				case IGNITING -> igniting(star, tick);
				case ALARM -> alarm(star, tick, distance);
				case COLLAPSING -> collapsing(star, tick);
				case BURST -> burst(star, tick, distance);
				default -> {
				}
			}
		}
		memory.played = age;
		int born = (int) star.sinceBirth(gameTime, 0);
		if (born < memory.bornPlayed) {
			memory.bornPlayed = -1;
		}
		for (int tick = Math.max(memory.bornPlayed + 1, born - LATE); tick <= Math.min(born, Ignition.SETTLED); tick++) {
			born(star, tick, distance);
		}
		memory.bornPlayed = born;
		if ((memory.hum == null || memory.hum.isStopped()) && Hum.wanted(star, age) && distance < HUM_RANGE * 2) {
			memory.hum = new Hum(star);
			Minecraft.getInstance().getSoundManager().play(memory.hum);
		}
	}

	private static void igniting(ClientStar star, int tick) {
		if (tick == 0) {
			title(Component.translatable("title.protostar.ignition", Ignition.BIRTH / 20).withStyle(ChatFormatting.GOLD), Component.translatable("title.protostar.ignition.hint"), 5, 50, 15);
		}
		int pylon = tick / Ignition.PYLON_STEP;
		if (tick % Ignition.PYLON_STEP == 0 && pylon < Pylons.COUNT) {
			play(ModSounds.STAR_PYLON, Pylons.tip(star.view().anchor(), pylon), 4, NOTES[pylon]);
		}
		if (tick == Ignition.CONVERGENCE) {
			play(ModSounds.STAR_FLOW, star.view().centre(), 6, 0.8F);
		}
		if (tick >= Ignition.COUNTDOWN && tick < Ignition.SILENCE && (tick - Ignition.COUNTDOWN) % Ignition.HEARTBEAT == 0) {
			int left = (Ignition.SILENCE - tick) / Ignition.HEARTBEAT;
			play(ModSounds.STAR_HEARTBEAT, star.view().centre(), 8, 0.8F);
			title(Component.literal(Integer.toString(left)).withStyle(ChatFormatting.GOLD), Component.empty(), 0, 12, 6);
		}
		if (tick == Ignition.SILENCE) {
			// The whole world holds its breath.
			for (SoundSource source : new SoundSource[] {SoundSource.MUSIC, SoundSource.BLOCKS, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS}) {
				Minecraft.getInstance().getSoundManager().stop(null, source);
			}
		}
	}

	private static void born(ClientStar star, int tick, double distance) {
		if (tick < EMBER_TICKS && ProtostarConfig.get().animations()) {
			embers(star, tick);
		}
		if (tick == Math.round(distance / SOUND_SPEED)) {
			play(ModSounds.STAR_BIRTH, star.view().centre(), 12, 0.7F);
		}
		if (tick == 45) {
			play(ModSounds.STAR_CHOIR, star.view().centre(), 8, 0.75F);
		}
		if (tick == 70) {
			title(Component.translatable("title.protostar.born").withStyle(ChatFormatting.GOLD), Component.translatable("title.protostar.born.hint"), 20, 70, 30);
		}
	}

	/** The first breath of the star throws drops of fire, that fall on the land around. */
	private static void embers(ClientStar star, int tick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		RandomSource random = level.getRandom();
		Vec3 middle = star.view().centre();
		for (int count = 0; count < (tick < 12 ? 10 : 2); count++) {
			Vec3 out = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).normalize();
			Vec3 place = middle.add(out.scale(star.view().radius() * 1.2));
			level.addParticle(ParticleTypes.LAVA, true, true, place.x, place.y, place.z, 0, 0, 0);
			level.addParticle(ParticleTypes.FLAME, true, true, place.x, place.y, place.z, out.x * 0.35, out.y * 0.35, out.z * 0.35);
		}
	}

	private static void alarm(ClientStar star, int tick, double distance) {
		// An alarm that nobody heard waits in silence, as if it slept.
		if (distance > HEARD || star.view().asleep()) {
			return;
		}
		if (tick % BREATH == 0) {
			play(ModSounds.KLAXON, star.view().centre(), 7, 0.8F);
		}
		if (tick % 10 == 0) {
			int left = Math.max(0, (StarBalance.ALARM_TICKS - tick + 19) / 20);
			// One piece of advice at a time, slowly enough to be read.
			int advice = tick / 120 % 3 + 1;
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable("message.protostar.star_alarm", left, Component.translatable("message.protostar.star_alarm.advice" + advice)).withStyle(ChatFormatting.GOLD), false);
		}
	}

	private static void collapsing(ClientStar star, int tick) {
		if (tick == 0) {
			play(ModSounds.STAR_COLLAPSE, star.view().centre(), 9, 0.7F);
		}
		if (tick == Collapse.TICKS - 20) {
			play(ModSounds.HUSH, star.view().centre(), 9, 0.6F);
		}
	}

	private static void burst(ClientStar star, int tick, double distance) {
		if (tick == Math.round(distance / SOUND_SPEED)) {
			play(ModSounds.STAR_BURST, star.view().centre(), 12, 0.6F);
		}
	}

	private static void play(SoundEvent sound, Vec3 place, float volume, float pitch) {
		Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.NEUTRAL, volume, pitch, SoundInstance.createUnseededRandom(), place.x, place.y, place.z));
	}

	private static void title(Component title, Component subtitle, int in, int stay, int out) {
		var hud = Minecraft.getInstance().gui.hud;
		hud.setTimes(in, stay, out);
		hud.setSubtitle(subtitle);
		hud.setTitle(title);
	}

	/** What the star that eats has to say. */
	static void ate(ClientStar star, StarFood.Show show) {
		SoundEvent sound = switch (show) {
			case PUFF, STEAM, SMOTHER -> ModSounds.STAR_PUFF;
			case CHIME, NAMING, GOLDEN_RAIN -> ModSounds.STAR_CHIME;
			case NOVA -> ModSounds.STAR_CHOIR;
			case BOOM -> ModSounds.STAR_BURST;
			case CREEPER -> ModSounds.STAR_GULP;
			default -> ModSounds.STAR_FLARE;
		};
		float pitch = show == StarFood.Show.SMOTHER ? 0.5F : show == StarFood.Show.BOOM ? 1.3F : 0.9F;
		play(sound, star.view().centre(), 3, pitch);
	}

	/** The creeper has gone off, far below the surface. */
	static void digested(ClientStar star) {
		play(ModSounds.STAR_BURST, star.view().centre(), 2.5F, 0.5F);
	}

	private static void drawFlash(GuiGraphicsExtractor graphics) {
		ClientLevel level = Minecraft.getInstance().level;
		LocalPlayer player = Minecraft.getInstance().player;
		if (level == null || player == null || !flashesAllowed()) {
			return;
		}
		float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float strongest = 0;
		for (ClientStar star : ClientStars.all()) {
			Vec3 towards = star.view().centre().subtract(player.getEyePosition(partialTick));
			double distance = towards.length();
			if (distance > SEEN) {
				continue;
			}
			float age = star.view().phase() == StarPhase.BURST ? star.age(level.getGameTime(), partialTick) : star.sinceBirth(level.getGameTime(), partialTick);
			if (age >= FLASH_TICKS) {
				continue;
			}
			float left = 1 - age / FLASH_TICKS;
			// Looking away helps, as in life.
			double faced = 0.55 + 0.45 * Math.max(0, towards.scale(1 / distance).dot(player.getViewVector(partialTick)));
			strongest = Math.max(strongest, (float) (left * left * faced * (1 - 0.6 * distance / SEEN)));
		}
		int alpha = Math.clamp(Math.round(strongest * ProtostarConfig.get().flashStrength() * 250), 0, 250);
		if (alpha > 0) {
			graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | 0xFFF7DC);
		}
	}

	/** The voice of the star: a rising hum while it is being made, then a deep and quiet one. */
	private static final class Hum extends AbstractTickableSoundInstance {
		private final ClientStar star;

		private Hum(ClientStar star) {
			super(ModSounds.STAR_HUM, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.star = star;
			looping = true;
			volume = 0.01F;
			pitch = 0.5F;
			Vec3 middle = star.view().centre();
			x = middle.x;
			y = middle.y;
			z = middle.z;
		}

		private static boolean wanted(ClientStar star, int age) {
			return star.view().phase().alight() || star.view().phase() == StarPhase.IGNITING && age > 10 && age < Ignition.SILENCE;
		}

		@Override
		public void tick() {
			ClientLevel level = Minecraft.getInstance().level;
			if (level == null || !ClientStars.all().contains(star)) {
				stop();
				return;
			}
			int age = (int) star.age(level.getGameTime(), 0);
			if (!wanted(star, age)) {
				stop();
				return;
			}
			float target;
			if (star.view().phase() == StarPhase.IGNITING) {
				float rising = StarShow.smooth(age, 0, Ignition.SILENCE);
				target = 0.4F + 4.5F * rising;
				pitch = 0.5F + 1.4F * rising * rising;
			} else {
				target = (star.view().asleep() ? 0.3F : 1.6F) * ProtostarConfig.get().machineVolume();
				pitch = 0.5F + 0.12F * star.view().heat() + (star.view().phase() == StarPhase.ALARM ? 0.35F : 0);
			}
			volume += (target - volume) * 0.1F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
