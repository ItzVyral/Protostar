package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.star.Pylons;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The violet light of the pylons: thin lines with sparks that run along them. All of it is added to what is behind. */
final class MagnetLines {
	private static final int MAGNETISM = 0x9D86FF;
	private static final int PALE = 0xE6DEFF;
	private static final int STEPS = 20;
	/** The lines close around the star at this many times its radius. */
	private static final float CAGE = 1.45F;

	private MagnetLines() {
	}

	/** One of the eight lines that hold a star: it rises from its pylon, bends, and closes around the star. */
	static void hold(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 tip, Vec3 middle, float radius, float strength, float seconds, float strain) {
		Vec3 outward = new Vec3(tip.x - middle.x, 0, tip.z - middle.z).normalize();
		Vec3 end = middle.add(outward.scale(radius * CAGE));
		Vec3 bend = new Vec3(end.x + outward.x * 2.5, Mth.lerp(0.78, tip.y, middle.y), end.z + outward.z * 2.5);
		Vec3 over = middle.add(outward.scale(radius * 0.9)).add(0, radius * CAGE, 0);
		Vec3 before = null;
		int steps = STEPS + 8;
		for (int step = 0; step <= steps; step++) {
			Vec3 point;
			if (step <= STEPS) {
				point = curve(tip, bend, end, (float) step / STEPS);
			} else {
				// It goes on over the star, and fades there.
				point = curve(end, end.add(0, radius * 0.9, 0), over, (float) (step - STEPS) / 8);
			}
			if (strain > 0.4F && step > 2) {
				point = point.add(0.25 * strain * Mth.sin(seconds * 23 + step * 1.9F), 0, 0.25 * strain * Mth.sin(seconds * 19 + step * 2.3F));
			}
			if (before != null) {
				float along = (float) step / steps;
				float alpha = strength * (step > STEPS ? 0.5F * (1 - (float) (step - STEPS) / 8) : 0.24F + 0.26F * along);
				float spark = spark(along * 3 - seconds * 0.5F);
				glow(pose, buffer, camera, before, point, 0.035F + 0.05F * spark, ARGB.color(Math.min(1, alpha + 0.5F * spark * strength), ARGB.linearLerp(spark, opaque(MAGNETISM), opaque(PALE))));
			}
			before = point;
		}
	}

	/** Straight to the middle, while the star is being born. */
	static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 tip, Vec3 middle, float strength, float age, boolean flowing) {
		float rush = Math.clamp((age - 200) / 240, 0F, 1F);
		int steps = 28;
		Vec3 before = tip;
		for (int step = 1; step <= steps; step++) {
			float along = (float) step / steps;
			Vec3 point = tip.lerp(middle, along);
			float spark = flowing ? spark(along * 4 - age * (0.03F + 0.035F * rush)) : 0;
			float width = 0.025F + 0.03F * rush + 0.11F * spark * (0.4F + 0.6F * rush);
			glow(pose, buffer, camera, before, point, width, ARGB.color(Math.min(1, strength * (0.4F + 0.25F * rush + 0.5F * spark)), ARGB.linearLerp(Math.max(spark, rush * 0.5F), opaque(MAGNETISM), opaque(PALE))));
			before = point;
		}
	}

	/** The ring from one head to the next, like a thread that hangs a little. */
	static void ring(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, BlockPos anchor, int pylon, float strength, float seconds) {
		Vec3 from = Pylons.tip(anchor, pylon);
		Vec3 to = Pylons.tip(anchor, (pylon + 1) % Pylons.COUNT);
		Vec3 centre = Vec3.atBottomCenterOf(anchor);
		Vec3 half = from.lerp(to, 0.5);
		Vec3 bend = half.add(half.subtract(centre).multiply(1, 0, 1).normalize().scale(1.9));
		Vec3 before = from;
		for (int step = 1; step <= 10; step++) {
			float along = step / 10F;
			Vec3 point = curve(from, bend, to, along);
			float spark = spark(pylon + along - seconds * 0.6F);
			glow(pose, buffer, camera, before, point, 0.03F + 0.04F * spark, ARGB.color(Math.min(1, strength * (0.3F + 0.6F * spark)), ARGB.linearLerp(spark, opaque(MAGNETISM), opaque(PALE))));
			before = point;
		}
	}

	private static int opaque(int color) {
		return 0xFF000000 | color;
	}

	/** One spark for each unit, with a short tail. */
	private static float spark(float place) {
		float t = place - (float) Math.floor(place);
		return t > 0.8F ? (t - 0.8F) * 5 * (t > 0.96F ? (1 - t) * 25 : 1) : 0;
	}

	private static Vec3 curve(Vec3 from, Vec3 bend, Vec3 to, float t) {
		return from.lerp(bend, t).lerp(bend.lerp(to, t), t);
	}

	/** A line that is bright in the middle and soft on its sides, turned towards the camera. */
	private static void glow(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 from, Vec3 to, float width, int color) {
		Vec3 a = from.subtract(camera);
		Vec3 b = to.subtract(camera);
		Vec3 side = b.subtract(a).cross(a).normalize();
		Vec3 core = side.scale(width);
		Vec3 soft = side.scale(width * 4.5);
		int gone = ARGB.color(0, color);
		int dim = ARGB.color(ARGB.alphaFloat(color) * 0.3F, color);
		StarRenderer.quad(pose, buffer, a.subtract(core), color, a.add(core), color, b.add(core), color, b.subtract(core), color);
		StarRenderer.quad(pose, buffer, a.add(core), dim, a.add(soft), gone, b.add(soft), gone, b.add(core), dim);
		StarRenderer.quad(pose, buffer, a.subtract(core), dim, a.subtract(soft), gone, b.subtract(soft), gone, b.subtract(core), dim);
	}
}
