package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.IntFunction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The shapes of light that the stars lend to what flies around them: a soft ball, and a tail that thins out behind it. */
public final class StellarLight {
	private static final int SIDES = 10;

	private StellarLight() {
	}

	/** A round glow that faces the camera. {@code center} is seen from the camera. */
	public static void glow(PoseStack.Pose pose, VertexConsumer buffer, Vec3 center, double radius, int color, float strength) {
		Vec3 forward = center.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : center.normalize();
		Vec3 right = forward.cross(Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(forward);
		int hot = ARGB.color(Math.clamp(strength, 0F, 1F), color);
		int warm = ARGB.color(Math.clamp(strength * 0.35F, 0F, 1F), color);
		int gone = ARGB.color(0, color);
		for (int side = 0; side < SIDES; side++) {
			Vec3 a = right.scale(Mth.cos(Mth.TWO_PI * side / SIDES)).add(up.scale(Mth.sin(Mth.TWO_PI * side / SIDES)));
			Vec3 b = right.scale(Mth.cos(Mth.TWO_PI * (side + 1) / SIDES)).add(up.scale(Mth.sin(Mth.TWO_PI * (side + 1) / SIDES)));
			Shapes3D.lightQuad(pose, buffer, center, hot, center, hot, center.add(b.scale(radius * 0.4)), warm, center.add(a.scale(radius * 0.4)), warm);
			Shapes3D.lightQuad(pose, buffer, center.add(a.scale(radius * 0.4)), warm, center.add(b.scale(radius * 0.4)), warm, center.add(b.scale(radius)), gone, center.add(a.scale(radius)), gone);
		}
	}

	/** @param points from the head to the end, all seen from the camera. The first one missing ends the tail */
	public static void tail(PoseStack.Pose pose, VertexConsumer buffer, int count, IntFunction<Vec3> points, double width, int color, float strength) {
		Vec3 before = points.apply(0);
		for (int step = 1; step < count && before != null; step++) {
			Vec3 point = points.apply(step);
			if (point == null) {
				return;
			}
			Vec3 along = point.subtract(before);
			if (along.lengthSqr() > 1.0E-6) {
				float from = 1 - (float) (step - 1) / (count - 1);
				float to = 1 - (float) step / (count - 1);
				Vec3 side = along.cross(before).normalize();
				Vec3 a = side.scale(width * from);
				Vec3 b = side.scale(width * to);
				int bright = ARGB.color(strength * from * from, color);
				int next = ARGB.color(strength * to * to, color);
				int gone = ARGB.color(0, color);
				Shapes3D.lightQuad(pose, buffer, before, bright, before.add(a), gone, point.add(b), gone, point, next);
				Shapes3D.lightQuad(pose, buffer, before, bright, before.subtract(a), gone, point.subtract(b), gone, point, next);
			}
			before = point;
		}
	}

	/** A band of light between two rings lying flat, for the shocks and the targets. */
	public static void ring(PoseStack.Pose pose, VertexConsumer buffer, IntFunction<Vec3> inner, int innerColor, IntFunction<Vec3> outer, int outerColor, int sides) {
		for (int side = 0; side < sides; side++) {
			int next = (side + 1) % sides;
			Shapes3D.lightQuad(pose, buffer, inner.apply(side), innerColor, inner.apply(next), innerColor, outer.apply(next), outerColor, outer.apply(side), outerColor);
		}
	}
}
