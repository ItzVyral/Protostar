package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

/**
 * The sky of Aphélie: a dusk that never ends, the dead ring of the hole that ate everything, a moon broken in two and pieces of planets.
 * The ember of the horizon burns behind the Rift: that is the way home. Around it, the slabs that are too far away to be real, and that still
 * move. Painted in big pixels, like the sun of the game.
 */
public final class AphelionDome {
	private static final float[] HEIGHTS = {-90, -62, -40, -24, -13, -6, -1.5F, 1.5F, 5, 10, 16, 24, 34, 47, 64, 90};
	private static final int TURNS = 40;
	/** The colours at each of these heights, away from the ember and right in it. */
	private static final int[] DARK = {0x070510, 0x090612, 0x120A18, 0x20111C, 0x371C25, 0x4C282E, 0x5A2F33, 0x5A2F33, 0x4C2732, 0x3C1F31, 0x2E182D, 0x211227, 0x170D20, 0x100A19, 0x0B0713, 0x08050F};
	private static final int[] EMBER = {0x070510, 0x0B0612, 0x190B16, 0x35131A, 0x6B2720, 0xA33C24, 0xD65A2A, 0xE8733A, 0xC44C31, 0x94353A, 0x64253C, 0x3E1936, 0x24112A, 0x150C1E, 0x0C0715, 0x08050F};
	/** Of the far end of the picture. */
	private static final double DOME = 0.97;
	private static final double BODIES = 0.94;
	private static final int RING_PARTS = 120;

	/** A square of colour on a body, in units of its radius. */
	private record Pixel(float x, float y, float half, int color) {
	}

	/** @param turn from the direction of the Rift, in degrees. @param drift how many degrees it moves in an hour */
	private record Body(float turn, float height, float radius, float drift, List<Pixel> pixels) {
	}

	private static final List<Body> SKY = List.of(
			new Body(-72, 33, 8.5F, 0, moon()),
			new Body(68, 21, 21, 2.2F, planet(71, 34, new int[] {0x3A2A35, 0x4C343B, 0x5E3F40, 0x79493C, 0x9A5B3C}, 0.62F)),
			new Body(-158, 47, 9, -3.1F, planet(19, 22, new int[] {0x2C2A3C, 0x3A3850, 0x4B4966, 0x5F5C7A, 0x8A7F92}, 0.35F)),
			new Body(17, 61, 6, 4.4F, planet(43, 18, new int[] {0x332331, 0x47303A, 0x60403F, 0x7C5244, 0xA36B4A}, 0.5F)));

	/** A row of one colour, in degrees: from there, this wide, at this height from the middle of the slab. */
	private record Row(float from, float wide, float low, float high, float lit) {
	}

	/** A slab beyond everything that can be walked to. @param close 0 is nearly lost in the dusk, 1 is dark in front of it */
	private record Far(float turn, float height, float drift, float close, List<Row> rows) {
	}

	private static final List<Far> SLABS = slabs();

	/** Silent lightning, far away. */
	private static float flash;
	private static float flashTurn;
	private static int groan = 600;

	private AphelionDome() {
	}

	static void initialize() {
		LevelRenderEvents.COLLECT_SUBMITS.register(AphelionDome::submit);
		ClientTickEvents.END_LEVEL_TICK.register(AphelionDome::tick);
	}

	/** This world still moves: long groans under the feet, and light without thunder. */
	private static void tick(ClientLevel level) {
		if (level.dimension() != Aphelion.LEVEL || Minecraft.getInstance().player == null) {
			return;
		}
		RandomSource random = level.getRandom();
		flash *= 0.8F;
		if (random.nextInt(420) == 0 && StarCues.flashesAllowed()) {
			flash = 0.5F + 0.5F * random.nextFloat();
			flashTurn = random.nextFloat() * 360;
		}
		if (--groan <= 0) {
			groan = 700 + random.nextInt(1_600);
			Vec3 from = Minecraft.getInstance().player.position().add(random.nextGaussian() * 40, -30, random.nextGaussian() * 40);
			level.playLocalSound(from.x, from.y, from.z, ModSounds.STAR_RUBBLE, SoundSource.AMBIENT, 3.5F, 0.5F + 0.12F * random.nextFloat(), false);
			StarShake.jolt(0.18F);
		}
	}

	/** Where the ember is: behind the Rift, seen from the middle of the Wound. */
	private static float home() {
		BlockPos rift = ApheliaSky.rift();
		return rift == null ? 0 : (float) Math.toDegrees(Math.atan2(rift.getZ(), rift.getX()));
	}

	private static Vec3 direction(double turn, double height) {
		double flat = Math.cos(Math.toRadians(height));
		return new Vec3(Math.cos(Math.toRadians(turn)) * flat, Math.sin(Math.toRadians(height)), Math.sin(Math.toRadians(turn)) * flat);
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		CameraRenderState camera = context.levelState().cameraRenderState;
		if (level == null || level.dimension() != Aphelion.LEVEL || camera.fogType != FogType.NONE) {
			return;
		}
		double hours = (level.getGameTime() + (double) context.levelState().worldPartialTicks) / 72_000;
		float home = home();
		PoseStack pose = context.poseStack();
		context.submitNodeCollector().submitCustomGeometry(pose, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> {
			dome(matrix, buffer, camera.depthFar * DOME, home);
			for (Body body : SKY) {
				body(matrix, buffer, body, camera.depthFar * BODIES, home, hours);
			}
			for (Far slab : SLABS) {
				slab(matrix, buffer, slab, camera.depthFar * (0.92 - 0.02 * slab.close), home, hours);
			}
		});
		context.submitNodeCollector().submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> ring(matrix, buffer, camera.depthFar * BODIES, home + 141, (float) (hours * 40 % 360)));
	}

	private static int color(int band, double fromHome) {
		double ember = Math.pow(Math.max(0, Math.cos(Math.toRadians(fromHome) * 0.62)), 5);
		int color = ARGB.linearLerp((float) ember, 0xFF000000 | DARK[band], 0xFF000000 | EMBER[band]);
		if (flash > 0.02F && HEIGHTS[band] > -30) {
			double near = Math.max(0, Math.cos(Math.toRadians(HEIGHTS[band] - 12) * 1.8)) * Math.pow(Math.max(0, Math.cos(Math.toRadians(fromHome + flashTurn) * 0.9)), 9);
			color = ARGB.linearLerp((float) (0.45 * flash * near), color, 0xFFB9A8D8);
		}
		return color;
	}

	private static void dome(PoseStack.Pose pose, VertexConsumer buffer, double far, float home) {
		for (int turn = 0; turn < TURNS; turn++) {
			double left = 360.0 * turn / TURNS;
			double right = 360.0 * (turn + 1) / TURNS;
			double fromLeft = Mth.wrapDegrees(left);
			double fromRight = Mth.wrapDegrees(right);
			for (int band = 0; band < HEIGHTS.length - 1; band++) {
				StarRenderer.quad(pose, buffer, direction(home + left, HEIGHTS[band]).scale(far), color(band, fromLeft), direction(home + right, HEIGHTS[band]).scale(far), color(band, fromRight),
						direction(home + right, HEIGHTS[band + 1]).scale(far), color(band + 1, fromRight), direction(home + left, HEIGHTS[band + 1]).scale(far), color(band + 1, fromLeft));
			}
		}
	}

	private static void body(PoseStack.Pose pose, VertexConsumer buffer, Body body, double far, float home, double hours) {
		double turn = home + body.turn + body.drift * hours;
		Vec3 out = direction(turn, body.height);
		Vec3 side = direction(turn + 90, 0);
		Vec3 up = side.cross(out).scale(-1);
		double size = Math.tan(Math.toRadians(body.radius)) * far;
		// The big ones are the closest: none of them ever goes in front of a hole.
		Vec3 middle = out.scale(far);
		for (Pixel pixel : body.pixels) {
			Vec3 place = middle.add(side.scale(pixel.x * size)).add(up.scale(pixel.y * size));
			Vec3 wide = side.scale(pixel.half * size);
			Vec3 high = up.scale(pixel.half * size);
			StarRenderer.quad(pose, buffer, place.subtract(wide).subtract(high), pixel.color, place.add(wide).subtract(high), pixel.color, place.add(wide).add(high), pixel.color, place.subtract(wide).add(high), pixel.color);
		}
	}

	/** What the sky is at any height. */
	private static int sky(float height, double fromHome) {
		int band = 0;
		while (band < HEIGHTS.length - 2 && HEIGHTS[band + 1] < height) {
			band++;
		}
		return ARGB.linearLerp(Math.clamp((height - HEIGHTS[band]) / (HEIGHTS[band + 1] - HEIGHTS[band]), 0, 1), color(band, fromHome), color(band + 1, fromHome));
	}

	private static void slab(PoseStack.Pose pose, VertexConsumer buffer, Far slab, double far, float home, double hours) {
		double turn = slab.turn + slab.drift * hours;
		int air = sky(slab.height, Mth.wrapDegrees(turn));
		for (Row row : slab.rows) {
			int color = ARGB.linearLerp(0.2F + 0.62F * slab.close, air, ARGB.linearLerp(row.lit, 0xFF150C16, 0xFF5E4249));
			double left = home + turn + row.from;
			double right = left + row.wide;
			StarRenderer.quad(pose, buffer, direction(left, slab.height + row.low).scale(far), color, direction(right, slab.height + row.low).scale(far), color, direction(right, slab.height + row.high).scale(far), color,
					direction(left, slab.height + row.high).scale(far), color);
		}
	}

	/** What is left of the disc of the hole that did all this. It gives no warmth any more, and it is torn. */
	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, double far, float turn, float spun) {
		Vec3 out = direction(turn, 38);
		Vec3 side = direction(turn + 90, 0);
		Vec3 up = side.cross(out).scale(-1);
		for (int layer = 0; layer < 3; layer++) {
			double radius = Math.tan(Math.toRadians(new double[] {15.5, 15.5, 11.6}[layer])) * far;
			double thick = radius * new double[] {0.028, 0.2, 0.02}[layer];
			float strong = new float[] {0.62F, 0.13F, 0.2F}[layer];
			for (int part = 0; part < RING_PARTS; part++) {
				Vec3[] corner = new Vec3[6];
				float[] light = new float[2];
				for (int end = 0; end < 2; end++) {
					double angle = Math.PI * 2 * (part + end) / RING_PARTS;
					// It leans back, and the side that falls towards the eye is the brightest.
					double x = Math.cos(angle);
					double y = Math.sin(angle) * 0.34;
					Vec3 place = side.scale(x * 0.94 + y * 0.34).add(up.scale(y * 0.94 - x * 0.34));
					corner[end * 3] = out.scale(far).add(place.scale(radius - thick));
					corner[end * 3 + 1] = out.scale(far).add(place.scale(radius));
					corner[end * 3 + 2] = out.scale(far).add(place.scale(radius + thick));
					float torn = Mth.sin((float) (angle * 3 + Math.toRadians(spun)) + 1.3F * Mth.sin((float) angle * 7));
					light[end] = strong * (0.35F + 0.65F * StarShow.smooth(torn, -0.75F, 0.2F)) * (float) (0.7 - 0.3 * Math.cos(angle));
				}
				int from = ARGB.color(light[0], 0xFFE9D3C6);
				int to = ARGB.color(light[1], 0xFFE9D3C6);
				int none = ARGB.color(0, 0xFFB0708A);
				StarRenderer.quad(pose, buffer, corner[0], none, corner[3], none, corner[4], to, corner[1], from);
				StarRenderer.quad(pose, buffer, corner[1], from, corner[4], to, corner[5], none, corner[2], none);
			}
		}
	}

	// ---- What is painted once

	private static double noise(int x, int y, int salt) {
		int hash = x * 734_287 ^ y * 912_271 ^ salt * 438_289;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_536.0;
	}

	/** Flat on top, torn below, and tilted: like those that are close enough to be real. */
	private static List<Far> slabs() {
		List<Far> slabs = new ArrayList<>();
		for (int index = 0; index < 64; index++) {
			float close = (float) noise(index, 1, 8);
			float grain = 0.16F + 0.3F * close;
			int wide = 7 + (int) (17 * Math.pow(noise(index, 2, 8), 1.6));
			double tilt = (noise(index, 3, 8) - 0.5) * 0.5;
			List<Row> rows = new ArrayList<>();
			for (int column = 0; column < wide; column++) {
				double at = (column + 0.5) / wide * 2 - 1;
				int top = (int) Math.round(column * tilt + 0.9 * noise(index * 31 + column / 2, 4, 8));
				int deep = 1 + (int) ((1 - at * at) * wide * 0.3 * (0.75 + 0.4 * noise(index * 31 + column, 5, 8)) + wide * 0.4 * Math.pow(noise(index * 31 + column, 6, 8), 5) * (1 - Math.abs(at)));
				rows.add(new Row(column * grain, grain * 1.04F, (top - deep) * grain, top * grain, 0));
				rows.add(new Row(column * grain, grain * 1.04F, top * grain, (top + 1) * grain, 1));
			}
			float height = (float) (index % 4 == 0 ? -14 + 12 * noise(index, 7, 8) : 1.5 + 27 * Math.pow(noise(index, 7, 8), 1.7));
			slabs.add(new Far((float) (360 * noise(index, 9, 8)), height, (float) (1.5 + 6 * close) * (index % 5 == 0 ? -1 : 1), close, List.copyOf(rows)));
		}
		slabs.sort(java.util.Comparator.comparingDouble(Far::close));
		return List.copyOf(slabs);
	}

	/** In two halves that drift apart, with everything that was between them. */
	private static List<Pixel> moon() {
		int[] tones = {0xFF241D2B, 0xFF40364A, 0xFF6C6070, 0xFF9C9096, 0xFFCDC2BF};
		double[][] craters = {{-0.45, 0.35, 0.2}, {-0.1, 0.62, 0.13}, {0.42, 0.18, 0.16}, {0.2, -0.5, 0.24}, {-0.52, -0.3, 0.12}, {0.66, -0.2, 0.1}};
		List<Pixel> pixels = new ArrayList<>();
		int side = 28;
		float half = 1F / side;
		for (int column = 0; column < side; column++) {
			for (int row = 0; row < side; row++) {
				double x = (column + 0.5) * 2 / side - 1;
				double y = (row + 0.5) * 2 / side - 1;
				double out = x * x + y * y;
				double across = y * 0.8 - x * 0.6 + 0.16 * Math.sin(x * 9) + 0.09 * Math.sin(y * 17 + 2);
				if (out > 1 || Math.abs(across) < 0.05) {
					continue;
				}
				double light = -0.62 * x + 0.42 * y + 0.66 * Math.sqrt(1 - out);
				int tone = (int) Math.floor(light * 4.2 + 0.7 + 0.5 * (noise(column, row, 3) - 0.5));
				for (double[] crater : craters) {
					double inside = Math.hypot(x - crater[0], y - crater[1]) / crater[2];
					tone += inside < 0.8 ? -1 : inside < 1.05 && x < crater[0] ? 0 : inside < 1.05 ? 1 : 0;
				}
				int color = tones[Math.clamp(tone, 0, 4)];
				if (Math.abs(across) < 0.12) {
					color = noise(column, row, 4) < 0.55 ? 0xFFB5502C : 0xFF5E2A2C;
				}
				boolean upper = across > 0;
				pixels.add(new Pixel((float) (x + (upper ? -0.09 : 0.13)), (float) (y + (upper ? 0.12 : -0.13)), half * 1.02F, color));
			}
		}
		for (int piece = 0; piece < 70; piece++) {
			double far = 0.2 + 2.6 * Math.pow(noise(piece, 1, 5), 1.4);
			double spread = 0.1 + 0.16 * far;
			double x = 0.8 * far + (noise(piece, 2, 5) - 0.5) * spread * 2 + 0.1;
			double y = 0.6 * far - 0.09 * far * far + (noise(piece, 3, 5) - 0.5) * spread * 2;
			pixels.add(new Pixel((float) x, (float) y, half * (float) (0.35 + 1.3 * Math.pow(noise(piece, 4, 5), 3)), tones[1 + (int) (3 * noise(piece, 5, 5))]));
		}
		return List.copyOf(pixels);
	}

	/** A piece of a planet, with its inside: crust, rock, and a fire that has nearly gone out. @param kept how much of the turn is left */
	private static List<Pixel> planet(int seed, int side, int[] tones, float kept) {
		List<Pixel> pixels = new ArrayList<>();
		float half = 1F / side;
		for (int column = 0; column < side; column++) {
			for (int row = 0; row < side; row++) {
				double x = (column + 0.5) * 2 / side - 1;
				double y = (row + 0.5) * 2 / side - 1;
				double out = Math.hypot(x, y);
				double angle = (Math.atan2(y, x) / (Math.PI * 2) + 1 + seed * 0.137) % 1;
				double torn = 0.05 * Math.sin(out * 13 + seed) + 0.03 * Math.sin(out * 31);
				if (out > 1 || angle > kept + torn || angle < 0.02 + torn * 0.5 || out < 0.12) {
					continue;
				}
				// The cut faces show the layers, the rest of it the crust.
				double edge = Math.min(angle - 0.02, kept - angle) * out * 6;
				int color;
				if (edge < 0.55 && out < 0.94) {
					color = out < 0.4 ? 0xFF000000 | 0xB4562E : out < 0.52 ? 0xFF000000 | 0x7E3A2C : 0xFF000000 | tones[out < 0.74 ? 1 : 2];
				} else {
					double light = -0.5 * x + 0.5 * y + 0.7 * Math.sqrt(Math.max(0, 1 - out * out));
					color = 0xFF000000 | tones[Math.clamp((int) (light * 4 + 0.4 + 0.9 * (noise(column / 3, row / 2, seed) - 0.5)), 0, 4)];
				}
				// All that air in between: the lower it hangs, the more it has the colour of the dusk.
				pixels.add(new Pixel((float) x, (float) y, half * 1.02F, ARGB.linearLerp(Math.clamp(0.42F - 0.12F * (float) y, 0, 1), color, 0xFF2A1628)));
			}
		}
		for (int piece = 0; piece < 26; piece++) {
			double angle = (kept * noise(piece, 1, seed) + 0.05 - seed * 0.137) * Math.PI * 2;
			double out = 1.08 + 0.7 * Math.pow(noise(piece, 2, seed), 2);
			pixels.add(new Pixel((float) (Math.cos(angle) * out), (float) (Math.sin(angle) * out), half * (float) (0.4 + 1.2 * noise(piece, 3, seed)), ARGB.linearLerp(0.45F, 0xFF000000 | tones[1 + piece % 3], 0xFF2A1628)));
		}
		return List.copyOf(pixels);
	}
}
