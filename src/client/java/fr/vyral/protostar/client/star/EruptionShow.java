package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.render.StellarLight;
import fr.vyral.protostar.star.Eruption;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A giant about to burst out: an arch of fire grows on the side where the drops will leave, and the pylon below it calls. */
final class EruptionShow {
	private static final int STRANDS = 7;
	private static final int STEPS = 40;
	private static final int SPARKS = 80;
	private static final int GOLD = 0xFFFFC65A;

	private EruptionShow() {
	}

	static void draw(ClientStar star, StarShow show, long gameTime, float partialTick, float seconds, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		StarView view = star.view();
		StarView.Motion motion = view.motion();
		if (motion.eruption() < 0 || view.phase() != StarPhase.BURNING || view.asleep()) {
			return;
		}
		float age = gameTime - motion.eruption() + partialTick;
		if (age < 0 || age > Eruption.END + 40) {
			return;
		}
		Vec3 middle = star.centre(gameTime, partialTick).subtract(camera);
		Vec3 out = Eruption.direction(motion.direction());
		Vec3 tip = Pylons.tip(view.anchor(), Math.floorMod(motion.direction(), Pylons.COUNT)).subtract(camera);
		float grown = StarShow.smooth(age, 0, Eruption.WARNING);
		float torn = StarShow.smooth(age, Eruption.WARNING, Eruption.END + 40);
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			arch(matrix, buffer, middle, out, show.radius(), grown, torn, seconds);
			if (age >= Eruption.WARNING - 4) {
				jet(matrix, buffer, middle, out, show.radius(), age, 1 - StarShow.smooth(age, Eruption.END - 30, Eruption.END + 30));
			}
			// Where to run: the head of that pylon beats, faster and faster, but never faster than the eyes can bear.
			float beat = StarComfort.flashing(0.6F, 0.55F + 0.45F * Mth.sin(StarComfort.quickening(age, Eruption.WARNING)));
			float left = 1 - torn;
			int blue = StarTint.of(StarTint.GIANT, 0.6F);
			StellarLight.glow(matrix, buffer, tip, 2.2 + 2.2 * grown, blue, beat * left);
			pillar(matrix, buffer, tip, 14 + 14 * grown, blue, 0.75F * beat * left);
		});
	}

	/** Threads of fire from one foot to the other, one above the other. */
	private static void arch(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, Vec3 out, float radius, float grown, float torn, float seconds) {
		Vec3 up = new Vec3(0, 1, 0);
		Vec3 aside = out.cross(up).normalize();
		for (int strand = 0; strand < STRANDS; strand++) {
			float own = (float) strand / (STRANDS - 1);
			double spread = 0.24 + 0.22 * own;
			double high = radius * (0.12 + (0.4 + 0.75 * own) * grown + 0.8 * torn * own);
			double lean = 0.1 * (strand % 2 == 0 ? 1 : -1) * (0.4 + own);
			float strength = (0.25F + 0.75F * grown) * (1 - torn) * (0.95F - 0.35F * own);
			// Every point first: two pieces of a thread that share a side leave no notch between them.
			Vec3[] points = new Vec3[STEPS + 1];
			int[] colors = new int[STEPS + 1];
			for (int step = 0; step <= STEPS; step++) {
				double t = (double) step / STEPS;
				double angle = (t * 2 - 1) * spread;
				double arched = Math.pow(Math.sin(t * Math.PI), 0.7);
				double wave = 0.03 * Math.sin(seconds * 3.1 + step * 0.39 + strand * 2);
				Vec3 way = out.scale(Math.cos(angle)).add(aside.scale(Math.sin(angle))).add(up.scale(0.12 + lean * arched + wave * arched)).normalize();
				points[step] = middle.add(way.scale(radius * 0.97 + high * arched));
				// What rises is white, what falls back is blue.
				float heat = 0.95F - 0.4F * own + 0.12F * Mth.sin(seconds * 6 - step * 0.44F + strand);
				colors[step] = ARGB.color(Math.clamp(strength, 0F, 1F), StarTint.of(StarTint.GIANT, heat));
			}
			double width = radius * (0.03 + 0.03 * (1 - own));
			Vec3 side = side(points[0], points[1], points[0], width);
			for (int step = 1; step <= STEPS; step++) {
				Vec3 next = side(points[step - 1], points[Math.min(STEPS, step + 1)], points[step], width);
				thread(pose, buffer, points[step - 1], side, colors[step - 1], points[step], next, colors[step]);
				side = next;
			}
		}
	}

	/** Sparks that leave with the drops: a tail, a head already golden, and a nose that ends in a point. */
	private static void jet(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, Vec3 out, float radius, float age, float strength) {
		Vec3 aside = out.cross(new Vec3(0, 1, 0)).normalize();
		for (int spark = 0; spark < SPARKS; spark++) {
			float run = Mth.frac(age / 26 + spark * 0.618F);
			double turn = (Mth.frac(spark * 0.755F) - 0.5) * 0.5;
			double rise = (Mth.frac(spark * 0.569F) - 0.35) * 0.45;
			Vec3 way = out.scale(Math.cos(turn)).add(aside.scale(Math.sin(turn))).add(0, rise, 0).normalize();
			double far = radius * (0.95 + 4.0 * run);
			Vec3 head = middle.add(way.scale(far)).add(0, -radius * 0.9 * run * run, 0);
			Vec3 foot = middle.add(way.scale(Math.max(radius * 0.95, far - radius * 0.6))).add(0, -radius * 0.75 * run * run, 0);
			float bright = Math.clamp(strength * (1 - run) * 1.2F, 0F, 1F);
			int tail = ARGB.color(0, StarTint.of(StarTint.GIANT, 1 - 0.5F * run));
			int color = ARGB.color(bright, ARGB.linearLerp(0.55F, StarTint.of(StarTint.GIANT, 1 - 0.5F * run), GOLD));
			Vec3 nose = head.add(head.subtract(foot).normalize().scale(radius * 0.35));
			Vec3 side = side(foot, nose, head, radius * 0.07);
			thread(pose, buffer, foot, side, tail, head, side, color);
			thread(pose, buffer, head, side, color, nose, Vec3.ZERO, ARGB.color(bright * 0.6F, color));
		}
	}

	/** Across a thread that goes from one place to the other, for somebody who looks at the point. */
	private static Vec3 side(Vec3 from, Vec3 to, Vec3 point, double width) {
		return to.subtract(from).cross(point).normalize().scale(width);
	}

	private static void thread(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, Vec3 sideA, int colorA, Vec3 b, Vec3 sideB, int colorB) {
		int goneA = ARGB.color(0, colorA);
		int goneB = ARGB.color(0, colorB);
		StarRenderer.quad(pose, buffer, a, colorA, a.add(sideA), goneA, b.add(sideB), goneB, b, colorB);
		StarRenderer.quad(pose, buffer, a, colorA, a.subtract(sideA), goneA, b.subtract(sideB), goneB, b, colorB);
	}

	private static void pillar(PoseStack.Pose pose, VertexConsumer buffer, Vec3 foot, double high, int color, float strength) {
		Vec3 side = new Vec3(0, 1, 0).cross(foot).normalize().scale(0.45);
		int bright = ARGB.color(Math.clamp(strength, 0F, 1F), color);
		int gone = ARGB.color(0, color);
		Vec3 top = foot.add(0, high, 0);
		StarRenderer.quad(pose, buffer, foot, bright, foot.add(side), gone, top, gone, top, gone);
		StarRenderer.quad(pose, buffer, foot, bright, foot.subtract(side), gone, top, gone, top, gone);
	}
}
