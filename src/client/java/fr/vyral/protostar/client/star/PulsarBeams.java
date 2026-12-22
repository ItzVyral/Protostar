package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Rhythm;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The two beams of a pulsar, opposite to each other: one sweeps the land like that of a lighthouse, the other one the sky.
 * Everybody works them out from the time, so nothing is sent for them, and the lenses feel the very same beam.
 */
public final class PulsarBeams {
	/** Under the horizon for the lower one, over it for the other. */
	private static final double SLOPE = Math.toRadians(40);
	private static final double GROUND_LENGTH = 64;
	private static final double SKY_LENGTH = 160;
	private static final int PIECES = 10;
	private static final int SPOT_SIDES = 20;
	/** From here on the beams of a new pulsar have found their pace. */
	private static final float SPUN_UP = 140;

	private PulsarBeams() {
	}

	/** Which way the lower beam points. While the star changes or dies, they are not the ones that the lenses wait for. */
	static Vec3 direction(ClientStar star, long gameTime, float partialTick) {
		StarView view = star.view();
		double age = star.age(gameTime, partialTick);
		double angle;
		double slope = SLOPE;
		if (view.phase() == StarPhase.TURNING) {
			double since = age - StarShow.PULSAR_FLASH;
			// Slow at first, then as fast as it will be.
			angle = Mth.TWO_PI * since * since / (2 * SPUN_UP * Rhythm.period(0));
		} else {
			angle = Math.toRadians(Rhythm.angle(gameTime + partialTick, view.motion().beat(), view.period()));
			if (view.phase() == StarPhase.COLLAPSING || view.phase() == StarPhase.ALARM) {
				// Nothing holds them any more: they whip the land.
				double wild = view.phase() == StarPhase.ALARM ? 0.12 : 0.25 + 1.1 * age / Collapse.TICKS;
				angle += wild * Math.sin(age * 0.23) + wild * 0.6 * Math.sin(age * 0.41 + 1);
				slope += 0.45 * wild * Math.sin(age * 0.31 + 2);
			}
		}
		return new Vec3(Math.sin(angle) * Math.cos(slope), -Math.sin(slope), -Math.cos(angle) * Math.cos(slope));
	}

	private static boolean shown(ClientStar star, long gameTime, float partialTick) {
		StarView view = star.view();
		return switch (view.phase()) {
			case BURNING, ALARM, COLLAPSING -> view.stage() == StarStage.PULSAR;
			case TURNING -> view.motion().next() == StarStage.PULSAR && star.age(gameTime, partialTick) > StarShow.PULSAR_FLASH;
			default -> false;
		};
	}

	/** @param pixels how big the star itself looks: from very far, one thread is enough */
	static void draw(ClientStar star, StarShow show, long gameTime, float partialTick, float pixels, Vec3 camera, Frustum frustum, ClientLevel level, PoseStack pose, SubmitNodeCollector collector) {
		if (!shown(star, gameTime, partialTick)) {
			return;
		}
		boolean calm = !StarCues.flashesAllowed() || !ProtostarConfig.get().animations();
		Vec3 middle = star.centre(gameTime, partialTick);
		Vec3 low = direction(star, gameTime, partialTick);
		double length = toGround(level, middle, low);
		Vec3 end = middle.add(low.scale(length));
		Vec3 top = middle.subtract(low.scale(SKY_LENGTH));
		float strength = (star.view().asleep() ? 0.35F : 1) * (calm ? 0.45F : 0.85F) * (star.view().phase() == StarPhase.COLLAPSING ? 1 : Math.min(1, show.beams()));
		int violet = StarTint.of(StarTint.PULSAR, 0.55F);
		if (frustum.isVisible(new AABB(middle, end).inflate(3))) {
			// The spot only lies on the ground that the beam really reaches.
			boolean lands = length < GROUND_LENGTH;
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
				beam(matrix, buffer, middle, end, camera, 2.6, violet, strength * near(camera, middle, end), lands ? 0.5F : 0, pixels);
				if (lands && pixels >= 4) {
					spot(matrix, buffer, level, end, low, camera, violet, strength);
				}
			});
		}
		if (frustum.isVisible(new AABB(middle, top).inflate(6))) {
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> beam(matrix, buffer, middle, top, camera, 6, violet, strength * near(camera, middle, top), 0, pixels));
		}
	}

	/** Whoever stands in the beam is not blinded: it thins out around the eyes. */
	private static float near(Vec3 camera, Vec3 from, Vec3 to) {
		Vec3 along = to.subtract(from);
		double t = Math.clamp(camera.subtract(from).dot(along) / along.lengthSqr(), 0, 1);
		return 0.25F + 0.75F * StarShow.smooth((float) camera.distanceTo(from.add(along.scale(t))), 1.5F, 7);
	}

	private static double toGround(ClientLevel level, Vec3 from, Vec3 way) {
		for (double length = 4; length < GROUND_LENGTH; length += 1.5) {
			Vec3 point = from.add(way.scale(length));
			if (level.hasChunk(Mth.floor(point.x) >> 4, Mth.floor(point.z) >> 4) && point.y <= level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(point.x), Mth.floor(point.z))) {
				return length;
			}
		}
		return GROUND_LENGTH;
	}

	/** Thin at the star, wider and wider: a white thread inside a violet cone. */
	private static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, Vec3 camera, double wide, int color, float strength, float left, float pixels) {
		Vec3 way = to.subtract(from);
		int pieces = pixels < 12 ? 3 : PIECES;
		for (int piece = 0; piece < pieces; piece++) {
			double t = (double) piece / pieces;
			double u = (double) (piece + 1) / pieces;
			Vec3 a = from.add(way.scale(t)).subtract(camera);
			Vec3 b = from.add(way.scale(u)).subtract(camera);
			float lightA = strength * (float) Mth.lerp(t, 1, left);
			// It melts into its own spot on the ground.
			float lightB = piece == pieces - 1 ? 0 : strength * (float) Mth.lerp(u, 1, left);
			band(pose, buffer, a, b, way, 0.35 + (wide - 0.35) * t, 0.35 + (wide - 0.35) * u, ARGB.color(0.42F * lightA, color), ARGB.color(0.42F * lightB, color));
			band(pose, buffer, a, b, way, 0.12 + wide * 0.3 * t, 0.12 + wide * 0.3 * u, ARGB.color(0.8F * lightA, 0xFFF1ECFF), ARGB.color(0.8F * lightB, 0xFFF1ECFF));
		}
	}

	private static void band(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 b, Vec3 way, double halfA, double halfB, int colorA, int colorB) {
		Vec3 sideA = way.cross(a).normalize().scale(halfA);
		Vec3 sideB = way.cross(b).normalize().scale(halfB);
		int goneA = ARGB.color(0, colorA);
		int goneB = ARGB.color(0, colorB);
		StarRenderer.quad(pose, buffer, a, colorA, a.add(sideA), goneA, b.add(sideB), goneB, b, colorB);
		StarRenderer.quad(pose, buffer, a, colorA, a.subtract(sideA), goneA, b.subtract(sideB), goneB, b, colorB);
	}

	/** An ellipse of light that runs over the ground, drawn out in the direction of the beam. */
	private static void spot(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, Vec3 end, Vec3 way, Vec3 camera, int color, float strength) {
		Vec3 along = way.multiply(1, 0, 1).normalize();
		Vec3 aside = new Vec3(-along.z, 0, along.x);
		Vec3 middle = grounded(level, end.x, end.z, end.y).subtract(camera);
		int hot = ARGB.color(0.75F * strength, 0xFFE9E2FF);
		int warm = ARGB.color(0.38F * strength, color);
		int gone = ARGB.color(0, color);
		Vec3[] inner = new Vec3[SPOT_SIDES];
		Vec3[] outer = new Vec3[SPOT_SIDES];
		for (int side = 0; side < SPOT_SIDES; side++) {
			double angle = Mth.TWO_PI * side / SPOT_SIDES;
			Vec3 out = along.scale(Math.cos(angle) * 4.4).add(aside.scale(Math.sin(angle) * 2.7));
			inner[side] = grounded(level, end.x + out.x * 0.5, end.z + out.z * 0.5, end.y).subtract(camera);
			outer[side] = grounded(level, end.x + out.x * 1.5, end.z + out.z * 1.5, end.y).subtract(camera);
		}
		for (int side = 0; side < SPOT_SIDES; side++) {
			int next = (side + 1) % SPOT_SIDES;
			StarRenderer.quad(pose, buffer, middle, hot, middle, hot, inner[next], warm, inner[side], warm);
			StarRenderer.quad(pose, buffer, inner[side], warm, inner[next], warm, outer[next], gone, outer[side], gone);
		}
	}

	private static Vec3 grounded(ClientLevel level, double x, double z, double y) {
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		return new Vec3(x, (Math.abs(top - y) < 4 ? top : y) + 0.08, z);
	}

	/** How much the lower beam lights the land around somebody right now, between 0 and 1. Steady for those who refuse flashes. */
	static float passing(ClientStar star, long gameTime, float partialTick, Vec3 camera) {
		if (!shown(star, gameTime, partialTick)) {
			return 0;
		}
		if (!StarCues.flashesAllowed()) {
			return 0.35F;
		}
		Vec3 way = direction(star, gameTime, partialTick).multiply(1, 0, 1).normalize();
		Vec3 here = camera.subtract(star.view().centre()).multiply(1, 0, 1).normalize();
		return StarShow.smooth((float) way.dot(here), 0.8F, 1);
	}
}
