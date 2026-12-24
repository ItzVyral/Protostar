package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.screen.Constellation;
import fr.vyral.protostar.progress.WholeSky;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

/**
 * The constellations of the Observatory in the real sky, for whoever has lit them all: seven around the horizon, and the eye
 * of the Singularity straight above. A black hole bends them like any other star.
 */
final class SkyFigures {
	private static final double HIGH = Math.toRadians(47);
	private static final double WIDE = Math.toRadians(19);
	private static final double TALL = Math.toRadians(14);
	private static final double EYE = 1.25;
	/** The middle of a map of the Observatory, and half of its size. */
	private static final double MAP_X = 109;
	private static final double MAP_Y = 75;
	private static final int WHITE = 0xFFDDE8FF;
	private static final int GOLD = 0xFFFFDB7D;
	private static final int LINE = 0xFF8FB4E8;

	/** @param parents the numbers of those it is linked to */
	record Point(Vec3 way, boolean goal, List<Integer> parents) {
	}

	private static List<Point> points = List.of();

	private SkyFigures() {
	}

	static void initialize() {
		LevelRenderEvents.COLLECT_SUBMITS.register(SkyFigures::submit);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> points = List.of()));
	}

	/** Every point in the order of the tiers. */
	static List<Point> points() {
		if (points.isEmpty()) {
			List<Point> all = new ArrayList<>();
			for (int tier = 0; tier < WholeSky.TIERS.size(); tier++) {
				Constellation figure = Constellation.load(WholeSky.TIERS.get(tier));
				List<String> names = figure.stars().stream().map(Constellation.Star::name).toList();
				int first = all.size();
				boolean eye = tier == WholeSky.TIERS.size() - 1;
				double around = Math.PI * 2 * tier / (WholeSky.TIERS.size() - 1);
				// The first one hangs in the east, where everything rises.
				Vec3 middle = eye ? new Vec3(0, 1, 0) : new Vec3(Math.cos(HIGH) * Math.cos(around), Math.sin(HIGH), Math.cos(HIGH) * Math.sin(around));
				Vec3 right = eye ? new Vec3(0, 0, 1) : new Vec3(-Math.sin(around), 0, Math.cos(around));
				Vec3 up = eye ? new Vec3(1, 0, 0) : right.cross(middle);
				double size = eye ? EYE : 1;
				for (Constellation.Star star : figure.stars()) {
					double x = Math.tan((star.x() - MAP_X) / MAP_X * WIDE * size);
					double y = Math.tan((MAP_Y - star.y()) / MAP_Y * TALL * size);
					all.add(new Point(middle.add(right.scale(x)).add(up.scale(y)).normalize(), star.goal(), star.parents().stream().map(names::indexOf).filter(index -> index >= 0).map(index -> first + index).toList()));
				}
			}
			points = List.copyOf(all);
		}
		return points;
	}

	/** Whether this player has seen the whole sky: the server says so with the last star of all. */
	private static boolean earned() {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			return false;
		}
		var holder = connection.getAdvancements().get(WholeSky.ID);
		var progress = holder == null ? null : connection.getAdvancements().progress().get(holder);
		return progress != null && progress.isDone();
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		CameraRenderState camera = context.levelState().cameraRenderState;
		float partialTick = context.levelState().worldPartialTicks;
		boolean playing = Finale.playing();
		if (level == null || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD || camera.fogType != FogType.NONE || !playing && !earned()) {
			return;
		}
		float clear = 1 - level.getRainLevel(partialTick);
		float strength = Math.max(Finale.strength(partialTick), StarSky.night() * StarSky.night() * (playing ? 1 : clear));
		if (strength < 0.02F) {
			return;
		}
		float time = playing ? Finale.age(partialTick) : Float.MAX_VALUE;
		float seconds = (level.getGameTime() % 72_000 + partialTick) / 20;
		// Behind everything, in front of the sky.
		double far = camera.depthFar * 0.92;
		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), StarPipelines.LIGHT, (matrix, buffer) -> draw(matrix, buffer, far, strength, time, seconds));
	}

	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, double far, float strength, float time, float seconds) {
		List<Point> all = points();
		for (int index = 0; index < all.size(); index++) {
			Point point = all.get(index);
			float since = time - Finale.lights(index, all.size());
			if (since < 0) {
				continue;
			}
			float joined = Math.clamp((time - Finale.joins(index, all.size())) / 30, 0F, 1F);
			for (int parent : joined > 0 ? point.parents : List.<Integer>of()) {
				line(pose, buffer, all.get(parent).way, point.way, joined, far, strength);
			}
			// Each one is born with a flash, then only breathes.
			float born = StarComfort.flashing(0.3F, 1) * (float) Math.exp(-since / 14);
			float breath = 0.86F + 0.14F * Mth.sin(seconds * 0.9F + index * 2.4F);
			star(pose, buffer, point.way, (point.goal ? 0.0105 : 0.0062) * (1 + 1.6 * born), point.goal ? GOLD : WHITE, strength * breath, born, far);
		}
	}

	/** A square of light with four thin rays, like the ones of the Observatory. */
	private static void star(PoseStack.Pose pose, VertexConsumer buffer, Vec3 way, double size, int color, float strength, float born, double far) {
		Vec3 right = way.cross(Math.abs(way.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(way);
		int bright = ARGB.color(Math.min(1, strength), color);
		int gone = ARGB.color(0, color);
		diamond(pose, buffer, way, right.scale(size * 0.62), up.scale(size * 0.62), bright, bright, far);
		diamond(pose, buffer, way, right.scale(size * 3.4), up.scale(size * 0.34), bright, gone, far);
		diamond(pose, buffer, way, right.scale(size * 0.34), up.scale(size * 3.4), bright, gone, far);
		int halo = ARGB.color(Math.min(1, strength * (0.22F + 0.6F * born)), color);
		for (int step = 0; step < 8; step++) {
			double from = Math.PI * step / 4;
			double to = Math.PI * (step + 1) / 4;
			Vec3 a = way.add(right.scale(Math.cos(from) * size * 4)).add(up.scale(Math.sin(from) * size * 4)).scale(far);
			Vec3 b = way.add(right.scale(Math.cos(to) * size * 4)).add(up.scale(Math.sin(to) * size * 4)).scale(far);
			StarRenderer.quad(pose, buffer, way.scale(far), halo, a, gone, b, gone, way.scale(far), halo);
		}
	}

	private static void diamond(PoseStack.Pose pose, VertexConsumer buffer, Vec3 way, Vec3 right, Vec3 up, int middle, int edge, double far) {
		Vec3 centre = way.scale(far);
		Vec3 r = right.scale(far);
		Vec3 u = up.scale(far);
		StarRenderer.quad(pose, buffer, centre, middle, centre.add(r), edge, centre.add(u), edge, centre, middle);
		StarRenderer.quad(pose, buffer, centre, middle, centre.add(u), edge, centre.subtract(r), edge, centre, middle);
		StarRenderer.quad(pose, buffer, centre, middle, centre.subtract(r), edge, centre.subtract(u), edge, centre, middle);
		StarRenderer.quad(pose, buffer, centre, middle, centre.subtract(u), edge, centre.add(r), edge, centre, middle);
	}

	/** A thread that never quite touches its two stars. */
	private static void line(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, float drawn, double far, float strength) {
		Vec3 way = to.subtract(from);
		double gap = Math.min(0.3, 0.03 / way.length());
		Vec3 a = from.add(way.scale(gap)).scale(far);
		Vec3 b = from.add(way.scale(gap + (1 - 2 * gap) * drawn)).scale(far);
		Vec3 side = way.cross(from).normalize().scale(0.0016 * far);
		int bright = ARGB.color(0.42F * Math.min(1, strength), LINE);
		int gone = ARGB.color(0, LINE);
		StarRenderer.quad(pose, buffer, a, bright, a.add(side), gone, b.add(side), gone, b, bright);
		StarRenderer.quad(pose, buffer, a, bright, a.subtract(side), gone, b.subtract(side), gone, b, bright);
	}
}
