package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.star.StarTint;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The shapes of a star: its ball, its glow and its flames. Everything is placed from the camera, along the axes of the world. */
public final class StarMesh {
	/** The pixels of the surface, for each block of its radius, on every side of the cube it is made of. */
	private static final float PIXELS_PER_RADIUS = 11;
	private static final int FEWEST_PIXELS = 24;
	/** That of a star of six blocks. Beyond, the pixels grow a little too, but there are always more of them. */
	private static final int SMALL_PIXELS = 72;
	private static final float MORE_PIXELS = 4.2F;
	private static final float SMALL = 6.5F;
	private static final int MOST_PIXELS = 220;
	/** The glow reaches this many times the radius. */
	public static final float HALO = 3.4F;
	/** The same for a hole, around which the light is bent. */
	private static final float HOLE = 4.6F;
	private static final int FLAME_STEPS = 20;
	private static final int FLAME_ROWS = 3;
	private static final int SHEETS = 3;
	/** In seconds: how long a flame lives, from its birth to its last thread. */
	private static final float FLAME_LIFE = 36;
	private static final float GIANT_FLAME_LIFE = 60;

	private static final Map<Integer, float[]> BALLS = new HashMap<>();

	private StarMesh() {
	}

	/** What the shaders read as the size of the star: more pixels, and more grains, never bigger ones. */
	public static float pixels(float radius) {
		return radius <= SMALL ? Math.clamp(Math.round(radius * PIXELS_PER_RADIUS), FEWEST_PIXELS, SMALL_PIXELS) : Math.min(MOST_PIXELS, Math.round(SMALL_PIXELS + (radius - SMALL) * MORE_PIXELS));
	}

	/** Every corner of a ball of radius 1, four by four, each side of the cube cut into {@code quads} by {@code quads}. */
	public static float[] ball(int quads) {
		return BALLS.computeIfAbsent(quads, StarMesh::blow);
	}

	private static float[] blow(int quads) {
		float[] corners = new float[6 * quads * quads * 4 * 3];
		int at = 0;
		for (int side = 0; side < 6; side++) {
			for (int row = 0; row < quads; row++) {
				for (int column = 0; column < quads; column++) {
					for (int corner = 0; corner < 4; corner++) {
						double u = Math.tan(((column + (corner == 1 || corner == 2 ? 1 : 0)) * 2.0 / quads - 1) * Math.PI / 4);
						double v = Math.tan(((row + (corner >= 2 ? 1 : 0)) * 2.0 / quads - 1) * Math.PI / 4);
						double length = Math.sqrt(1 + u * u + v * v);
						// Three pairs of opposite sides. The mirrored ones turn the other way.
						double w = side % 2 == 0 ? 1 : -1;
						double[] point = {w * u, v, w};
						for (int axis = 0; axis < 3; axis++) {
							corners[at++] = (float) (point[(axis + side / 2) % 3] / length);
						}
					}
				}
			}
		}
		return corners;
	}

	/** Swollen here and there when it slips away. */
	static float swell(StarLook look, float x, float y, float z) {
		if (look.strain() <= 0) {
			return 1;
		}
		float t = look.time();
		return 1 + look.strain() * 0.045F * (Mth.sin(x * 5 + t * 5.2F) + Mth.sin(y * 4.3F - t * 6.1F) + Mth.sin(z * 4.7F + t * 4.4F));
	}

	public static void surface(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius, int quads, float pixels) {
		float[] ball = ball(quads);
		for (int at = 0; at < ball.length; at += 3) {
			float x = ball[at];
			float y = ball[at + 1];
			float z = ball[at + 2];
			float out = radius * swell(look, x, y, z);
			corner(pose, buffer, look, look.meal(), (float) middle.x + x * out, (float) middle.y + y * out, (float) middle.z + z * out, x, y, z, pixels);
		}
	}

	/**
	 * A sheet of light turned towards the camera, that fades with the distance to the middle.
	 *
	 * @param size   1 for the glow of a quiet star
	 * @param reach  how much of the light goes far, between 0 and 1. By day, only the edge glows
	 * @param violet how much of it is still the colour of the magnets, between 0 and 1
	 * @param grains the pixels of the surface, or 0 for a smooth light
	 */
	public static void halo(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius, float size, float strength, float reach, float violet, float grains) {
		Vec3 forward = middle.normalize();
		Vec3 right = forward.cross(Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(forward);
		// The ball seen in perspective is a little wider than its radius: the glow starts at its visible edge.
		double away = Math.max(middle.length(), radius * 1.05);
		double visible = radius / Math.sqrt(1 - radius * radius / (away * away));
		float pixels = grains * 0.32F;
		int color = ARGB.colorFromFloat(Math.clamp(strength, 0F, 1F), Math.clamp(reach, 0F, 1F), 0, violet);
		float edge = HALO * size;
		for (int corner = 0; corner < 4; corner++) {
			float x = corner == 0 || corner == 3 ? -edge : edge;
			float y = corner < 2 ? -edge : edge;
			Vec3 place = middle.add(right.scale(x * visible)).add(up.scale(y * visible));
			corner(pose, buffer, look, color, (float) place.x, (float) place.y, (float) place.z, x, y, edge, pixels);
		}
	}

	/**
	 * The square on which star_hole.fsh draws a whole hole, for the interfaces.
	 *
	 * @param look its side of the meal is the axis of the disc, seen from the front
	 */
	static void hole(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius) {
		for (int corner = 0; corner < 4; corner++) {
			float x = corner == 0 || corner == 3 ? -HOLE : HOLE;
			float y = corner < 2 ? -HOLE : HOLE;
			corner(pose, buffer, look, 0, (float) middle.x + x * radius, (float) middle.y + y * radius, (float) middle.z, x, y, 0, 0);
		}
	}

	/** Arches of fire that rise from the surface, live for a while and fall apart. Nothing is sent for them: the time and the seed say everything. */
	public static void flames(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius, int count, float pixels) {
		float life = look.kind() == StarTint.GIANT ? GIANT_FLAME_LIFE : FLAME_LIFE;
		for (int flame = 0; flame < count; flame++) {
			float shifted = look.time() / life + flame * 0.618F;
			int birth = (int) Math.floor(shifted);
			float age = shifted - birth;
			// The hour starts again: so must the flames.
			int number = birth % Math.round(StarLook.LOOP / life);
			int seed = look.seed() * 31 + flame * 7_919 + number * 104_729;
			for (int sheet = 0; sheet < SHEETS; sheet++) {
				flame(pose, buffer, look, middle, radius, seed, sheet, age, look.meal() >>> 24 > 200 ? look.meal() : 0, pixels);
			}
		}
	}

	private static void flame(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, Vec3 middle, float radius, int seed, int leaf, float age, int color, float pixels) {
		float turn = noise(seed, 1) * Mth.TWO_PI;
		float high = (noise(seed, 2) - 0.5F) * 1.6F;
		Vec3 base = new Vec3(Math.cos(turn) * Math.cos(high), Math.sin(high), Math.sin(turn) * Math.cos(high));
		Vec3 along = base.cross(new Vec3(noise(seed, 3) - 0.5, noise(seed, 4) - 0.5, noise(seed, 5) - 0.5).normalize()).normalize();
		Vec3 sideways = base.cross(along);
		float grown = Mth.sin(Math.clamp(age / 0.45F, 0F, 1F) * Mth.HALF_PI);
		float torn = Math.clamp((age - 0.7F) / 0.3F, 0F, 1F);
		float spread = 0.2F + 0.34F * noise(seed, 6);
		float height = ((0.26F + 0.42F * noise(seed, 7)) * grown + 0.16F * torn) * (1 - 0.13F * leaf);
		float lean = (noise(seed, 8) - 0.5F) * 1.1F + (leaf - 1) * 0.42F;
		StarLook.Turn now = look.turn();
		StarLook torch = new StarLook(look.time(), look.heat(), look.strain(), seed + leaf * 137, torn, look.meal(), look.mealSide(), look.kind());
		// One curved sheet for all the arches, one inside the other: the shader draws their threads.
		Vec3[][] sheet = new Vec3[FLAME_ROWS + 1][FLAME_STEPS + 1];
		for (int row = 0; row <= FLAME_ROWS; row++) {
			float out = (float) row / FLAME_ROWS;
			for (int step = 0; step <= FLAME_STEPS; step++) {
				float t = (float) step / FLAME_STEPS;
				float arch = (float) Math.pow(Mth.sin(t * Mth.PI), 0.65) * out;
				float angle = (t * 2 - 1) * spread * (0.25F + 0.75F * out + 0.25F * arch);
				Vec3 direction = base.scale(Math.cos(angle)).add(along.scale(Math.sin(angle))).add(sideways.scale(lean * arch * height + (leaf - 1) * 0.03)).normalize();
				sheet[row][step] = middle.add(now.toWorld(direction).scale(radius * (0.97 + height * arch)));
			}
		}
		float pixel = radius * 1.3F / pixels;
		float pixelsAlong = Math.max(8, Math.round((2 * spread + 1.6F * height) * radius / pixel));
		float pixelsOut = Math.max(4, Math.round((height + spread * 0.5F) * radius / pixel));
		for (int row = 0; row < FLAME_ROWS; row++) {
			for (int step = 0; step < FLAME_STEPS; step++) {
				for (int corner = 0; corner < 4; corner++) {
					int s = step + (corner == 1 || corner == 2 ? 1 : 0);
					int r = row + (corner >= 2 ? 1 : 0);
					Vec3 place = sheet[r][s];
					corner(pose, buffer, torch, color, (float) place.x, (float) place.y, (float) place.z, (float) s / FLAME_STEPS, (float) r / FLAME_ROWS, pixelsAlong, pixelsOut);
				}
			}
		}
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, StarLook look, int color, float x, float y, float z, float a, float b, float c, float d) {
		Vec3 meal = look.mealSide();
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(a, b).setUv1(Math.round(look.heat() * 1_000) + 2_000 * look.kind(), Math.round(look.strain() * 1_000))
				.setUv2(look.seedShort(), Math.round(look.glare() * 1_000)).setUv3(c, d).setNormal((float) meal.x, (float) meal.y, (float) meal.z).setLineWidth(look.time());
	}

	/** Between 0 and 1, always the same for the same numbers. */
	private static float noise(int seed, int index) {
		int hash = seed * 734_287 + index * 438_289;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_535F;
	}
}
