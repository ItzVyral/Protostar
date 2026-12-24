package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.config.ProtostarConfig;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The two jets of a quasar. One leaves through the crown of the dome and goes up for ever, a blade of light that is seen from the whole
 * country; the other one falls on the console, that drinks it.
 */
final class QuasarJets {
	/** How far up it goes, in blocks: from there on, the night has eaten it. */
	private static final double SKY_LENGTH = 1_400;
	private static final int PIECES = 26;
	/** Half of its width at the hole, then at the crown, which it almost fills, then where it ends. */
	private static final double FOOT = 3.2;
	private static final double CROWN = 9.6;
	private static final double CROWN_AT = 75;
	private static final double TOP = 46;
	private static final double BELOW = 4.2;
	private static final double DRUNK = 1.7;
	/** From the anchor to where the console drinks. */
	private static final double CONSOLE = 1.6;
	/** From very far, it is never thinner than this part of its distance. */
	private static final double THINNEST = 0.0085;
	/** The air that it lights around itself, as many times wider. */
	private static final double AIR = 3.4;
	private static final float GRAIN = 0.5F;
	private static final int BLUE = 0xFF8FC7FF;

	private QuasarJets() {
	}

	static void draw(ClientStar star, long gameTime, float partialTick, float radius, CameraRenderState camera, PoseStack pose, SubmitNodeCollector collector) {
		// They grow out of the poles in half a second, and thin out when they die.
		float there = star.jets(partialTick);
		float bright = there * (ProtostarConfig.get().animations() ? StarComfort.flashing(0.5F, 0.95F) : 0.5F);
		if (bright <= 0) {
			return;
		}
		Vec3 middle = star.centre(gameTime, partialTick).subtract(camera.pos);
		Vec3 axis = star.axis(partialTick);
		float seconds = star.seconds(partialTick);
		float seed = Math.floorMod(star.view().seed(), 1_000) / 1_000F;
		float torn = star.torn(partialTick);
		// Past the end of the picture, everything is drawn closer and smaller, as the stars are.
		double far = middle.length() + SKY_LENGTH;
		double smaller = Math.min(1, camera.depthFar * 0.9 / far);
		double low = (star.centre(gameTime, partialTick).y - star.view().anchor().getY() - CONSOLE) / Math.max(0.5, axis.y);
		if (StarRenderer.simplified()) {
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> simple(matrix, buffer, middle, axis, low, bright, smaller));
			return;
		}
		collector.submitCustomGeometry(pose, StarPipelines.JET, (matrix, buffer) -> {
			Brush brush = new Brush(matrix, buffer, smaller, seconds, seed, torn);
			double high = SKY_LENGTH * Math.min(1, there * 1.6);
			brush.jet(middle, axis, high, bright, true, true);
			brush.jet(middle, axis, high, bright, true, false);
			brush.jet(middle, axis.scale(-1), low, bright * 0.9F, false, true);
			brush.jet(middle, axis.scale(-1), low, bright * 0.9F, false, false);
			brush.glare(middle, radius, bright);
		});
	}

	/** Half of the width of the upper one, at some distance from the hole. */
	private static double wide(double along) {
		return along < CROWN_AT ? Mth.lerp(Math.sqrt(along / CROWN_AT), FOOT, CROWN) : Mth.lerp((along - CROWN_AT) / (SKY_LENGTH - CROWN_AT), CROWN, TOP);
	}

	/** Whoever is close to it is not blinded for minutes: it thins out around the eyes. */
	private static float near(Vec3 point, double wide) {
		return 0.3F + 0.7F * StarShow.smooth((float) point.length(), (float) wide * 0.8F, (float) wide * 3.5F);
	}

	private record Brush(PoseStack.Pose pose, VertexConsumer buffer, double smaller, float seconds, float seed, float torn) {
		void jet(Vec3 from, Vec3 way, double length, float strength, boolean up, boolean air) {
			Vec3[] points = new Vec3[PIECES + 1];
			double[] places = new double[PIECES + 1];
			for (int piece = 0; piece <= PIECES; piece++) {
				double part = (double) piece / PIECES;
				// Short pieces first: this is where the eyes are.
				places[piece] = length * (up ? part * part : part);
				points[piece] = from.add(way.scale(places[piece]));
			}
			// The side of the ribbon is asked once for its whole length, from the point that passes closest to the eye: it never twists.
			Vec3 closest = from.add(way.scale(Math.clamp(-from.dot(way), 0, length)));
			Vec3 side = way.cross(closest.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : closest).normalize();
			for (int piece = 0; piece < PIECES; piece++) {
				double fromWide = half(points[piece], places[piece], length, up) * (air ? AIR : 1);
				double toWide = half(points[piece + 1], places[piece + 1], length, up) * (air ? AIR : 1);
				int fromColor = color(points[piece], places[piece] / length, fromWide, strength, up);
				int toColor = color(points[piece + 1], places[piece + 1] / length, toWide, strength, up);
				corner(points[piece].subtract(side.scale(fromWide)), fromColor, -1, places[piece], fromWide, air);
				corner(points[piece].add(side.scale(fromWide)), fromColor, 1, places[piece], fromWide, air);
				corner(points[piece + 1].add(side.scale(toWide)), toColor, 1, places[piece + 1], toWide, air);
				corner(points[piece + 1].subtract(side.scale(toWide)), toColor, -1, places[piece + 1], toWide, air);
			}
		}

		private static double half(Vec3 point, double along, double length, boolean up) {
			double wide = up ? wide(along) : Mth.lerp(StarShow.smooth((float) (along / length), 0.3F, 1), BELOW, DRUNK);
			return Math.max(wide, point.length() * THINNEST);
		}

		private static int color(Vec3 point, double part, double wide, float strength, boolean up) {
			float left = up ? 1 - StarShow.smooth((float) part, 0.25F, 1) : 1;
			return ARGB.color(Math.clamp(strength * left * near(point, wide), 0F, 1F), BLUE);
		}

		/** Around the hole itself. */
		void glare(Vec3 middle, float radius, float strength) {
			double size = Math.max(radius * 7.5, middle.length() * 0.05);
			Vec3 forward = middle.normalize();
			Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize().scale(size);
			Vec3 up = right.cross(forward).normalize().scale(size);
			// In the hall, one sees the hole and not a fog.
			float bright = strength * (0.10F + 0.75F * StarShow.smooth((float) middle.length(), radius * 5, radius * 22));
			int color = ARGB.color(Math.clamp(bright, 0F, 1F), BLUE);
			for (int corner = 0; corner < 4; corner++) {
				int x = corner == 1 || corner == 2 ? 1 : -1;
				int y = corner >= 2 ? 1 : -1;
				Vec3 place = middle.add(right.scale(x)).add(up.scale(y)).scale(smaller);
				buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(color).setUv(x, y).setUv1(1_000, 0).setUv2((int) (seed * 1_000), 0).setUv3(1, 1).setNormal(0, 1, 0).setLineWidth(seconds);
			}
		}

		private void corner(Vec3 at, int color, float across, double along, double wide, boolean air) {
			Vec3 place = at.scale(smaller);
			buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(color).setUv(across, (float) along).setUv1(air ? 2_000 : 0, Math.round(torn * 1_000)).setUv2((int) (seed * 1_000), 0)
					.setUv3((float) wide, GRAIN).setNormal(0, 1, 0).setLineWidth(seconds);
		}
	}

	/** Two crossed bands of plain light, for the simplified mode. */
	private static void simple(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, Vec3 axis, double low, float strength, double smaller) {
		for (int turn = 0; turn < 2; turn++) {
			Vec3 side = axis.cross(turn == 0 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1)).normalize();
			for (double[] layer : new double[][] {{1, 0.3}, {0.32, 0.85}}) {
				double[][] parts = {{0, CROWN_AT, FOOT, CROWN}, {CROWN_AT, SKY_LENGTH / 2, CROWN, TOP / 2}, {0, -low, BELOW, DRUNK}};
				for (double[] part : parts) {
					Vec3 a = middle.add(axis.scale(part[0]));
					Vec3 b = middle.add(axis.scale(part[1]));
					int tint = layer[0] == 1 ? BLUE : 0xFFF4F8FF;
					int from = ARGB.color((float) (strength * layer[1] * near(a, part[2])), tint);
					int to = ARGB.color(part[1] > CROWN_AT ? 0 : (float) (strength * layer[1] * near(b, part[3])), tint);
					int gone = ARGB.color(0, tint);
					for (int hand = -1; hand <= 1; hand += 2) {
						StarRenderer.quad(pose, buffer, a.scale(smaller), from, a.add(side.scale(hand * layer[0] * part[2])).scale(smaller), gone, b.add(side.scale(hand * layer[0] * part[3])).scale(smaller), gone, b.scale(smaller), to);
					}
				}
			}
		}
	}
}
