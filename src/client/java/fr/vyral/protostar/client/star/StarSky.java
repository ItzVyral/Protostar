package fr.vyral.protostar.client.star;

import fr.vyral.protostar.client.dome.ClientDome;
import fr.vyral.protostar.client.dome.ClientDomes;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

/**
 * The light of a star on the whole landscape. The game multiplies everything that sees the sky by one colour, that of the
 * sun or of the moon: here it becomes that of the star. The caves stay dark, and no chunk is drawn again.
 */
public final class StarSky {
	private static final float NIGHT_LIGHT = 0.24F;
	/** What a star gives to the night. Daylight is 1. */
	private static final float STAR_LIGHT = 0.88F;
	/** How dark the world is just before a birth, and just before an end. */
	private static final float BIRTH_DARK = 0.94F;
	private static final float LAST_DARK = 0.97F;
	/** The sky of an explosion, once the white has gone. */
	private static final Vector3fc BLOOD = new Vector3f(0.6F, 0.17F, 0.06F);
	/** The same after a black hole. */
	private static final Vector3fc VOID = new Vector3f(0.3F, 0.14F, 0.62F);
	private static Vector3fc aftermath = BLOOD;
	/** An alarm is seen on the grass, before it is heard. */
	private static final Vector3fc DANGER = new Vector3f(1, 0.3F, 0.18F);
	/** Even white hot, a star gives a warm light. */
	private static final int WHITE_HOT = 0xFFFFD890;
	private static final int BLUE_HOT = 0xFFC4E0FF;
	private static final int VIOLET_HOT = 0xFFDCD2FF;
	/** What the beam of a pulsar adds to the night as it passes. */
	private static final float BEAM_LIGHT = 0.3F;
	/** That of a quasar, and how far it turns the night into a blue dusk. Its jets rise above everything: no shutter hides them. */
	private static final Vector3fc BLAZE = new Vector3f(0.56F, 0.77F, 1);
	private static final float QUASAR_WHOLE = 260;
	private static final float QUASAR_REACH = 640;
	private static final double WHOLE = 48;
	private static final double REACH = 224;

	/** What the game had chosen, before the star. */
	private static float skyFactor = 1;
	private static float blockFactor = 1.4F;
	private static Vector3fc skyLight = LightmapRenderStateExtractor.WHITE;
	private static Vector3fc ambient = LightmapRenderStateExtractor.WHITE;
	private static boolean changed;
	private static Vector3f lastColor = new Vector3f(1, 1, 1);
	private static float lastHeat;
	private static final StarComfort COMFORT = new StarComfort();

	private StarSky() {
	}

	public static void initialize() {
		LevelExtractionEvents.END_EXTRACTION.register(StarSky::shine);
	}

	/** 1 in the middle of the night, 0 by day. */
	static float night() {
		return Math.clamp((1 - skyFactor) / (1 - NIGHT_LIGHT), 0F, 1F);
	}

	private static void shine(LevelExtractionContext context) {
		LightmapRenderState lightmap = context.gameRenderer().gameRenderState().lightmapRenderState;
		if (lightmap.needsUpdate) {
			skyFactor = lightmap.skyFactor;
			blockFactor = lightmap.blockFactor;
			skyLight = lightmap.skyLightColor;
			ambient = lightmap.ambientColor;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float partialTick = context.levelState().worldPartialTicks;
		long gameTime = context.level().getGameTime();
		float weight = 0;
		float dark = 0;
		float heat = 0;
		Vector3f color = new Vector3f();
		boolean playing = false;
		float white = 0;
		float blood = 0;
		float looming = 0;
		// Behind closed shutters, there is no land any more, no sky, and only one star.
		ClientDome hall = ClientDomes.around(camera.pos);
		float shut = hall == null ? 0 : hall.closed(partialTick);
		for (ClientStar star : ClientStars.all()) {
			// Counted from its surface, more or less: a giant is close long before its middle is.
			float size = star.view().radius();
			double distance = star.view().centre().distanceTo(camera.pos);
			boolean over = star.view().phase() == StarPhase.BURST;
			// The end of a big star is seen from the whole country.
			float reach = over ? (float) Math.max(REACH, 3 * StarFury.of(star.view()).wave()) : (float) REACH + 6 * size;
			float near = 1 - StarShow.smooth((float) distance, over ? reach * 0.5F : (float) WHOLE + 2.5F * size, reach);
			ClientDome own_ = ClientDomes.at(star.view().anchor());
			near *= own_ == hall ? 1 : 1 - Math.max(shut, own_ == null ? 0 : 0.96F * own_.closed(partialTick));
			float quasar = star.jets(partialTick);
			if (quasar > 0 && own_ != hall) {
				near = Math.max(near, quasar * (1 - StarShow.smooth((float) distance, QUASAR_WHOLE, QUASAR_REACH)));
			}
			if (near <= 0) {
				continue;
			}
			StarShow show = StarShow.of(star, gameTime, partialTick);
			playing |= star.view().phase() != StarPhase.BURNING || star.sinceBirth(gameTime, partialTick) < Ignition.SETTLED;
			float arrived = arrived(star, gameTime, partialTick, distance);
			boolean eating = over && star.blown(gameTime, partialTick) < 0;
			float before = star.view().phase() == StarPhase.BURST ? LAST_DARK : BIRTH_DARK;
			dark = Math.max(dark, Math.max(show.dark(), before * (1 - arrived)) * near);
			float own = near * arrived * (show.light() + BEAM_LIGHT * PulsarBeams.passing(star, gameTime, partialTick, camera.pos)) * (star.view().asleep() ? 0.4F : 1);
			own += own * 0.35F * quasar;
			if (own > 0) {
				color.add(softened(show).lerp(BLAZE, star.white(partialTick)).lerp(DANGER, 0.45F * StarShow.alert(star, gameTime, partialTick)).mul(own));
				heat += show.heat() * own;
				weight += own;
				looming = Math.max(looming, StarShow.smooth(show.radius() / (float) Math.max(1, distance), 0.12F, 0.7F) * Math.min(1, own));
			}
			if (over && !eating) {
				StarFury fury = StarFury.of(star.view());
				float slow = (float) Collapse.slowness(fury);
				float real = star.blown(gameTime, partialTick);
				float age = real / slow;
				aftermath = star.view().stage() == StarStage.BLACK_HOLE ? VOID : BLOOD;
				boolean flashes = StarCues.flashesAllowed();
				white = Math.max(white, flashes ? near * ProtostarConfig.get().flashStrength() * StarShow.smooth(age, 0, 3) * (float) Math.exp(-age / 11) : 0);
				int second = Collapse.secondBlow(fury);
				if (flashes && second > 0 && real > second) {
					white = Math.max(white, 0.6F * near * ProtostarConfig.get().flashStrength() * StarShow.smooth(real, second, second + 3) * (float) Math.exp((second - real) / 9));
				}
				blood = Math.max(blood, near * StarShow.smooth(age, 3, flashes ? 24 : 70) * (1 - StarShow.smooth(age, 150, 270)));
			}
			StarShake.feel(star, show, gameTime, partialTick, camera);
		}
		StarShake.apply(camera, context.levelState().gameTime + partialTick);
		if (weight > 0) {
			color.div(weight);
			lastColor = color;
			lastHeat = heat / weight;
		}
		// The last show takes the day away for a minute, wherever the player is.
		float shade = Finale.shade(partialTick);
		dark = Math.max(dark, shade);
		context.levelState().skyRenderState.rainBrightness *= 1 - Math.min(1, shade * 1.25F);
		COMFORT.follow(gameTime + partialTick, weight, dark, StarCues.flashesAllowed(), ProtostarConfig.get().flashStrength());
		boolean moving = weight != COMFORT.light() || dark != COMFORT.dark();
		weight = COMFORT.light() * ProtostarConfig.get().starLight();
		dark = COMFORT.dark();
		// A light that fades keeps the colour it had.
		color = new Vector3f(lastColor);
		boolean touched = weight > 0.001F || dark > 0.001F || white > 0.001F || blood > 0.001F || shut > 0;
		if (!touched && !changed) {
			return;
		}
		if (playing || moving || shut > 0 || changed && !touched) {
			// The game only looks at its light once per tick: a flash needs better.
			lightmap.needsUpdate = true;
		}
		changed = touched;
		float shown = Math.min(1, weight) * Mth.lerp(night(), 0.2F, 1);
		float over = Math.max(0, weight - 1) * 0.35F;
		if (lightmap.needsUpdate) {
			float lit = 1 - dark;
			lightmap.skyFactor = (Mth.lerp(shown, skyFactor, Math.max(skyFactor, STAR_LIGHT)) + over) * lit;
			lightmap.blockFactor = blockFactor * (1 - 0.7F * dark);
			lightmap.skyLightColor = new Vector3f(skyLight).lerp(color, shown);
			lightmap.ambientColor = new Vector3f(ambient).mul(1 - 0.6F * dark);
			if (shut > 0) {
				Vector3f inside = hall.inside(partialTick);
				float strongest = Math.max(0.02F, Math.max(inside.x, Math.max(inside.y, inside.z)));
				lightmap.skyFactor = Mth.lerp(shut, lightmap.skyFactor, strongest * lit);
				lightmap.skyLightColor = new Vector3f(lightmap.skyLightColor).lerp(inside.div(strongest), shut);
				lightmap.ambientColor = new Vector3f(lightmap.ambientColor).mul(1 - 0.6F * shut);
			}
		}
		sky(context, camera, color, shown, Math.max(dark, 0.94F * shut), looming);
		if (white > 0.001F || blood > 0.001F) {
			burning(context, camera, white, blood);
		}
	}

	/**
	 * The first light, or the last one, comes with the wave that runs over the ground: until it is there, the world stays
	 * as dark as it was.
	 */
	private static float arrived(ClientStar star, long gameTime, float partialTick, double distance) {
		float since = switch (star.view().phase()) {
			case BURNING, ALARM -> star.sinceBirth(gameTime, partialTick);
			case BURST -> star.blown(gameTime, partialTick) < 0 ? Float.MAX_VALUE : star.blown(gameTime, partialTick);
			default -> Float.MAX_VALUE;
		};
		return StarShow.smooth(since, 0, Math.max(6, (float) distance / StarRenderer.SWEEP));
	}

	/** The colour of the star, hardly paler: gold on the grass under a dwarf, embers under a protostar. */
	private static Vector3f softened(StarShow show) {
		int heat = ARGB.linearLerp(show.glare(), StarTint.of(show.kind(), show.heat() - 0.03F), show.kind() == StarTint.GIANT ? BLUE_HOT : show.kind() == StarTint.PULSAR ? VIOLET_HOT : WHITE_HOT);
		Vector3f color = new Vector3f(ARGB.redFloat(heat), ARGB.greenFloat(heat), ARGB.blueFloat(heat));
		color.div(Math.max(0.2F, Math.max(color.x, Math.max(color.y, color.z))));
		// Pure blue would leave the grass black: under so much light, everything gets paler.
		return color.lerp(new Vector3f(1, 1, 1), show.kind() == StarTint.GIANT ? 0.42F : 0.12F);
	}

	/** The whole sky goes white, then the colour of blood, before the night comes back. */
	private static void burning(LevelExtractionContext context, CameraRenderState camera, float white, float blood) {
		if (camera.fogType != FogType.NONE) {
			return;
		}
		SkyRenderState sky = context.levelState().skyRenderState;
		Vector3f pale = new Vector3f(1, 0.95F, 0.84F);
		if (sky.skybox == DimensionType.Skybox.OVERWORLD && sky.skyColor != null) {
			sky.skyColor = new Vector3f(sky.skyColor).lerp(aftermath, 0.72F * blood).lerp(pale, white);
			sky.starBrightness *= (1 - 0.9F * blood) * (1 - white);
		}
		Vector4f fog = camera.fogData.color;
		camera.fogData.color = new Vector4f(new Vector3f(fog.x, fog.y, fog.z).lerp(aftermath, 0.8F * blood).lerp(pale, white), fog.w);
	}

	private static void sky(LevelExtractionContext context, CameraRenderState camera, Vector3f color, float shown, float dark, float looming) {
		if (camera.fogType != FogType.NONE) {
			return;
		}
		SkyRenderState sky = context.levelState().skyRenderState;
		// Under a giant, there is no sky left: only its glow.
		float dusk = (0.2F + 0.22F * looming) * shown * night();
		// Red smoke above an ember, but a plum sky above gold: brown would look dirty.
		Vector3f glow = new Vector3f(color).mul(new Vector3f(0.75F, 0.55F, 0.5F).lerp(new Vector3f(0.5F, 0.42F, 0.95F), StarShow.smooth(lastHeat, 0.34F, 0.54F)));
		if (sky.skybox == DimensionType.Skybox.OVERWORLD && sky.skyColor != null) {
			// Deep above, warm at the horizon: the night stays a night.
			sky.skyColor = new Vector3f(sky.skyColor).lerp(glow, dusk * (0.3F + 0.5F * looming)).mul(1 - dark);
			sky.starBrightness *= 1 - (0.55F + 0.35F * looming) * shown * (1 - dark);
			sky.starBrightness = Math.max(sky.starBrightness, 0.5F * dark);
		}
		Vector4f fog = camera.fogData.color;
		Vector3f far = new Vector3f(fog.x, fog.y, fog.z).lerp(glow, dusk).mul(1 - dark);
		camera.fogData.color = new Vector4f(far, fog.w);
	}
}
