package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/** Straight light in the air, with waves of brightness that run along it to say where it goes. */
public final class LightBeams {
	private static final double PIECE = 1.5;

	private LightBeams() {
	}

	/** @param alpha how bright the middle of the beam is, between 0 and 1 */
	public static void beam(SubmitNodeCollector collector, Vec3 camera, Vec3 from, Vec3 to, float width, int color, float alpha, float time) {
		double length = from.distanceTo(to);
		int pieces = Math.clamp((int) (length / PIECE), 1, 48);
		collector.submitCustomGeometry(new PoseStack(), StarPipelines.LIGHT, (matrix, buffer) -> {
			Vec3 before = from.subtract(camera);
			float lastWave = wave(0, time);
			for (int piece = 1; piece <= pieces; piece++) {
				Vec3 point = from.lerp(to, (double) piece / pieces).subtract(camera);
				float nextWave = wave((float) (length * piece / pieces), time);
				segment(matrix, buffer, before, point, width, color, alpha * (0.6F + 0.4F * lastWave), alpha * (0.6F + 0.4F * nextWave));
				before = point;
				lastWave = nextWave;
			}
		});
	}

	private static float wave(float along, float time) {
		float place = along / 6 - time * 0.06F;
		float t = place - (float) Math.floor(place);
		return t * t;
	}

	private static void segment(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, float width, int color, float alphaFrom, float alphaTo) {
		Vec3 side = to.subtract(from).cross(from).normalize();
		Vec3 core = side.scale(width);
		Vec3 soft = side.scale(width * 3.5);
		int bright = ARGB.color(alphaFrom, ARGB.linearLerp(0.2F, color, -1));
		int brightTo = ARGB.color(alphaTo, ARGB.linearLerp(0.2F, color, -1));
		int dim = ARGB.color(alphaFrom * 0.45F, color);
		int dimTo = ARGB.color(alphaTo * 0.45F, color);
		int gone = ARGB.color(0, color);
		StarRenderer.quad(pose, buffer, from.subtract(core), bright, from.add(core), bright, to.add(core), brightTo, to.subtract(core), brightTo);
		StarRenderer.quad(pose, buffer, from.add(core), dim, from.add(soft), gone, to.add(soft), gone, to.add(core), dimTo);
		StarRenderer.quad(pose, buffer, from.subtract(core), dim, from.subtract(soft), gone, to.subtract(soft), gone, to.subtract(core), dimTo);
	}
}
