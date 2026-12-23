package fr.vyral.protostar.client.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.progress.WholeSky;
import fr.vyral.protostar.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;

/**
 * The last minute of the mod. The night comes, then everything the player has ever done lights up again in the real sky,
 * one note each, in the order in which it happened. The server only says when it starts.
 */
public final class Finale {
	/** In ticks: the night falls, the points come one by one, the lines join them, and then the words. */
	private static final int DARK = 100;
	private static final int LIT = 800;
	private static final int JOINED = 960;
	private static final int WORDS = 1_000;
	private static final int DAWN = 80;
	private static final float SHADE = 0.86F;
	/** Two octaves that always sound right, whatever their order. */
	private static final int[] SCALE = {-12, -10, -8, -5, -3, 0, 2, 4, 7, 9, 12};

	private static int ticks = -1;
	private static int hours;
	private static String star = "";
	private static int told;
	/** After a show that was skipped, the light comes back without a jolt. */
	private static float shade;

	private Finale() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(WholeSky.Show.TYPE, (payload, context) -> {
			ticks = payload.start() ? 0 : -1;
			hours = payload.hours();
			star = payload.star();
			told = 0;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			ticks = -1;
			shade = 0;
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> tick());
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Protostar.id("whole_sky"), Finale::draw);
		SkyFigures.initialize();
	}

	static boolean playing() {
		return ticks >= 0;
	}

	static float age(float partialTick) {
		return ticks + partialTick;
	}

	/** How much of the day is taken away, between 0 and 1. */
	static float shade(float partialTick) {
		return shade;
	}

	/** How bright the figures are whatever the hour is, until the day comes back. */
	static float strength(float partialTick) {
		return ticks < 0 ? 0 : 1 - StarShow.smooth(ticks + partialTick, WholeSky.TICKS - DAWN, WholeSky.TICKS - 10);
	}

	/** When a point of the sky lights up. */
	static float lights(int index, int count) {
		return DARK + (float) (LIT - DARK) * index / Math.max(1, count);
	}

	/** When the lines that reach it are drawn. */
	static float joins(int index, int count) {
		return LIT + (float) (JOINED - 30 - LIT) * index / Math.max(1, count);
	}

	private static void tick() {
		float wanted = ticks < 0 ? 0 : SHADE * StarShow.smooth(ticks, 0, DARK) * (1 - StarShow.smooth(ticks, WholeSky.TICKS - DAWN, WholeSky.TICKS));
		shade += Math.clamp(wanted - shade, -StarComfort.GENTLE, StarComfort.GENTLE);
		if (ticks < 0) {
			return;
		}
		if (ticks == 0 || ticks == DARK) {
			Minecraft.getInstance().getSoundManager().stop(null, SoundSource.MUSIC);
		}
		int count = SkyFigures.points().size();
		while (told < count && ticks >= lights(told, count)) {
			// Up, and down again, a little higher with each constellation.
			int place = told % (2 * SCALE.length - 2);
			int note = SCALE[place < SCALE.length ? place : 2 * SCALE.length - 2 - place];
			play(SkyFigures.points().get(told).goal() ? ModSounds.STAR_CHIME : ModSounds.STAR_NOTE, 0.75F, (float) Math.pow(2, (note + 3.0 * told / count) / 12));
			told++;
		}
		if (ticks == LIT) {
			play(ModSounds.STAR_CHOIR, 0.7F, 0.6F);
		}
		if (ticks == JOINED) {
			play(ModSounds.STAR_CHOIR, 1, 0.8F);
		}
		if (++ticks >= WholeSky.TICKS) {
			ticks = -1;
		}
	}

	private static void play(SoundEvent sound, float volume, float pitch) {
		var player = Minecraft.getInstance().player;
		if (player != null) {
			Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.NEUTRAL, volume, Math.clamp(pitch, 0.5F, 2F), SoundInstance.createUnseededRandom(), player.getX(), player.getEyeY() + 4, player.getZ()));
		}
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		if (ticks < 0) {
			return;
		}
		float now = ticks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (now < DARK + 60) {
			line(graphics, Component.translatable("finale.protostar.look"), 0.62F, 0xFFFFDB7D, now, 20, DARK + 60);
			line(graphics, Component.translatable("finale.protostar.skip"), 0.92F, 0xFF8FA3BD, now, 20, DARK + 60);
		}
		if (!star.isEmpty()) {
			line(graphics, Component.literal(star), 0.40F, 0xFFFFDB7D, now, JOINED - 60, WORDS + 10);
		}
		line(graphics, Component.translatable("finale.protostar.coal"), 0.56F, 0xFFC9D3E0, now, WORDS, WholeSky.TICKS - 12);
		line(graphics, Component.translatable(hours == 1 ? "finale.protostar.hour" : "finale.protostar.hours", hours), 0.62F, 0xFFC9D3E0, now, WORDS + 50, WholeSky.TICKS - 12);
		line(graphics, Component.translatable("finale.protostar.yours"), 0.70F, 0xFFFFDB7D, now, WORDS + 110, WholeSky.TICKS - 6);
	}

	private static void line(GuiGraphicsExtractor graphics, Component text, float high, int color, float now, float from, float to) {
		float shown = StarShow.smooth(now, from, from + 20) * (1 - StarShow.smooth(now, to - 16, to));
		if (shown > 0.03F) {
			graphics.centeredText(Minecraft.getInstance().font, text, graphics.guiWidth() / 2, Math.round(graphics.guiHeight() * high), ARGB.color(shown, color));
		}
	}
}
