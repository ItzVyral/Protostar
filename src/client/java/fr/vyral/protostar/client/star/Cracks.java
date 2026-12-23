package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.hole.ApheliaPayload;
import fr.vyral.protostar.hole.Scars;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The torn places: the Rift, black with an edge that burns, and the scars that the black holes leave, thin and full of light. Always turned towards the eye. */
final class Cracks {
	private static final int PARTS = 30;
	private static final double SCAR_SEEN = 160;
	private static final double LINE_HIGH = 700;
	private static final int OPENS = 50;

	private Cracks() {
	}

	static void initialize() {
		LevelRenderEvents.COLLECT_SUBMITS.register(Cracks::submit);
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float partialTick = context.levelState().worldPartialTicks;
		float time = (level.getGameTime() % 480_000 + partialTick) / 20;
		if (level.dimension() == Aphelion.LEVEL && ApheliaSky.rift() != null) {
			rift(Vec3.atBottomCenterOf(ApheliaSky.rift()).subtract(camera.pos), camera, time, context.poseStack(), context.submitNodeCollector());
		}
		for (ApheliaPayload.Scar scar : ApheliaSky.scars()) {
			Vec3 foot = Vec3.atBottomCenterOf(scar.foot().pos()).subtract(camera.pos);
			if (scar.foot().dimension().equals(level.dimension()) && foot.lengthSqr() < SCAR_SEEN * SCAR_SEEN) {
				float open = StarShow.smooth(level.getGameTime() + partialTick - scar.opened(), 0, OPENS);
				float faded = (float) Math.clamp((SCAR_SEEN - foot.length()) / 40, 0, 1);
				scar(foot, scar.foot().pos().hashCode(), open, faded, time, context.poseStack(), context.submitNodeCollector());
			}
		}
	}

	private static double noise(int seed, int part) {
		int hash = seed * 734_287 ^ part * 912_271;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_536.0;
	}

	/** How wide it is, and how far from its straight line, at a height from 0 to 1. */
	private static double wide(int seed, int part) {
		double at = (double) part / PARTS;
		return Math.pow(Math.sin(Math.PI * Math.clamp(0.06 + at * 0.94, 0, 1)), 0.8) * (0.55 + 0.75 * noise(seed, part));
	}

	private static double aside(int seed, int part) {
		return (noise(seed + 1, part) - 0.5) * 1.5 + (noise(seed + 2, part / 5) - 0.5) * 2.2;
	}

	private static Vec3 side(Vec3 foot) {
		return new Vec3(-foot.z, 0, foot.x).normalize();
	}

	private static void rift(Vec3 foot, CameraRenderState camera, float time, PoseStack pose, SubmitNodeCollector collector) {
		double distance = Math.hypot(foot.x, foot.z);
		if (distance < 0.3) {
			return;
		}
		// Past the end of the picture, closer and smaller looks the same.
		double scale = Math.min(1, camera.depthFar * 0.85 / distance);
		Vec3 low = foot.scale(scale);
		Vec3 side = side(foot);
		double tall = Rift.HIGH * scale;
		// Far away it would be thinner than a hair.
		double half = Math.max(Rift.WIDE * 0.95, distance * 0.0032) * scale;
		float breath = 0.82F + 0.18F * Mth.sin(time * 1.3F);
		collector.submitCustomGeometry(pose, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> body(matrix, buffer, low, side, tall, half, 41, 0xFF050308));
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			edge(matrix, buffer, low, side, tall, half, half * 0.42, 41, ARGB.color(breath, 0xFFFFC98A), ARGB.color(0, 0xFFFF5A20));
			edge(matrix, buffer, low, side, tall, half, half * 3.4, 41, ARGB.color(0.34F * breath, 0xFFFF6A2C), ARGB.color(0, 0xFF8A1E10));
			branches(matrix, buffer, low, side, tall, half, breath);
			// The line above it, seen from everywhere.
			double thin = (0.22 + distance * 0.0011) * scale;
			Vec3 start = low.add(0, tall * 0.97, 0).add(side.scale(aside(41, PARTS) * half * 0.6));
			Vec3 end = start.add(0, LINE_HIGH * scale, 0);
			for (int layer = 0; layer < 2; layer++) {
				int bright = ARGB.color((layer == 0 ? 0.6F : 0.15F) * breath, layer == 0 ? 0xFFFFB27A : 0xFFFF6A2C);
				int high = ARGB.color(0, 0xFFFF6A2C);
				for (int way = -1; way <= 1; way += 2) {
					Vec3 out = side.scale(way * thin * (layer == 0 ? 1 : 6));
					StarRenderer.quad(matrix, buffer, start, bright, start.add(out), high, end.add(out), high, end, high);
				}
			}
		});
	}

	private static void scar(Vec3 foot, int seed, float open, float faded, float time, PoseStack pose, SubmitNodeCollector collector) {
		if (open <= 0.01F || Math.hypot(foot.x, foot.z) < 0.3) {
			return;
		}
		Vec3 side = side(foot);
		double tall = Scars.HIGH * open;
		double half = 0.16 * open * (1 + 0.12 * Mth.sin(time * 2.1F + seed));
		float breath = faded * (0.8F + 0.2F * Mth.sin(time * 1.7F + seed));
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			body(matrix, buffer, foot, side, tall, half, seed, ARGB.color(breath, 0xFFF6F1FF));
			edge(matrix, buffer, foot, side, tall, half, 0.3, seed, ARGB.color(0.85F * breath, 0xFFC9B4FF), ARGB.color(0, 0xFF7A5CFF));
			edge(matrix, buffer, foot, side, tall, half, 1.5, seed, ARGB.color(0.2F * breath, 0xFF9A7CFF), ARGB.color(0, 0xFF5A3CE0));
		});
	}

	private static Vec3 point(Vec3 low, Vec3 side, double tall, double half, int seed, int part, double way) {
		return low.add(0, tall * part / PARTS, 0).add(side.scale(half * (aside(seed, part) * 0.6 + way * wide(seed, part))));
	}

	private static void body(PoseStack.Pose pose, VertexConsumer buffer, Vec3 low, Vec3 side, double tall, double half, int seed, int color) {
		for (int part = 0; part < PARTS; part++) {
			StarRenderer.quad(pose, buffer, point(low, side, tall, half, seed, part, -1), color, point(low, side, tall, half, seed, part, 1), color, point(low, side, tall, half, seed, part + 1, 1), color,
					point(low, side, tall, half, seed, part + 1, -1), color);
		}
	}

	private static void edge(PoseStack.Pose pose, VertexConsumer buffer, Vec3 low, Vec3 side, double tall, double half, double glow, int seed, int bright, int gone) {
		for (int part = 0; part < PARTS; part++) {
			for (int way = -1; way <= 1; way += 2) {
				Vec3 from = point(low, side, tall, half, seed, part, way);
				Vec3 to = point(low, side, tall, half, seed, part + 1, way);
				double thickFrom = glow * (0.3 + 0.7 * Math.sin(Math.PI * part / PARTS)) * way;
				double thickTo = glow * (0.3 + 0.7 * Math.sin(Math.PI * (part + 1) / PARTS)) * way;
				StarRenderer.quad(pose, buffer, from, bright, from.add(side.scale(thickFrom)), gone, to.add(side.scale(thickTo)), gone, to, bright);
			}
		}
	}

	/** Small cracks that run out of the big one. */
	private static void branches(PoseStack.Pose pose, VertexConsumer buffer, Vec3 low, Vec3 side, double tall, double half, float breath) {
		for (int branch = 0; branch < 9; branch++) {
			int part = 4 + (int) (noise(77, branch) * (PARTS - 8));
			int way = branch % 2 == 0 ? 1 : -1;
			Vec3 from = point(low, side, tall, half, 41, part, way);
			double thick = half * 0.16;
			for (int step = 0; step < 3; step++) {
				Vec3 to = from.add(side.scale(way * half * (0.7 + 1.3 * noise(78 + step, branch)))).add(0, tall * 0.035 * (noise(81 + step, branch) * 2 - 0.7), 0);
				int bright = ARGB.color(breath * (0.8F - 0.24F * step), 0xFFFFA25A);
				int next = ARGB.color(breath * (0.56F - 0.28F * step), 0xFFFF7A3A);
				StarRenderer.quad(pose, buffer, from.add(0, -thick, 0), bright, to.add(0, -thick * 0.5, 0), next, to.add(0, thick * 0.5, 0), next, from.add(0, thick, 0), bright);
				from = to;
				thick *= 0.5;
			}
		}
	}
}
