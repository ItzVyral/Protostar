package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.star.StarMesh;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarTint;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The hole of the slow machines: a black ball, a flat disc of tiles and the arch of light around the shadow, painted here
 * and not by the graphics card. It uses none of our shaders, so it also works where they do not.
 */
final class SimpleHole {
	private static final int SIDES = 96;
	private static final int ROWS = 14;
	private static final int ARCH = 64;
	/** In seconds, as in hole.glsl. */
	private static final float INNER_TURN = 8;
	private static final float PATTERN = 24;

	private SimpleHole() {
	}

	static void shadow(PoseStack.Pose pose, VertexConsumer buffer, HoleLook look, Vec3 middle) {
		float[] corners = StarMesh.ball(12);
		for (int corner = 0; corner < corners.length; corner += 3) {
			point(pose, buffer, middle.add(corners[corner] * look.radius(), corners[corner + 1] * look.radius(), corners[corner + 2] * look.radius()), look.white() ? 0xFFFBF7F0 : 0xFF000000);
		}
	}

	/** What a black hole burns, a white one pours out like milk. */
	private static int tint(HoleLook look, int color) {
		if (look.white()) {
			return ARGB.color(ARGB.alpha(color), ARGB.linearLerp(0.72F, color, 0xFFEAF0FF));
		}
		// Beyond 1, that of a quasar: as bright as before, but blue white.
		float quasar = Math.clamp(look.heat() - 1, 0F, 1F);
		return quasar <= 0 ? color : ARGB.color(ARGB.alpha(color), ARGB.linearLerp(quasar, color, ARGB.linearLerp(Math.min(1, 1.3F * ARGB.redFloat(color)), 0xFF2A4FD8, 0xFFFFFFFF)));
	}

	static void disc(PoseStack.Pose pose, VertexConsumer buffer, HoleLook look, Vec3 middle) {
		float there = Math.clamp(look.heat() / 0.1F, 0F, 1F) * look.shown();
		if (there <= 0) {
			return;
		}
		double grown = Math.log(HoleShape.DISC_OUTER / HoleShape.DISC_INNER) / ROWS;
		Vec3 axis = HoleShape.axis(look.seed());
		for (int row = 0; row < ROWS; row++) {
			float out = (row + 0.5F) / ROWS;
			float lit = 1 - Math.clamp((out - look.open() * 1.25F + 0.25F) / 0.25F, 0F, 1F);
			if (lit <= 0) {
				continue;
			}
			double near = look.radius() * HoleShape.DISC_INNER * Math.exp(row * grown);
			double far = near * Math.exp(grown);
			double speed = Mth.TWO_PI / INNER_TURN * Math.pow(HoleShape.DISC_INNER * look.radius() / near, 1.5);
			for (int side = 0; side < SIDES; side++) {
				double from = Mth.TWO_PI * side / SIDES + speed * look.time() % (Mth.TWO_PI / SIDES);
				double to = from + Mth.TWO_PI / SIDES;
				float grain = grain(side - (int) Math.floor(speed * look.time() / (Mth.TWO_PI / SIDES)), row, look);
				Vec3 place = HoleShape.onDisc(look.seed(), (from + to) / 2, 1);
				// What comes towards the eye is brighter than what runs away.
				float towards = (float) -axis.cross(place).dot(middle.normalize());
				float level = (0.16F + 0.7F * (1 - out) + 0.24F * grain + 0.2F * towards) * (0.52F + 0.48F * Math.min(1, look.heat() / 0.7F));
				float solid = there * lit * Math.clamp((1 - out) * 2.4F + 0.9F * grain, 0F, 1F);
				int color = tint(look, ARGB.color(solid, StarTint.of(StarTint.HOLE, Math.round(level * 14) / 14F)));
				point(pose, buffer, middle.add(HoleShape.onDisc(look.seed(), from, near)), color);
				point(pose, buffer, middle.add(HoleShape.onDisc(look.seed(), to, near)), color);
				point(pose, buffer, middle.add(HoleShape.onDisc(look.seed(), to, far)), color);
				point(pose, buffer, middle.add(HoleShape.onDisc(look.seed(), from, far)), color);
			}
		}
	}

	/** Between -0.5 and 0.5. The pattern goes round with its row, and changes without anybody seeing when. */
	private static float grain(int cell, int row, HoleLook look) {
		double angle = Mth.TWO_PI * cell / SIDES;
		double slow = look.time() * Mth.TWO_PI / (PATTERN * 5);
		return (float) (0.3 * Math.sin(angle * 3 + row * 1.7 + slow * 2) + 0.2 * Math.sin(angle * 7 - row * 2.3 + slow * 3) + 0.14 * Math.sin(angle * 17 + row * 4.1));
	}

	/** The far side of the disc, that the light brings above and below the shadow. */
	static void arches(PoseStack.Pose pose, VertexConsumer buffer, HoleLook look, Vec3 middle) {
		float there = Math.clamp(look.heat() / 0.2F, 0F, 1F) * look.shown() * look.open();
		if (there <= 0) {
			return;
		}
		Vec3 forward = middle.normalize();
		Vec3 axis = HoleShape.axis(look.seed());
		Vec3 up = axis.subtract(forward.scale(axis.dot(forward)));
		up = up.lengthSqr() < 1.0E-4 ? forward.cross(new Vec3(1, 0, 0)).normalize() : up.normalize();
		Vec3 right = forward.cross(up);
		// Only when the disc is seen from its side does its far half climb over the shadow.
		float side = (float) (1 - 0.75 * Math.abs(axis.dot(forward)));
		float[] rings = {1, 1.05F, 1.16F, 1.42F};
		float[] light = {0.25F, 1, 0.55F, 0};
		for (int ring = 0; ring < rings.length - 1; ring++) {
			for (int step = 0; step < ARCH; step++) {
				Vec3[] corners = new Vec3[4];
				int[] colors = new int[4];
				for (int corner = 0; corner < 4; corner++) {
					double angle = Mth.TWO_PI * (step + (corner == 1 || corner == 2 ? 1 : 0)) / ARCH;
					int edge = ring + (corner >= 2 ? 1 : 0);
					double high = Math.sin(angle);
					// The upper arch is the thick one.
					double wide = 1 + (rings[edge] - 1) * (high > 0 ? 1 + 0.5 * high * side : 1 - 0.55 * -high);
					corners[corner] = middle.add(right.scale(Math.cos(angle) * wide * look.radius())).add(up.scale(high * wide * look.radius()));
					float strong = light[edge] * there * (0.3F + 0.6F * side * (float) Math.abs(high));
					colors[corner] = tint(look, ARGB.color(Math.clamp(strong, 0F, 1F), StarTint.of(StarTint.HOLE, 0.42F + 0.38F * light[edge])));
				}
				for (int corner = 0; corner < 4; corner++) {
					point(pose, buffer, corners[corner], colors[corner]);
				}
			}
		}
	}

	private static void point(PoseStack.Pose pose, VertexConsumer buffer, Vec3 place, int color) {
		buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(color);
	}
}
