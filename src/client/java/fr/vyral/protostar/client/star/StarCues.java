package fr.vyral.protostar.client.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.music.FightMusic;
import fr.vyral.protostar.client.music.Overture;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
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
	private static final int FLASH_TICKS = 14;
	/** Closer than this, the ears ring for a moment. */
	private static final double DEAFENED = 40;
	private static final double DUST_SEEN = 36;
	/** Once the dust has settled. */
	private static final int LAST_WORD = 640;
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
			if (distance < SEEN + 4 * star.view().radius()) {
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
				case BURST -> {
					int since = tick - Collapse.fuse(star.view().stage());
					if (since >= 0) {
						burst(star, since, distance);
					} else {
						eating(star, tick);
					}
				}
				case TURNING -> turning(star, tick);
				case DEVOURING -> devouring(star, tick, distance);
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
		if ((memory.hum == null || memory.hum.isStopped()) && Hum.wanted(star, age) && distance < HUM_RANGE * 2 + star.view().radius()) {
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
			Overture.hushTheOthers(Minecraft.getInstance());
			for (SoundSource source : new SoundSource[] {SoundSource.BLOCKS, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS}) {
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
		if (distance > HEARD + 2 * star.view().radius() || star.view().asleep()) {
			return;
		}
		if (tick == 0 && star.view().danger() > 0) {
			title(Component.translatable(star.view().stage() == StarStage.BLACK_HOLE ? "title.protostar.star_alarm.hole" : "title.protostar.star_alarm").withStyle(ChatFormatting.RED), Component.translatable("title.protostar.star_alarm.hint"), 5, 90, 20);
		}
		if (tick == 0 || Mth.floor(StarShow.klaxons(tick)) > Mth.floor(StarShow.klaxons(tick - 1))) {
			// The music of a fight says it already: the alarm steps back.
			play(ModSounds.KLAXON, star.view().centre(), FightMusic.isPlaying() ? 2.8F : 7, (float) Math.clamp(0.95 - 0.2 * StarFury.of(star.view()).scale(), 0.6, 0.9));
		}
		if (tick % 10 == 0) {
			int left = Math.max(0, (StarBalance.ALARM_TICKS - tick + 19) / 20);
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable("message.protostar.star_alarm", left, StarAdvice.of(star.view(), left)).withStyle(ChatFormatting.GOLD), false);
		}
	}

	private static void collapsing(ClientStar star, int tick) {
		if (tick == 0) {
			play(ModSounds.STAR_COLLAPSE, star.view().centre(), 9, 0.7F);
		}
		if (tick == Collapse.TICKS - 30) {
			play(ModSounds.HUSH, star.view().centre(), 9, 0.6F);
		}
		if (tick == Collapse.TICKS - Collapse.HELD && star.view().stage() != StarStage.BLACK_HOLE) {
			// Not one sound is left in the world.
			for (SoundSource source : new SoundSource[] {SoundSource.MUSIC, SoundSource.BLOCKS, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS, SoundSource.NEUTRAL}) {
				Minecraft.getInstance().getSoundManager().stop(null, source);
			}
		}
	}

	/** The land goes in, gulp after gulp, and it can be heard. */
	private static void devouring(ClientStar star, int tick, double distance) {
		Vec3 middle = star.view().centre();
		if (tick == 0) {
			play(ModSounds.HOLE_NOTE, middle, 12, 0.7F);
			if (distance < HEARD + 2 * star.view().danger()) {
				title(Component.empty(), Component.translatable("message.protostar.devouring").withStyle(ChatFormatting.LIGHT_PURPLE), 10, 90, 30);
			}
		}
		if (tick % Collapse.GULP == 0) {
			play(ModSounds.HOLE_GULP, middle, 9, 0.45F + 0.1F * (tick / Collapse.GULP % 3));
		}
		if (tick % Collapse.GULP == 6) {
			play(ModSounds.STAR_RUBBLE, middle.add(0, -star.view().height(), 0), 7, 0.65F);
		}
		if (tick % 400 == 200) {
			play(ModSounds.HOLE_NOTE, middle, 9, 0.55F);
		}
	}

	/** It closes, and nothing can be heard any more. */
	private static void eating(ClientStar star, int tick) {
		if (tick == 0) {
			play(ModSounds.STAR_COLLAPSE, star.view().centre(), 9, 0.6F);
		}
		if (tick == Collapse.HOLE_EATS) {
			for (SoundSource source : new SoundSource[] {SoundSource.MUSIC, SoundSource.BLOCKS, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS, SoundSource.NEUTRAL}) {
				Minecraft.getInstance().getSoundManager().stop(null, source);
			}
		}
	}

	/** What a change sounds like: a breath held, then the blow of the new light. For a pulsar, the silence before it. */
	private static void turning(ClientStar star, int tick) {
		Vec3 middle = star.centre(Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime(), 0);
		if (star.view().motion().next() == StarStage.BLACK_HOLE) {
			intoHole(middle, tick);
			return;
		}
		boolean pulsar = star.view().motion().next() == StarStage.PULSAR;
		if (pulsar) {
			if (tick == 40 || tick == 70) {
				play(ModSounds.STAR_HEARTBEAT, middle, 8, tick == 40 ? 0.7F : 0.55F);
			}
			if (tick == StarShow.PULSAR_SILENCE) {
				play(ModSounds.HUSH, middle, 9, 0.5F);
				for (SoundSource source : new SoundSource[] {SoundSource.MUSIC, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS}) {
					Minecraft.getInstance().getSoundManager().stop(null, source);
				}
			}
			if (tick == StarShow.PULSAR_FLASH) {
				play(ModSounds.STAR_CRACK, middle, 10, 1.4F);
				play(ModSounds.STAR_CHOIR, middle, 8, 1.5F);
			}
			if (tick > StarShow.PULSAR_FLASH + 20 && tick < StarBalance.TURNING_TICKS && tick % 24 == 0) {
				play(ModSounds.STAR_NOTE, middle, 6, 0.7F + (tick - StarShow.PULSAR_FLASH) / 160F);
			}
			return;
		}
		if (tick >= StarShow.GIANT_BREATH && tick < StarShow.GIANT_WAVE && (tick - StarShow.GIANT_BREATH) % 30 == 0) {
			play(ModSounds.STAR_FLOW, middle, 7, 0.5F + (tick - StarShow.GIANT_BREATH) / 260F);
		}
		if (tick == StarShow.GIANT_WAVE) {
			play(ModSounds.STAR_BIRTH, middle, 12, 0.5F);
			play(ModSounds.STAR_CHOIR, middle, 9, 0.5F);
		}
	}

	/** Three beats that slow down, a fall, one crack. Then the longest silence of the mod, and a single note. */
	private static void intoHole(Vec3 middle, int tick) {
		for (int beat = 0; beat < StarShow.HOLE_BEATS.length; beat++) {
			if (tick == StarShow.HOLE_BEATS[beat]) {
				play(ModSounds.STAR_HEARTBEAT, middle, 9, 0.75F - 0.12F * beat);
			}
		}
		if (tick == StarShow.HOLE_FALL) {
			play(ModSounds.STAR_COLLAPSE, middle, 9, 0.6F);
		}
		if (tick == StarShow.HOLE_FLASH) {
			play(ModSounds.STAR_CRACK, middle, 9, 0.6F);
		}
		if (tick == StarShow.HOLE_FLASH + 16) {
			for (SoundSource source : new SoundSource[] {SoundSource.MUSIC, SoundSource.BLOCKS, SoundSource.AMBIENT, SoundSource.WEATHER, SoundSource.RECORDS, SoundSource.NEUTRAL}) {
				Minecraft.getInstance().getSoundManager().stop(null, source);
			}
		}
		if (tick == StarShow.HOLE_LIGHTS) {
			play(ModSounds.HOLE_NOTE, middle, 12, 1);
		}
	}

	/** A crack with the light, then the blow, later for those who are far. A bigger star is louder, deeper and longer. */
	private static void burst(ClientStar star, int tick, double distance) {
		Vec3 middle = star.view().centre();
		StarFury fury = StarFury.of(star.view());
		float loud = (float) Math.clamp(fury.wave() / 10, 7, 32);
		float deep = (float) Math.clamp(0.95 - 0.2 * fury.scale(), 0.5, 0.9);
		int late = (int) Math.round(distance / SOUND_SPEED);
		if (tick == 0) {
			if (Minecraft.getInstance().level != null) {
				StarDebris.heave(Minecraft.getInstance().level, star.view());
			}
			play(ModSounds.STAR_CRACK, middle, loud, 1);
		}
		if (tick == late + 2) {
			play(ModSounds.STAR_BURST, middle, loud, deep);
			play(ModSounds.STAR_BOOM, middle, loud, deep);
		}
		if (tick == late + 9) {
			play(ModSounds.STAR_BURST, middle, loud, deep * 0.8F);
		}
		float slow = (float) Collapse.slowness(fury);
		int second = Collapse.secondBlow(fury);
		if (second > 0) {
			// The heart of it goes off in its turn: deeper, and without any crack.
			if (tick == second + late) {
				play(ModSounds.STAR_BOOM, middle, loud, deep * 0.75F);
				play(ModSounds.STAR_BURST, middle, loud, deep * 0.62F);
			}
			if (tick == second + late + 12) {
				play(ModSounds.STAR_BOOM, middle, loud, 0.5F);
			}
			// Then the land cannot stop grumbling.
			for (int roll = 0; roll < 5; roll++) {
				if (tick == second + late + 40 + roll * 46) {
					play(roll % 2 == 0 ? ModSounds.STAR_RUBBLE : ModSounds.STAR_ECHO, middle.add(0, -star.view().height(), 0), loud * (0.8F - 0.12F * roll), 0.7F - 0.05F * roll);
				}
			}
		}
		int first = Math.round(26 * slow);
		if (tick == late + first || tick == late + first + Math.round(48 * slow)) {
			play(ModSounds.STAR_ECHO, middle, loud * (tick == late + first ? 1 : 0.7F), tick == late + first ? 0.9F : 0.7F);
		}
		if (tick == late + 34 || tick == late + 60 && fury.scale() > 0.8) {
			play(ModSounds.STAR_RUBBLE, middle.add(0, -star.view().height(), 0), 5, 1);
		}
		if (tick == late + 12 && distance < Math.max(DEAFENED, 1.2 * fury.fireball())) {
			play(ModSounds.STAR_RINGING, middle, 4, 1);
		}
		if (tick * StarRenderer.SWEEP < fury.wave() && ProtostarConfig.get().animations()) {
			dust(star, tick * StarRenderer.SWEEP);
		}
		if (tick == Math.round(LAST_WORD * slow) && distance < HEARD + 2 * star.view().radius()) {
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable(star.view().danger() > 0 ? "message.protostar.star_burst" : "message.protostar.star_burst.gentle").withStyle(ChatFormatting.GOLD), false);
		}
	}

	/** The first wave tears dust from the ground and leaves from the trees, around the player only. */
	private static void dust(ClientStar star, float reach) {
		ClientLevel level = Minecraft.getInstance().level;
		LocalPlayer player = Minecraft.getInstance().player;
		if (level == null || player == null) {
			return;
		}
		Vec3 ground = Vec3.atBottomCenterOf(star.view().anchor());
		Vec3 towards = player.position().subtract(ground).multiply(1, 0, 1);
		double away = towards.length();
		if (Math.abs(away - reach) > DUST_SEEN || reach < 2) {
			return;
		}
		RandomSource random = level.getRandom();
		double facing = Math.atan2(towards.z, towards.x);
		double spread = Math.min(Math.PI, DUST_SEEN / reach);
		for (int grain = 0; grain < 34; grain++) {
			double angle = facing + (random.nextDouble() * 2 - 1) * spread;
			double out = reach + random.nextDouble() * StarRenderer.SWEEP;
			BlockPos column = BlockPos.containing(ground.x + Math.cos(angle) * out, ground.y, ground.z + Math.sin(angle) * out);
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
			BlockState state = level.getBlockState(top);
			if (!state.isAir() && state.getFluidState().isEmpty()) {
				double speed = 0.3 + 0.5 * random.nextDouble();
				level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), true, true, column.getX() + random.nextDouble(), top.getY() + 1.1, column.getZ() + random.nextDouble(),
						Math.cos(angle) * speed, 0.15 + 0.4 * random.nextDouble(), Math.sin(angle) * speed);
			}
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
		if (star.view().stage() == StarStage.BLACK_HOLE) {
			play(ModSounds.HOLE_GULP, star.view().centre(), show == StarFood.Show.PUFF ? 1.2F : 2.5F, show == StarFood.Show.CREEPER ? 0.6F : 0.9F);
			return;
		}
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
		if (star.view().stage() == StarStage.BLACK_HOLE) {
			// Whatever happened in there, nobody will ever hear it.
			return;
		}
		play(ModSounds.STAR_BURST, star.view().centre(), 2.5F, 0.5F);
	}

	/** The white of a birth. A cinematic hides the rest of the interface, and paints it itself. */
	public static void drawFlash(GuiGraphicsExtractor graphics) {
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
			float age = star.view().phase() == StarPhase.BURST ? star.blown(level.getGameTime(), partialTick) : star.sinceBirth(level.getGameTime(), partialTick);
			if (age < 0 || age >= FLASH_TICKS) {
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
			// A hole has no voice at all. That is worse.
			return star.view().phase().alight() && star.view().stage() != StarStage.BLACK_HOLE || star.view().phase() == StarPhase.IGNITING && age > 10 && age < Ignition.SILENCE;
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
				// A heavy star has a deep voice, that is heard from further away: one knows what one has above one's head.
				float big = (float) Math.clamp((StarFury.of(star.view()).scale() - 0.45) / 1.05, 0, 1);
				target = (star.view().asleep() ? 0.3F : 1.3F + 0.9F * big) * ProtostarConfig.get().machineVolume();
				pitch = 0.72F - 0.22F * big + 0.1F * star.view().heat() + (star.view().phase() == StarPhase.ALARM ? 0.3F : 0);
			}
			volume += (target - volume) * 0.1F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
