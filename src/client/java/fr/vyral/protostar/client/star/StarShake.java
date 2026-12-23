package fr.vyral.protostar.client.star;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

/** The ground that trembles. Only the picture moves: where the player aims does not change. */
public final class StarShake {
	private static final float MOST_DEGREES = 0.6F;
	private static final double FELT = 128;
	private static float strength;

	private StarShake() {
	}

	/** One shock from something else than a star, between 0 and 1. It obeys the same option. */
	public static void jolt(float shock) {
		strength = Math.max(strength, Math.clamp(shock, 0F, 1F));
	}

	static void feel(ClientStar star, StarShow show, long gameTime, float partialTick, CameraRenderState camera) {
		double distance = star.view().centre().distanceTo(camera.pos);
		boolean over = star.view().phase() == StarPhase.BURST;
		double range = over ? Math.max(FELT, StarFury.of(star.view()).wave() * 1.2) : FELT + 2 * star.view().radius();
		if (distance > range) {
			return;
		}
		float age = star.age(gameTime, partialTick);
		float felt = 0;
		if (star.view().phase() == StarPhase.IGNITING) {
			felt = age >= Ignition.SILENCE ? 0 : 0.3F * StarShow.smooth(age, Ignition.CONVERGENCE, Ignition.SILENCE);
		} else if (star.view().phase() == StarPhase.ALARM) {
			// The ground starts to tremble under a big one, long before the end.
			float gone = star.view().asleep() ? 0 : age / StarBalance.ALARM_TICKS;
			felt = 0.3F * gone * gone * (float) Math.min(1.6, StarFury.of(star.view()).scale());
		} else if (star.view().phase() == StarPhase.TURNING) {
			float since = age - StarShow.wave(star) - (float) distance / StarCues.SOUND_SPEED;
			felt = since >= 0 ? 0.8F * (1 - StarShow.smooth(since, 0, 60)) : 0;
		} else if (star.view().phase() == StarPhase.DEVOURING) {
			float since = age % Collapse.GULP;
			felt = 0.22F + 0.6F * StarShow.smooth(since, 0, 4) * (float) Math.exp(-since / 12);
		} else if (star.view().phase() == StarPhase.COLLAPSING) {
			felt = age >= Collapse.TICKS - Collapse.HELD ? 0 : 0.25F + 0.75F * age / Collapse.TICKS;
		} else if (star.view().phase() == StarPhase.BURST) {
			// Nothing in the mod shakes more: a blow when the wave passes, then the ground that grumbles.
			float since = star.blown(gameTime, partialTick) - (float) distance / StarRenderer.SWEEP;
			if (star.blown(gameTime, partialTick) < 0) {
				felt = age < Collapse.HOLE_EATS ? 0.8F * (1 - age / Collapse.HOLE_EATS) : 0;
			} else if (since >= 0) {
				felt = Math.clamp(1.4F + 1.5F * (float) StarFury.of(star.view()).scale(), 1.4F, 4) * (float) Math.exp(-since / 26) + 0.45F * (float) Math.exp(-since / (110 * (float) Collapse.slowness(StarFury.of(star.view()))));
				int second = Collapse.secondBlow(StarFury.of(star.view()));
				if (second > 0 && since > second) {
					felt += 2.6F * (float) Math.exp((second - since) / 34);
				}
			}
		} else {
			// The shock of the birth arrives with its noise.
			float since = star.sinceBirth(gameTime, partialTick) - (float) distance / StarCues.SOUND_SPEED;
			if (since >= 0) {
				felt = 1 - StarShow.smooth(since, 0, 70);
			}
		}
		strength = Math.max(strength, felt * (float) (1 - 0.7 * distance / range));
	}

	static void apply(CameraRenderState camera, float time) {
		float degrees = strength * MOST_DEGREES * ProtostarConfig.get().shakes();
		strength = 0;
		if (degrees <= 0.001F || !ProtostarConfig.get().animations()) {
			return;
		}
		float x = Mth.sin(time * 2.9F) * 0.6F + Mth.sin(time * 4.7F + 1) * 0.4F;
		float z = Mth.sin(time * 3.7F + 2) * 0.6F + Mth.sin(time * 5.3F) * 0.4F;
		camera.viewRotationMatrix.rotateLocalX(x * degrees * Mth.DEG_TO_RAD).rotateLocalZ(z * degrees * Mth.DEG_TO_RAD);
	}
}
