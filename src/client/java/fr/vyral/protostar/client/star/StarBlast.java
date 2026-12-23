package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.client.render.StellarLight;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The end of a star, for the eyes: a ball of fire that turns into a cloud on its column, a wall of dust that runs over the
 * land, burning pieces that bounce, then smoke, small flames and embers for a minute. The big ones go off twice, last twice as
 * long, and leave a ring of light in the sky. Everything follows from the time and
 * from the star, so whoever arrives in the middle sees the same as the others. It grows with {@link StarFury}.
 *
 * <p>Fire and smoke are balls painted on flat squares by puff.glsl. The closest are drawn first, so that the graphics
 * card skips what they hide.
 */
final class StarBlast {
	private static final int MOST = 1_400;
	/** From this size on, a cloud needs more balls, or one could count them. */
	private static final float VAST = 2;
	/** From here on, only what smokes and burns on the ground is left. */
	private static final float CLOUD_GONE = 430;
	private static final double SEEN = 960;
	private static final int FIELDS = 11;
	/** Until then, the fire of a big one is one blinding mass: see {@link StarPipelines#FLAT_PUFFS}. */
	private static final float BLINDING = 64;

	/** One picture at a time: x, y and z from the camera, size, heat, what is gone of it, how it is lit, how far it rolled, seed, dust, and whether it stays flat. */
	private static final float[] PUFFS = new float[MOST * FIELDS];
	private static final long[] ORDER = new long[MOST];
	private static int count;
	private static boolean flat;

	private StarBlast() {
	}

	// ---- What the parts need to know

	private record Scene(StarView star, StarFury fury, Vec3 camera, Vec3 middle, Vec3 ground, float fire, float hole, float scale, float t, float second, ClientLevel level) {
		private boolean vast() {
			return scale > VAST;
		}

		/** The heat that the second blow gives back to everything, or 0. */
		private float again() {
			return second > 0 && t > second ? StarShow.smooth(t, second, second + 3) * (float) Math.exp((second - t) / 20) : 0;
		}
	}

	private static float random(int seed, int index, int salt) {
		int hash = seed * 31 + index * 734_287 + salt * 438_289;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_535F;
	}

	/** From 0 to 1, fast then slow. */
	private static float grow(float t, float speed) {
		return t <= 0 ? 0 : 1 - (float) Math.exp(-t / speed);
	}

	/** Whether a ball of fire hides this place: on its far side, nobody could see it. */
	private static boolean behind(Scene scene, double x, double y, double z) {
		Vec3 towards = scene.camera.subtract(scene.middle);
		return towards.lengthSqr() > 4 * scene.fire * scene.fire && (x * towards.x + y * towards.y + z * towards.z) / towards.length() < -0.3 * Math.sqrt(x * x + y * y + z * z);
	}

	private static void puff(Scene scene, double x, double y, double z, float size, float heat, float gone, float lit, float roll, int seed) {
		puff(scene, x, y, z, size, heat, gone, lit, roll, seed, 0);
	}

	/** @param dust 0 for the smoke of the fire, 1 for the dust of the ground */
	private static void puff(Scene scene, double x, double y, double z, float size, float heat, float gone, float lit, float roll, int seed, float dust) {
		if (count >= MOST || size < 0.04F || gone >= 0.95F) {
			return;
		}
		int at = count * FIELDS;
		PUFFS[at] = (float) (x - scene.camera.x);
		PUFFS[at + 1] = (float) (y - scene.camera.y);
		PUFFS[at + 2] = (float) (z - scene.camera.z);
		PUFFS[at + 3] = size;
		PUFFS[at + 4] = Math.max(0, heat);
		PUFFS[at + 5] = Math.max(0, gone);
		PUFFS[at + 6] = lit;
		PUFFS[at + 7] = roll;
		PUFFS[at + 8] = seed & 0x3FF;
		PUFFS[at + 9] = dust;
		PUFFS[at + 10] = flat ? 1 : 0;
		count++;
	}

	private static final float CORK_TICKS = 110;

	/** @param real in ticks. Everything below counts in those of a small explosion: a big one plays the same, slower */
	static void draw(ClientStar star, float real, CameraRenderState camera, ClientLevel level, PoseStack pose, SubmitNodeCollector collector) {
		StarView view = star.view();
		Vec3 middle = view.centre();
		StarFury fury = StarFury.of(view);
		float slow = (float) Collapse.slowness(fury);
		float age = real / slow;
		if (age >= Collapse.BURST_TICKS || middle.distanceTo(camera.pos) > SEEN) {
			return;
		}
		Vec3 ground = Vec3.atBottomCenterOf(view.anchor());
		float fire = (float) fury.fireball();
		float scale = (float) fury.scale();
		float hole = view.danger() > 0 ? view.danger() : 5 + 3 * scale;
		Scene scene = new Scene(view, fury, camera.pos, middle, ground, fire, hole, scale, age, Collapse.secondBlow(fury) / slow, level);
		double wide = Math.max(60, fury.wave() * 0.6);
		if (!camera.cullFrustum.isVisible(new AABB(ground.x - wide, ground.y - 24, ground.z - wide, ground.x + wide, middle.y + 90 * Math.max(1, scale) + fire * 2, ground.z + wide))) {
			return;
		}
		count = 0;
		if (age < CLOUD_GONE) {
			// A hole has nothing left to burn: only light, and the land that comes back.
			if (view.stage() != StarStage.BLACK_HOLE) {
				flat = scene.vast() && age < BLINDING;
				cloud(scene);
				heart(scene);
				column(scene);
				flat = false;
				eruption(scene);
			}
			surge(scene);
			if (view.stage() != StarStage.BLACK_HOLE) {
				pieces(scene);
			}
		}
		stumps(scene);
		if (view.stage() != StarStage.BLACK_HOLE) {
			flames(scene);
		}
		paint(scene, camera, pose, collector);
		boolean flashes = StarCues.flashesAllowed();
		light(scene, flashes, pose, collector);
		if (scene.vast() && view.stage() != StarStage.BLACK_HOLE && middle.distanceTo(camera.pos) < camera.depthFar * 0.8) {
			veil(scene, pose, collector);
		}
		if (view.stage() == StarStage.PULSAR && age < CORK_TICKS) {
			cork(scene, pose, collector);
		}
	}

	/** Nothing was strong enough to hold a pulsar, and nothing breaks it: it leaves through the sky, like a cork. */
	private static void cork(Scene scene, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 middle = scene.middle.subtract(scene.camera);
		float left = 1 - StarShow.smooth(scene.t, CORK_TICKS * 0.6F, CORK_TICKS);
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			Vec3 head = middle.add(0, corked(scene.t), 0);
			StellarLight.tail(matrix, buffer, 16, step -> middle.add(0, corked(Math.max(0, scene.t - step * 0.9F)), 0), 2.2, 0xFFDCD2FF, 0.9F * left);
			StellarLight.glow(matrix, buffer, head, 5 + scene.t * 0.08, 0xFFF1ECFF, 0.95F * left);
		});
	}

	private static double corked(float t) {
		return 0.9 * t + 0.055 * t * t;
	}

	// ---- The fire, and the cloud it becomes

	private static float rise(Scene scene) {
		return 60 * (float) Math.pow(scene.scale, 0.6) * grow(scene.t - 8, 95);
	}

	/** A ball of fire first. Then its hot middle pulls it up, and it rolls on itself like a ring of smoke. */
	private static void cloud(Scene scene) {
		float t = scene.t;
		float fire = scene.fire;
		int balls = scene.vast() ? 130 : 78;
		float small = scene.vast() ? 0.78F : 1;
		float swollen = grow(t, 6);
		float ring = StarShow.smooth(t, 16, 95);
		float turned = 6.2F * grow(t, 130);
		float wide = fire * (0.72F + 0.6F * grow(t - 20, 120));
		float thick = fire * 0.44F;
		double high = scene.middle.y + rise(scene);
		for (int ball = 0; ball < balls; ball++) {
			float own = random(scene.star.seed(), ball, 1);
			float other = random(scene.star.seed(), ball, 2);
			// Spread evenly over a ball.
			float up = 1 - 2 * (ball + 0.5F) / balls;
			float flat = Mth.sqrt(1 - up * up);
			float around = ball * 2.39996F;
			float out = fire * swollen * (0.5F + 0.42F * own);
			double ballX = Mth.cos(around) * flat * out;
			double ballY = up * out;
			double ballZ = Mth.sin(around) * flat * out;
			if (t < 22 && behind(scene, ballX, ballY, ballZ)) {
				continue;
			}
			float roll = other * Mth.TWO_PI - turned;
			float reach = wide + thick * Mth.cos(roll) * (0.75F + 0.35F * own);
			double ringX = Mth.cos(around) * reach;
			double ringY = thick * Mth.sin(roll) * 0.9F;
			double ringZ = Mth.sin(around) * reach;
			float size = small * Mth.lerp(ring, fire * (0.34F + 0.2F * own) * (0.35F + 0.65F * swollen), fire * (0.36F + 0.2F * own) * (1 + 0.2F * StarShow.smooth(t, 90, 380)));
			// The inside of the ring keeps its fire much longer.
			float inner = 0.5F - 0.5F * Mth.cos(roll);
			float heat = 1.4F * (float) Math.exp(-t / 44) * (0.8F + 0.35F * other) + 0.45F * inner * (float) Math.exp(-t / 120) * StarShow.smooth(t, 6, 40)
					+ 1.1F * scene.again() * (0.6F + 0.4F * inner);
			float gone = StarShow.smooth(t, 235 + 70 * own, 420);
			puff(scene, scene.middle.x + Mth.lerp(ring, ballX, ringX), Mth.lerp(ring, scene.middle.y + ballY, high + ringY), scene.middle.z + Mth.lerp(ring, ballZ, ringZ), size, heat, gone,
					1.15F * (float) Math.exp(-t / 95), 0.8F * turned * (0.6F + 0.4F * own), ball * 13);
		}
		// The top of the cloud is closed.
		int lid = scene.vast() ? 34 : 16;
		for (int ball = 0; ball < lid; ball++) {
			float own = random(scene.star.seed(), ball, 3);
			float around = ball * 2.39996F;
			float out = wide * 0.75F * Mth.sqrt((ball + 0.5F) / lid);
			puff(scene, scene.middle.x + Mth.cos(around) * out, high + thick * (0.75F + 0.25F * own) - out * 0.12F, scene.middle.z + Mth.sin(around) * out, small * fire * (0.4F + 0.14F * own) * ring,
					1.25F * (float) Math.exp(-t / 46) + 0.8F * scene.again(), StarShow.smooth(t, 230 + 60 * own, 410), 0.9F * (float) Math.exp(-t / 80), t * 0.02F, 500 + ball * 17);
		}
	}

	/** The second blow: what was left of the star goes off in the middle of its own fire, and tears the cloud open. */
	private static void heart(Scene scene) {
		float t = scene.t - scene.second;
		if (scene.second <= 0 || t < 0 || t > 90) {
			return;
		}
		int balls = 64;
		float out = scene.fire * 1.18F * grow(t, 8);
		for (int ball = 0; ball < balls; ball++) {
			float own = random(scene.star.seed(), ball, 24);
			float up = 1 - 2 * (ball + 0.5F) / balls;
			float flat = Mth.sqrt(1 - up * up);
			float around = ball * 2.39996F + 1;
			if (behind(scene, Mth.cos(around) * flat, up, Mth.sin(around) * flat)) {
				continue;
			}
			// Wider than high: it bursts out between the ground and the smoke.
			puff(scene, scene.middle.x + Mth.cos(around) * flat * out * (0.75F + 0.4F * own), scene.middle.y + rise(scene) * 0.35 + up * out * 0.55F, scene.middle.z + Mth.sin(around) * flat * out * (0.75F + 0.4F * own),
					scene.fire * (0.16F + 0.13F * own) * (0.4F + 0.6F * grow(t, 8)), 1.5F * (float) Math.exp(-t / 24) * (0.8F + 0.4F * own), StarShow.smooth(t, 30 + 30 * own, 88), 0.9F * (float) Math.exp(-t / 40), t * 0.05F + own * 6, 900 + ball * 3);
		}
	}

	/** What carries it: a trunk of smoke, sucked up from the ground. */
	private static void column(Scene scene) {
		float t = scene.t;
		if (t < 6) {
			return;
		}
		float fire = scene.fire;
		int balls = scene.vast() ? 84 : 60;
		float small = scene.vast() ? 0.85F : 1;
		double top = scene.middle.y + rise(scene) - fire * 0.1;
		float climbed = (t - 6) * 2.1F * Math.max(0.7F, scene.scale);
		for (int ball = 0; ball < balls; ball++) {
			float own = random(scene.star.seed(), ball, 4);
			float along = Mth.frac((ball + 0.5F) / balls + t * 0.0042F);
			double y = Mth.lerp(along, scene.ground.y, top);
			if (y - scene.ground.y > climbed) {
				continue;
			}
			// Wide at its foot, thin in the middle, wide again under the cloud.
			float foot = (1 - along) * (1 - along);
			float head = along * along * along;
			float around = own * Mth.TWO_PI + along * 4 + t * 0.018F;
			float out = fire * (0.09F + 0.26F * foot * foot + 0.2F * head) * (0.4F + 0.6F * random(scene.star.seed(), ball, 5));
			float ends = StarShow.smooth(along, 0, 0.05F) * (1 - StarShow.smooth(along, 0.95F, 1));
			float size = small * fire * (0.17F + 0.08F * own) * (1 + 0.55F * foot + 0.6F * head) * ends * StarShow.smooth(climbed - (float) (y - scene.ground.y), 0, 8);
			float heat = 1.05F * (float) Math.exp(-(t - 6) / 40) * (1 - 0.2F * along) + 0.4F * head * (float) Math.exp(-t / 100) + 0.7F * scene.again();
			puff(scene, scene.ground.x + Mth.cos(around) * out, y, scene.ground.z + Mth.sin(around) * out, size, heat, StarShow.smooth(t, 215 + 60 * own + 40 * along, 390), 0.8F * (float) Math.exp(-t / 90),
					t * 0.035F + own * 6, 200 + ball * 7, 0.6F * foot);
		}
	}

	/** The ground opens under the star: the same fire, from below. */
	private static void eruption(Scene scene) {
		float t = scene.t - 2;
		if (t < 0 || t > 170) {
			return;
		}
		int balls = scene.vast() ? 110 : 46;
		float small = scene.vast() ? 0.6F : 1;
		float out = scene.hole * 0.95F * grow(t, 7);
		for (int ball = 0; ball < balls; ball++) {
			float own = random(scene.star.seed(), ball, 6);
			float up = (ball + 0.5F) / balls;
			float flat = Mth.sqrt(1 - up * up);
			float around = ball * 2.39996F;
			float reach = out * (0.45F + 0.55F * own);
			float size = small * scene.hole * (0.2F + 0.16F * own) * (0.3F + 0.7F * grow(t, 7)) * (1 + 0.4F * StarShow.smooth(t, 20, 150));
			puff(scene, scene.ground.x + Mth.cos(around) * flat * reach, scene.ground.y + up * reach * 0.8F + Math.max(0, t - 14) * 0.07F * (0.5F + own), scene.ground.z + Mth.sin(around) * flat * reach, size,
					1.35F * (float) Math.exp(-t / 24) * (0.8F + 0.4F * own), StarShow.smooth(t, 60 + 50 * own, 160), 0.9F * (float) Math.exp(-t / 45), t * 0.05F, 330 + ball * 11, 0.45F * StarShow.smooth(t, 20, 60));
		}
	}

	/** The second wave: a wall of dust and embers, lower and slower than the first. */
	private static void surge(Scene scene) {
		float t = scene.t - 5;
		if (t < 0 || t > 230) {
			return;
		}
		int balls = scene.vast() ? 210 : 150;
		float far = (float) scene.fury.wave() * 0.42F;
		for (int ball = 0; ball < balls; ball++) {
			float own = random(scene.star.seed(), ball, 7);
			float around = ball * 2.39996F;
			// Dense at the front, and thinner behind it.
			float behind = random(scene.star.seed(), ball, 8);
			float out = 3 + far * grow(t, 38) * (1 - 0.45F * behind * behind);
			double x = scene.ground.x + Mth.cos(around) * out;
			double z = scene.ground.z + Mth.sin(around) * out;
			float size = (0.8F + 1.3F * own) * Math.max(0.75F, (float) Math.pow(scene.scale, 0.75)) * (0.6F + 1.2F * grow(t, 55));
			puff(scene, x, height(scene, x, z) + size * (0.2F + 1.1F * random(scene.star.seed(), ball, 9) * grow(t, 40)), z, size, 0.8F * (float) Math.exp(-t / 17) * (0.4F + own), 0.1F + 0.85F * StarShow.smooth(t, 30 + 50 * own, 200),
					0.7F * (float) Math.exp(-t / 50), t * 0.07F, 610 + ball * 5, StarShow.smooth(t, 4, 26));
		}
	}

	/** Whether the land is known there: nothing burns in the air above a hole that one does not see. */
	private static boolean there(Scene scene, double x, double z) {
		return scene.level.hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
	}

	private static double height(Scene scene, double x, double z) {
		int top = scene.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		// Where nothing is loaded, the land of the anchor goes on.
		return top <= scene.level.getMinY() ? scene.ground.y : top;
	}

	// ---- Burning pieces

	private static final float PULL = 0.045F;
	private static final int TRAIL = 12;

	/** Thrown in every direction, with their trails. They bounce twice, then go out where they lie. */
	private static void pieces(Scene scene) {
		if (scene.t > 260) {
			return;
		}
		int pieces = scene.vast() ? 46 : Math.min(54, Math.round(20 + 20 * scene.scale));
		int trails = scene.vast() ? 9 : TRAIL;
		for (int piece = 0; piece < pieces; piece++) {
			float own = random(scene.star.seed(), piece, 10);
			float size = (0.45F + 0.75F * own) * Math.clamp(scene.scale, 0.7F, 3.4F);
			for (int trail = 0; trail < trails; trail++) {
				float t = scene.t - trail * 0.85F;
				if (t < 0.5F) {
					break;
				}
				Vec3 place = thrown(scene, piece, t);
				float cooled = (1.15F - 0.085F * trail) * (float) Math.exp(-t / 95);
				puff(scene, place.x, place.y + size * 0.3F, place.z, size * (1 - trail * 0.065F) * (1 - StarShow.smooth(scene.t, 170, 255)), cooled, trail * 0.05F, 0.2F, t * 0.12F, 50 + piece * 19 + trail);
			}
		}
	}

	private static Vec3 thrown(Scene scene, int piece, float t) {
		int seed = scene.star.seed();
		float around = piece * 2.39996F + random(seed, piece, 11);
		float speed = (0.3F + 0.8F * random(seed, piece, 12)) * (float) Math.pow(Math.max(0.4F, scene.scale), 0.4);
		float up = 0.35F + 0.95F * random(seed, piece, 13);
		double x = scene.middle.x;
		double y = scene.middle.y;
		double z = scene.middle.z;
		for (int bounce = 0; bounce < 3; bounce++) {
			double floor = scene.ground.y;
			float land = (up + Mth.sqrt((float) Math.max(0, up * up + 2 * PULL * (y - floor)))) / PULL;
			floor = height(scene, x + Mth.cos(around) * speed * land, z + Mth.sin(around) * speed * land);
			land = (up + Mth.sqrt((float) Math.max(0, up * up + 2 * PULL * (y - floor)))) / PULL;
			if (t < land) {
				return new Vec3(x + Mth.cos(around) * speed * t, y + up * t - PULL / 2 * t * t, z + Mth.sin(around) * speed * t);
			}
			t -= land;
			x += Mth.cos(around) * speed * land;
			z += Mth.sin(around) * speed * land;
			y = floor;
			up = 0.34F * Math.abs(up - PULL * land);
			speed *= 0.5F;
		}
		return new Vec3(x, y, z);
	}

	// ---- What stays for a minute

	/** The pylons smoke, where they were torn. */
	private static void stumps(Scene scene) {
		float t = scene.t;
		float left = StarShow.smooth(t, 14, 40) * (1 - StarShow.smooth(t, 900, Collapse.BURST_TICKS - 20));
		if (left <= 0) {
			return;
		}
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			var foot = Pylons.FEET.get(pylon);
			double x = scene.ground.x + foot.getX();
			double z = scene.ground.z + foot.getZ();
			if (!there(scene, x, z)) {
				continue;
			}
			double y = height(scene, x, z);
			for (int ball = 0; ball < 7; ball++) {
				float along = Mth.frac(ball / 7F + t * 0.0065F + pylon * 0.13F);
				float own = random(scene.star.seed(), pylon * 8 + ball, 14);
				float lean = along * along * 2.2F;
				puff(scene, x + lean + (own - 0.5F) * 0.5F, y + 0.2F + along * 8, z + lean * 0.4F + (own - 0.5F) * 0.4F, (0.28F + 0.85F * along) * left * StarShow.smooth(along, 0, 0.08F),
						0.42F * (1 - along * 6) * (1 - StarShow.smooth(t, 200, 700)), StarShow.smooth(along, 0.45F, 1), 0, t * 0.03F + own * 5, 700 + pylon * 23 + ball);
			}
		}
	}

	/** Small flames all around the hole. Only pictures: nothing burns that was not already destroyed. */
	private static void flames(Scene scene) {
		float t = scene.t;
		if (t > 940 || !ProtostarConfig.get().animations()) {
			return;
		}
		int fires = Math.min(46, Math.round(14 + 16 * scene.scale));
		for (int fire = 0; fire < fires; fire++) {
			float own = random(scene.star.seed(), fire, 15);
			float around = fire * 2.39996F;
			boolean hole = scene.star.danger() > 0;
			double edge = hole ? scene.hole * StarFury.edge(scene.star, Math.atan2(Mth.sin(around), Mth.cos(around))) : scene.hole;
			double out = edge * (hole ? 0.45 + 0.52 * own : 0.3 + 0.6 * own);
			float life = StarShow.smooth(t, 20 + 50 * own, 60 + 50 * own) * (1 - StarShow.smooth(t, 380 + 420 * random(scene.star.seed(), fire, 16), 560 + 380 * random(scene.star.seed(), fire, 16)));
			if (life <= 0) {
				continue;
			}
			double x = scene.ground.x + Mth.cos(around) * out;
			double z = scene.ground.z + Mth.sin(around) * out;
			if (!there(scene, x, z)) {
				continue;
			}
			double y = height(scene, x, z);
			float big = (0.9F + 0.9F * random(scene.star.seed(), fire, 17)) * life;
			for (int tongue = 0; tongue < 4; tongue++) {
				float along = Mth.frac(tongue / 4F + t * (0.045F + 0.015F * own) + own * 3);
				puff(scene, x + 0.25F * Mth.sin(t * 0.21F + tongue * 2 + fire), y + along * 1.7F * big, z + 0.25F * Mth.cos(t * 0.17F + tongue * 3 + fire), big * (0.62F - 0.5F * along), 0.86F - 0.52F * along,
						StarShow.smooth(along, 0.75F, 1.1F), 0, t * 0.12F, 860 + fire * 5 + tongue);
			}
		}
	}

	// ---- Painting

	private static void paint(Scene scene, CameraRenderState camera, PoseStack pose, SubmitNodeCollector collector) {
		if (count == 0) {
			return;
		}
		for (int index = 0; index < count; index++) {
			int at = index * FIELDS;
			float far = PUFFS[at] * PUFFS[at] + PUFFS[at + 1] * PUFFS[at + 1] + PUFFS[at + 2] * PUFFS[at + 2];
			ORDER[index] = (long) Float.floatToIntBits(far) << 32 | index;
		}
		Arrays.sort(ORDER, 0, count);
		// Drawn after this method: the numbers of this picture must not move until then.
		float[] puffs = Arrays.copyOf(PUFFS, count * FIELDS);
		int[] order = new int[count];
		for (int index = 0; index < count; index++) {
			order[index] = (int) ORDER[index];
		}
		// Past the end of the picture, everything is drawn closer and smaller, which looks the same.
		double away = scene.middle.distanceTo(camera.pos);
		float shrunk = (float) Math.min(1, camera.depthFar * 0.8 / (away + scene.fire * 2));
		float night = StarSky.night();
		float glow = 0.55F * (float) Math.exp(-scene.t / 60);
		int sky = ARGB.colorFromFloat(1, Math.min(1, Mth.lerp(night, 1, 0.36F) + glow), Math.min(1, Mth.lerp(night, 1, 0.34F) + glow * 0.6F), Math.min(1, Mth.lerp(night, 1, 0.42F) + glow * 0.35F));
		Vec3 heart = scene.middle.add(0, rise(scene) * 0.8, 0).subtract(camera.pos);
		if (!StarRenderer.simplified()) {
			for (int index : order) {
				open(puffs, index * FIELDS);
			}
		}
		if (StarRenderer.simplified()) {
			collector.submitCustomGeometry(pose, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> {
				for (int index : order) {
					plain(matrix, buffer, puffs, index * FIELDS, shrunk, sky);
				}
			});
			return;
		}
		float time = scene.t / 20;
		for (boolean hot : scene.vast() && scene.t < BLINDING ? new boolean[] {true, false} : new boolean[] {false}) {
			collector.submitCustomGeometry(pose, hot ? StarPipelines.FLAT_PUFFS : StarPipelines.puffs(), (matrix, buffer) -> {
				for (int index : order) {
					if (puffs[index * FIELDS + 10] > 0 == hot) {
						square(matrix, buffer, puffs, index * FIELDS, shrunk, sky, heart, time);
					}
				}
			});
		}
	}

	/**
	 * Smoke never puts its whole self in the player's face: it opens before them. A ball as big as a hill shrinks instead: full of
	 * holes, it would hide nothing, and everything behind it would have to be painted too.
	 */
	private static void open(float[] puffs, int at) {
		float size = puffs[at + 3];
		float away = Mth.sqrt(puffs[at] * puffs[at] + puffs[at + 1] * puffs[at + 1] + puffs[at + 2] * puffs[at + 2]);
		float close = 1 - StarShow.smooth(away, size, size * 3.2F);
		float hill = StarShow.smooth(size, 7, 14);
		puffs[at + 5] = Math.max(puffs[at + 5], 0.92F * close * (1 - hill));
		puffs[at + 3] = size * (1 - 0.8F * close * hill);
	}

	/** What to multiply a place by, to bring it closer by so many blocks. */
	private static float closer(double blocks, double far) {
		return (float) Math.clamp(1 - Math.min(blocks, far * 0.9) / Math.max(far, 1.0E-6), 0.05, 0.99);
	}

	private static float pixels(float size) {
		return Math.clamp(Math.round(size * 5), 5, 22) + Math.max(0, Math.round((size - 5) * 1.3F));
	}

	private static void square(PoseStack.Pose pose, VertexConsumer buffer, float[] puffs, int at, float shrunk, int sky, Vec3 heart, float time) {
		Vec3 middle = new Vec3(puffs[at], puffs[at + 1], puffs[at + 2]);
		float size = puffs[at + 3];
		Vec3 forward = middle.normalize();
		Vec3 right = forward.cross(Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(forward);
		float gone = puffs[at + 5];
		// Pixels of the same size as those of the blocks up close, and never too many.
		float pixels = pixels(size);
		Vec3 fire = heart.subtract(middle).normalize();
		int light = ARGB.color(puffs[at + 9], sky);
		// The square touches the front of the ball, a little closer than the shader will ever ask for.
		double far = middle.length();
		float front = puffs[at + 10] > 0 ? 0.99F : closer(size * 0.82, far);
		for (int corner = 0; corner < 4; corner++) {
			float x = corner == 0 || corner == 3 ? -1 : 1;
			float y = corner < 2 ? -1 : 1;
			Vec3 place = middle.add(right.scale(x * size)).add(up.scale(y * size)).scale(shrunk * front);
			buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(light).setUv(x, y).setUv1(Math.round(puffs[at + 4] * 1_000), Math.round(gone * 1_000))
					.setUv2((int) puffs[at + 8], Math.round(puffs[at + 6] * 1_000)).setUv3(puffs[at + 7], pixels + front).setNormal((float) fire.x, (float) fire.y, (float) fire.z).setLineWidth(time);
		}
	}

	/** The same without any of our shaders: three plain squares that make a rough ball, and a lighter one on top. */
	private static void plain(PoseStack.Pose pose, VertexConsumer buffer, float[] puffs, int at, float shrunk, int sky) {
		Vec3 middle = new Vec3(puffs[at], puffs[at + 1], puffs[at + 2]);
		float size = puffs[at + 3] * (1 - puffs[at + 5]) * 0.92F;
		if (middle.length() < size * 1.3F) {
			return;
		}
		Vec3 forward = middle.normalize();
		Vec3 right = forward.cross(Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(forward);
		float heat = puffs[at + 4];
		float burning = StarShow.smooth(heat, 0.12F, 0.35F);
		int seed = (int) puffs[at + 8];
		int shadow = ARGB.linearLerp(puffs[at + 9], 0xFF2A2329, 0xFF6B5A48) + (seed % 3) * 0x040404;
		int smoke = ARGB.linearLerp(puffs[at + 9], 0xFF5A5152, 0xFF9C876C) + (seed % 3) * 0x050505;
		int dark = ARGB.linearLerp(burning, ARGB.multiply(shadow, sky), HeatColor.of(Math.min(0.8F, heat * 0.8F)));
		int pale = ARGB.linearLerp(burning, ARGB.multiply(smoke, sky), HeatColor.of(Math.min(0.86F, heat)));
		disc(pose, buffer, middle, right, up, size, dark, shrunk);
		disc(pose, buffer, middle.add(up.scale(size * 0.22)).subtract(right.scale(size * 0.18)).subtract(forward.scale(size * 0.05)), right, up, size * 0.6F, pale, shrunk);
	}

	private static void disc(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, Vec3 right, Vec3 up, float size, int color, float shrunk) {
		for (int part = 0; part < 3; part++) {
			float wide = size * (part == 0 ? 1 : part == 1 ? 0.45F : 0.76F);
			float high = size * (part == 0 ? 0.45F : part == 1 ? 1 : 0.76F);
			for (int corner = 0; corner < 4; corner++) {
				Vec3 place = middle.add(right.scale(corner == 0 || corner == 3 ? -wide : wide)).add(up.scale(corner < 2 ? -high : high)).scale(shrunk);
				buffer.addVertex(pose, (float) place.x, (float) place.y, (float) place.z).setColor(ARGB.opaque(color));
			}
		}
	}

	// ---- Pure light

	private static void light(Scene scene, boolean flashes, PoseStack pose, SubmitNodeCollector collector) {
		float t = scene.t;
		Vec3 middle = scene.middle.subtract(scene.camera);
		Vec3 ground = scene.ground.subtract(scene.camera);
		float force = flashes ? 0.35F + 0.65F * ProtostarConfig.get().flashStrength() : 0.25F;
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			if (t < 16) {
				// The star strikes the ground before it opens.
				strike(matrix, buffer, middle, ground, Math.min(9, scene.fire * 0.16F) * (1 - t / 16), force * (1 - t / 16));
			}
			float pressed = 3 + t * 5.5F;
			float reach = (float) scene.fury.wave() * 0.9F;
			if (pressed < reach) {
				pressure(matrix, buffer, middle, scene.star.seed(), pressed, force * 0.55F * (float) Math.pow(1 - pressed / reach, 1.3));
			}
			float after = 3 + (t - scene.second) * 7;
			if (scene.second > 0 && t > scene.second && after < reach) {
				// The second one leans the other way.
				pressure(matrix, buffer, middle, scene.star.seed() + 77, after, force * 0.8F * (float) Math.pow(1 - after / reach, 1.2));
			}
			embers(matrix, buffer, scene);
		});
	}

	private static void strike(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, float width, float alpha) {
		Vec3 side = to.subtract(from).cross(from).normalize();
		int bright = ARGB.color(alpha, 0xFFF7DC);
		int soft = ARGB.color(alpha * 0.6F, 0xFFB35C);
		int gone = ARGB.color(0, 0xFFB35C);
		StarRenderer.quad(pose, buffer, from.subtract(side.scale(width)), bright, from.add(side.scale(width)), bright, to.add(side.scale(width)), bright, to.subtract(side.scale(width)), bright);
		for (int way = -1; way <= 1; way += 2) {
			StarRenderer.quad(pose, buffer, from.add(side.scale(way * width)), soft, from.add(side.scale(way * width * 4)), gone, to.add(side.scale(way * width * 4)), gone, to.add(side.scale(way * width)), soft);
		}
	}

	/** A ring of pressed air, a little tilted, that cuts the sky in two. */
	private static void pressure(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, int seed, float out, float alpha) {
		int steps = 96;
		float tilt = 0.1F + 0.12F * random(seed, 0, 20);
		float turn = random(seed, 1, 20) * Mth.TWO_PI;
		float thin = Math.min(5, 1.2F + out * 0.05F);
		int bright = ARGB.color(alpha, 0xFFF1DA);
		int inside = ARGB.color(0, 0xFF9A4A);
		for (int step = 0; step < steps; step++) {
			Vec3 a = around(middle, Mth.TWO_PI * step / steps, tilt, turn);
			Vec3 b = around(middle, Mth.TWO_PI * (step + 1) / steps, tilt, turn);
			StarRenderer.quad(pose, buffer, middle.add(a.scale(out)), bright, middle.add(b.scale(out)), bright, middle.add(b.scale(out - thin * 5)), inside, middle.add(a.scale(out - thin * 5)), inside);
			StarRenderer.quad(pose, buffer, middle.add(a.scale(out)), bright, middle.add(b.scale(out)), bright, middle.add(b.scale(out + thin)), inside, middle.add(a.scale(out + thin)), inside);
			StarRenderer.quad(pose, buffer, middle.add(a.scale(out)).add(0, -thin, 0), inside, middle.add(b.scale(out)).add(0, -thin, 0), inside, middle.add(b.scale(out)), bright, middle.add(a.scale(out)), bright);
			StarRenderer.quad(pose, buffer, middle.add(a.scale(out)).add(0, thin, 0), inside, middle.add(b.scale(out)).add(0, thin, 0), inside, middle.add(b.scale(out)), bright, middle.add(a.scale(out)), bright);
		}
	}

	private static Vec3 around(Vec3 middle, float angle, float tilt, float turn) {
		return new Vec3(Mth.cos(angle), Mth.sin(angle - turn) * tilt, Mth.sin(angle));
	}

	private static final int VEIL_STEPS = 72;
	private static final int VEIL_THREADS = 4;

	/** Long after the fire: a ring of thin light that never stops growing, high over the crater, in the colours of the star. */
	private static void veil(Scene scene, PoseStack pose, SubmitNodeCollector collector) {
		float t = scene.t;
		float left = StarShow.smooth(t, 150, 420) * (1 - StarShow.smooth(t, 820, Collapse.BURST_TICKS - 20));
		if (left <= 0) {
			return;
		}
		int kind = scene.star.tint();
		Vec3 middle = scene.middle.add(0, scene.fire * 0.55, 0).subtract(scene.camera);
		int seed = scene.star.seed();
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			for (int thread = 0; thread < VEIL_THREADS; thread++) {
				float own = random(seed, thread, 25);
				float out = scene.fire * (0.95F + 0.2F * thread + 0.75F * grow(t - 150, 500));
				float high = scene.fire * (0.2F + 0.12F * thread) * (0.7F + 0.6F * own);
				float tilt = 0.16F + 0.16F * own;
				float turn = own * Mth.TWO_PI + t * 0.0006F * (thread % 2 == 0 ? 1 : -1);
				// Red outside, the colour of the star inside: what glows in the real ones, long after.
				int warm = thread == VEIL_THREADS - 1 ? 0xFFFF5A5F : StarTint.of(kind, 0.5F + 0.12F * thread);
				for (int step = 0; step < VEIL_STEPS; step++) {
					float a = Mth.TWO_PI * step / VEIL_STEPS;
					float b = Mth.TWO_PI * (step + 1) / VEIL_STEPS;
					int colorA = ARGB.color(left * veiled(seed, thread, a, t), warm);
					int colorB = ARGB.color(left * veiled(seed, thread, b, t), warm);
					Vec3 lowA = middle.add(around(a, tilt, turn, out));
					Vec3 lowB = middle.add(around(b, tilt, turn, out));
					Vec3 liftA = new Vec3(0, high * (0.55F + 0.45F * Mth.sin(a * 7 + own * 9 + t * 0.004F)), 0);
					Vec3 liftB = new Vec3(0, high * (0.55F + 0.45F * Mth.sin(b * 7 + own * 9 + t * 0.004F)), 0);
					// A curtain: bright at its hem, and gone at the top.
					StarRenderer.quad(matrix, buffer, lowA, colorA, lowB, colorB, lowB.add(liftB), ARGB.color(0, colorB), lowA.add(liftA), ARGB.color(0, colorA));
					StarRenderer.quad(matrix, buffer, lowA, colorA, lowB, colorB, lowB.subtract(liftB.scale(0.22)), ARGB.color(0, colorB), lowA.subtract(liftA.scale(0.22)), ARGB.color(0, colorA));
				}
			}
		});
	}

	private static Vec3 around(float angle, float tilt, float turn, float out) {
		return new Vec3(Mth.cos(angle) * out, Mth.sin(angle - turn) * tilt * out, Mth.sin(angle) * out);
	}

	private static float veiled(int seed, int thread, float angle, float t) {
		float patch = 0.5F + 0.3F * Mth.sin(angle * 3 + seed % 7 + thread * 2 + t * 0.003F) + 0.2F * Mth.sin(angle * 11 - thread + t * 0.006F);
		return 0.34F * patch * patch;
	}

	/** Slow sparks that rain for a minute. */
	private static void embers(PoseStack.Pose pose, VertexConsumer buffer, Scene scene) {
		float t = scene.t;
		float left = StarShow.smooth(t, 24, 60) * (1 - StarShow.smooth(t, 700, Collapse.BURST_TICKS - 40));
		if (left <= 0 || !ProtostarConfig.get().animations()) {
			return;
		}
		double wide = scene.hole + 14;
		double high = 26 * Math.max(1, Math.sqrt(scene.scale));
		int embers = scene.vast() ? 260 : 110;
		for (int ember = 0; ember < embers; ember++) {
			float own = random(scene.star.seed(), ember, 18);
			float fall = Mth.frac(own + t * (0.0016F + 0.0016F * random(scene.star.seed(), ember, 19)));
			double x = scene.ground.x + (random(scene.star.seed(), ember, 21) * 2 - 1) * wide + 1.2 * Mth.sin(t * 0.03F + ember);
			double z = scene.ground.z + (random(scene.star.seed(), ember, 22) * 2 - 1) * wide + 1.2 * Mth.cos(t * 0.026F + ember * 2);
			Vec3 place = new Vec3(x, scene.ground.y - 1 + high * (1 - fall), z).subtract(scene.camera);
			float blink = 0.55F + 0.45F * Mth.sin(t * 0.3F + ember * 1.7F);
			int color = ARGB.color(left * blink * (float) Math.min(1, 6 * fall) * (1 - StarShow.smooth(fall, 0.85F, 1)), HeatColor.of(0.45F + 0.3F * own));
			Vec3 forward = place.normalize();
			Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize().scale(0.05 + 0.05 * own);
			Vec3 up = right.cross(forward);
			StarRenderer.quad(pose, buffer, place.subtract(right).subtract(up), color, place.add(right).subtract(up), color, place.add(right).add(up), color, place.subtract(right).add(up), color);
		}
	}

	/** Just before: dust and light fall into the star from all around, faster and faster. */
	static void swallow(StarView star, float age, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		float t = (age - 40) / (Collapse.TICKS - Collapse.HELD - 40);
		if (t <= 0 || t >= 1 || !ProtostarConfig.get().animations()) {
			return;
		}
		Vec3 middle = star.centre().subtract(camera);
		float scale = (float) StarFury.of(star).scale();
		float reach = 16 + 14 * scale;
		float thick = Math.max(1, (float) Math.sqrt(scale));
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			int streaks = scale > VAST ? 240 : 120;
			for (int streak = 0; streak < streaks; streak++) {
				float own = random(star.seed(), streak, 23);
				float up = 1 - 2 * (streak + 0.5F) / streaks;
				float flat = Mth.sqrt(1 - up * up);
				float around = streak * 2.39996F;
				Vec3 out = new Vec3(Mth.cos(around) * flat, up, Mth.sin(around) * flat);
				float fallen = Mth.frac(own + (age * age - 1_600) * 0.00011F * (0.7F + 0.6F * own));
				float near = reach * (1 - fallen * fallen);
				float far = Math.min(reach, near + (1.2F + 5 * fallen * t) * thick);
				float alpha = 0.55F * t * StarShow.smooth(fallen, 0, 0.35F);
				Vec3 from = middle.add(out.scale(near));
				Vec3 to = middle.add(out.scale(far));
				Vec3 side = to.subtract(from).cross(from).normalize().scale((0.035 + 0.03 * own) * thick);
				int bright = ARGB.color(alpha, HeatColor.of(0.55F + 0.35F * own));
				int gone = ARGB.color(0, bright);
				StarRenderer.quad(matrix, buffer, from.subtract(side), bright, from.add(side), bright, to.add(side), gone, to.subtract(side), gone);
			}
		});
	}
}
