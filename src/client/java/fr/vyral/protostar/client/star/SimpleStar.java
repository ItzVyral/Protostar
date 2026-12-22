package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.star.StarTint;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The star of the slow machines: the same ball cut into plain tiles, painted here and not by the graphics card. It uses
 * none of our shaders, so it also works where they do not.
 */
final class SimpleStar {
	private static final int TILES = 9;
	private static final int RAYS = 32;

	private SimpleStar() {
	}

	static void surface(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius) {
		float[] ball = StarMesh.ball(TILES);
		StarLook.Turn turn = look.turn();
		Vec3 eye = middle.normalize().scale(-1);
		float ember = look.kind() == StarTint.HEAT ? 1 - StarShow.smooth(look.heat(), 0.34F, 0.54F) : 0;
		for (int at = 0; at < ball.length; at += 12) {
			Vec3 own = new Vec3(ball[at] + ball[at + 6], ball[at + 1] + ball[at + 7], ball[at + 2] + ball[at + 8]).normalize();
			Vec3 facing = turn.toWorld(own);
			int color = ARGB.opaque(color(look, own, (float) Math.max(0, facing.dot(eye)), ember));
			for (int corner = 0; corner < 4; corner++) {
				Vec3 place = turn.toWorld(new Vec3(ball[at + corner * 3], ball[at + corner * 3 + 1], ball[at + corner * 3 + 2]))
						.scale(radius * StarMesh.swell(look, ball[at + corner * 3], ball[at + corner * 3 + 1], ball[at + corner * 3 + 2])).add(middle);
				buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(color);
			}
		}
	}

	private static int color(StarLook look, Vec3 own, float facing, float ember) {
		double t = look.time() * Mth.TWO_PI / 150;
		double shift = look.seedShort() * 0.1;
		double wide = wave(own, 2.1, shift + 2 * Math.sin(t), 2 * Math.cos(t));
		double fine = wave(own, 5.3, shift - 3 * Math.cos(t), 3 * Math.sin(t));
		// Cracks where the waves cross zero, on an ember. Grains everywhere, on a golden star.
		double cracked = Math.abs(wide + fine * 0.5) < 0.16 + 0.1 * look.strain() ? 0.24 : -0.13 + 0.04 * fine;
		double grains = 0.09 * fine + 0.1 * wide;
		// A pulsar is almost smooth, a giant is made of large and slow cells.
		double rough = look.kind() == StarTint.PULSAR ? 0.4 : look.kind() == StarTint.GIANT ? 1.7 : 1;
		double level = look.heat() + rough * Mth.lerp(ember, grains, cracked) - (look.kind() == StarTint.GIANT ? 0.42 : 0.24) * Math.pow(1 - facing, 2.2);
		int color = StarTint.of(look.kind(), Math.round(level * 14) / 14F);
		int meal = look.meal();
		if (meal >>> 24 > 0) {
			double reach = own.dot(look.mealSide()) + fine * 0.15;
			float edge = Mth.lerp((meal >>> 24) / 255F, 1.05F, 0.5F);
			color = ARGB.linearLerp(Math.clamp((float) (reach - edge) * 5, 0F, 1F), color, ARGB.opaque(meal));
		}
		return ARGB.linearLerp(look.glare(), color, 0xFFFFFFFF);
	}

	private static double wave(Vec3 p, double scale, double a, double b) {
		double x = p.x * scale + a;
		double y = p.y * scale + b;
		double z = p.z * scale - a;
		return (Math.sin(x + 1.7 * Math.sin(y * 1.3)) + Math.sin(y + 1.9 * Math.sin(z * 1.2)) + Math.sin(z + 1.6 * Math.sin(x * 1.4))) / 3;
	}

	/** Rings of light that fade towards the outside. */
	static void halo(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius, float size, float strength, float reach, float violet) {
		Vec3 forward = middle.normalize();
		Vec3 right = forward.cross(Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(forward);
		float[] rings = {0.96F, 1.12F, 1.4F, 2, 3};
		float[] light = {0.75F, 0.42F, 0.2F * (0.4F + 0.6F * reach), 0.08F * reach, 0};
		int near = ARGB.linearLerp(violet, StarTint.of(look.kind(), look.heat() + 0.04F), 0xFF9D86FF);
		int far = ARGB.linearLerp(violet, StarTint.of(look.kind(), Math.min(look.heat() - 0.1F, 0.5F)), 0xFF9D86FF);
		for (int ring = 0; ring < rings.length - 1; ring++) {
			int inner = ARGB.color(Math.clamp(light[ring] * strength, 0F, 1F), ring == 0 ? near : far);
			int outer = ARGB.color(Math.clamp(light[ring + 1] * strength, 0F, 1F), far);
			for (int ray = 0; ray < RAYS; ray++) {
				float from = Mth.TWO_PI * ray / RAYS;
				float to = Mth.TWO_PI * (ray + 1) / RAYS;
				float a = (1 + (rings[ring] - 1) * size) * radius;
				float b = (1 + (rings[ring + 1] - 1) * size) * radius;
				StarRenderer.quad(pose, buffer, around(middle, right, up, from, a), inner, around(middle, right, up, to, a), inner,
						around(middle, right, up, to, b), outer, around(middle, right, up, from, b), outer);
			}
		}
	}

	private static Vec3 around(Vec3 middle, Vec3 right, Vec3 up, float angle, float radius) {
		return middle.add(right.scale(Mth.cos(angle) * radius)).add(up.scale(Mth.sin(angle) * radius));
	}
}
