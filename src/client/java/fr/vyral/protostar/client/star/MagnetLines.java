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
	private static final int DANGER = 0xFF5A36;
	private static final int STEPS = 20;
	/** The lines close around the star at this many times its radius. */
	private static final float CAGE = 1.45F;

	private MagnetLines() {
	}

	/** One of the eight lines that hold a star: it rises from its pylon along the star, and joins the seven others above it. */
	static void hold(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 tip, Vec3 middle, float radius, float strength, float seconds, float strain, float alert) {
		Vec3 outward = new Vec3(tip.x - middle.x, 0, tip.z - middle.z).normalize();
		Vec3 end = middle.add(outward.scale(radius * CAGE));
		// Straight up on both sides of the widest point, so that the two curves are only one.
		Vec3 bend = end.add(0, -0.45 * (middle.y - tip.y), 0);
		Vec3 top = middle.add(0, radius * CAGE, 0);
		// Around a giant they are cables, not threads.
		float thick = Math.max(1, radius / 7);
		Vec3 before = null;
		float lastWidth = 0.03F * thick;
		int lastColor = tint(0.24F * strength, 0, alert);
		int steps = STEPS + 8;
		for (int step = 0; step <= steps; step++) {
			Vec3 point;
			if (step <= STEPS) {
				point = curve(tip, bend, end, (float) step / STEPS);
			} else {
				point = curve(end, end.add(0, radius * CAGE, 0), top, (float) (step - STEPS) / 8);
			}
			if (strain > 0.4F && step > 2) {
				point = point.add(0.25 * strain * Mth.sin(seconds * 23 + step * 1.9F), 0, 0.25 * strain * Mth.sin(seconds * 19 + step * 2.3F));
			}
			if (before != null) {
				float along = (float) step / steps;
				float alpha = strength * (step > STEPS ? 0.5F - 0.35F * (step - STEPS) / 8 : 0.24F + 0.26F * along);
				float spark = spark(along * 3 - seconds * 0.5F);
				float width = (0.035F + 0.045F * spark) * (1 + (thick - 1) * along);
				int color = tint(alpha + 0.5F * spark * Math.min(1, alpha * 3), spark, alert);
				glow(pose, buffer, camera, before, point, lastWidth, width, lastColor, color);
				lastWidth = width;
				lastColor = color;
			}
			before = point;
		}
	}

	/** Straight to the middle, while the star is being born. */
	static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 tip, Vec3 middle, float strength, float age, boolean flowing) {
		float rush = Math.clamp((age - 200) / 240, 0F, 1F);
		int steps = 40;
		Vec3 before = tip;
		float lastWidth = 0.02F;
		int lastColor = tint(0.3F * strength, 0, 0);
		for (int step = 1; step <= steps; step++) {
			float along = (float) step / steps;
			Vec3 point = tip.lerp(middle, along);
			float spark = flowing ? spark(along * 4 - age * (0.03F + 0.035F * rush)) : 0;
			float width = 0.025F + 0.03F * rush + 0.11F * spark * (0.4F + 0.6F * rush);
			int color = tint(strength * (0.4F + 0.25F * rush + 0.5F * spark), Math.max(spark, rush * 0.5F), 0);
			glow(pose, buffer, camera, before, point, lastWidth, width, lastColor, color);
			before = point;
			lastWidth = width;
			lastColor = color;
		}
	}

	/** The ring from one head to the next, like a thread that hangs a little. */
	static void ring(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, BlockPos anchor, int pylon, float strength, float seconds, float alert) {
		Vec3 from = Pylons.tip(anchor, pylon);
		Vec3 to = Pylons.tip(anchor, (pylon + 1) % Pylons.COUNT);
		Vec3 centre = Vec3.atBottomCenterOf(anchor);
		Vec3 half = from.lerp(to, 0.5);
		Vec3 bend = half.add(half.subtract(centre).multiply(1, 0, 1).normalize().scale(1.9));
		Vec3 before = from;
		float lastWidth = 0;
		int lastColor = 0;
		for (int step = 0; step <= 16; step++) {
			float along = step / 16F;
			Vec3 point = curve(from, bend, to, along);
			float spark = spark(pylon + along - seconds * 0.6F);
			float width = 0.03F + 0.035F * spark;
			int color = tint(strength * (0.3F + 0.6F * spark), spark, alert);
			if (step > 0) {
				glow(pose, buffer, camera, before, point, lastWidth, width, lastColor, color);
			}
			before = point;
			lastWidth = width;
			lastColor = color;
		}
	}

	private static int tint(float alpha, float pale, float alert) {
		return ARGB.color(Math.clamp(alpha, 0F, 1F), ARGB.linearLerp(0.8F * alert, ARGB.linearLerp(pale, 0xFF000000 | MAGNETISM, 0xFF000000 | PALE), 0xFF000000 | DANGER));
	}

	/** One spark for each unit: a bright head, and a tail that fades behind it. */
	private static float spark(float place) {
		float t = place - (float) Math.floor(place);
		return t < 0.55F ? 0 : t < 0.93F ? Mth.square((t - 0.55F) / 0.38F) : (1 - t) / 0.07F;
	}

	private static Vec3 curve(Vec3 from, Vec3 bend, Vec3 to, float t) {
		return from.lerp(bend, t).lerp(bend.lerp(to, t), t);
	}

	/** A line that is bright in the middle and soft on its sides, turned towards the camera. */
	private static void glow(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 from, Vec3 to, float widthFrom, float widthTo, int colorFrom, int colorTo) {
		Vec3 a = from.subtract(camera);
		Vec3 b = to.subtract(camera);
		Vec3 side = b.subtract(a).cross(a).normalize();
		Vec3 coreA = side.scale(widthFrom);
		Vec3 coreB = side.scale(widthTo);
		Vec3 softA = side.scale(widthFrom * 4.5);
		Vec3 softB = side.scale(widthTo * 4.5);
		int goneA = ARGB.color(0, colorFrom);
		int goneB = ARGB.color(0, colorTo);
		int dimA = ARGB.color(ARGB.alphaFloat(colorFrom) * 0.3F, colorFrom);
		int dimB = ARGB.color(ARGB.alphaFloat(colorTo) * 0.3F, colorTo);
		StarRenderer.quad(pose, buffer, a.subtract(coreA), colorFrom, a.add(coreA), colorFrom, b.add(coreB), colorTo, b.subtract(coreB), colorTo);
		StarRenderer.quad(pose, buffer, a.add(coreA), dimA, a.add(softA), goneA, b.add(softB), goneB, b.add(coreB), dimB);
		StarRenderer.quad(pose, buffer, a.subtract(coreA), dimA, a.subtract(softA), goneA, b.subtract(softB), goneB, b.subtract(coreB), dimB);
	}
}
