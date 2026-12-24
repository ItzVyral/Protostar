package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.dome.ClientDomes;
import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.client.lens.HoleLook;
import fr.vyral.protostar.client.lens.HoleRenderer;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the stars. They do not belong to any chunk here, so they stay in the sky when their base is far out of sight:
 * past the end of the picture, they are drawn closer and smaller, which looks the same.
 */
public final class StarRenderer {
	private static final int MAGNETISM = 0x9D86FF;
	private static final double SEEN_BY_NIGHT = 1_024;
	private static final double SEEN_BY_DAY = 512;
	/** More for each block of its radius. */
	private static final double SEEN_BIGGER = 16;
	private static final double SEEN_UNDER_WATER = 32;
	/** The ring and its lines are part of the base: nobody needs them from the horizon. */
	private static final double LINES_SEEN = 224;
	/** The ring of light of the birth, in blocks for each tick. */
	static final float SWEEP = 4;
	private static final float SWEEP_REACH = 160;

	/** How many stars were drawn in the last picture, for the tests: a star must never be missing without a reason. */
	private static int drawn;

	private StarRenderer() {
	}

	public static int drawn() {
		return drawn;
	}

	public static void initialize() {
		LevelRenderEvents.COLLECT_SUBMITS.register(StarRenderer::submit);
	}

	private static ClientLevel level() {
		return Minecraft.getInstance().level;
	}

	/** Whether the player, or a fast machine, wants the plain look. */
	public static boolean simplified() {
		return switch (ProtostarConfig.get().starQuality()) {
			case "simple" -> true;
			case "full" -> false;
			default -> Minecraft.getInstance().options.graphicsPreset().get() == GraphicsPreset.FAST;
		};
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		drawn = 0;
		if (level == null || ClientStars.all().isEmpty()) {
			return;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float partialTick = context.levelState().worldPartialTicks;
		for (ClientStar star : ClientStars.all()) {
			draw(star, level.getGameTime(), partialTick, camera, context);
		}
	}

	private static void draw(ClientStar star, long gameTime, float partialTick, CameraRenderState camera, LevelSubmitContext context) {
		StarView view = star.view();
		StarShow show = StarCues.flashesAllowed() ? StarShow.of(star, gameTime, partialTick) : StarComfort.calm(StarShow.of(star, gameTime, partialTick));
		PoseStack pose = context.poseStack();
		SubmitNodeCollector collector = context.submitNodeCollector();
		Vec3 centre = star.centre(gameTime, partialTick);
		Vec3 middle = centre.subtract(camera.pos);
		double distance = middle.length();
		if (camera.fogType != FogType.NONE && distance > SEEN_UNDER_WATER) {
			return;
		}
		float seconds = star.seconds(partialTick);
		float age = star.age(gameTime, partialTick);
		// Under a dome, the lines of the ring are only a memory of what held it before.
		float standing = pylonsSeen(view, camera.pos) * (ClientDomes.stand(view.anchor()) ? 0.35F : 1);
		double cage = Math.max(18, show.radius() * 1.3);
		if (standing > 0 && distance < LINES_SEEN + show.radius() && camera.cullFrustum.isVisible(new AABB(view.anchor()).inflate(cage, 0, cage).expandTowards(0, centre.y - view.anchor().getY() + cage, 0))) {
			lines(view, centre, show, standing, StarShow.alert(star, gameTime, partialTick), star.age(gameTime, partialTick), seconds, camera.pos, pose, collector);
		}
		if (DangerZone.shown(view) && distance < DangerZone.SEEN + view.danger()) {
			star.zone.draw(level(), view, star.age(gameTime, partialTick), StarCues.flashesAllowed(), camera.pos, pose, collector);
		}
		// The first light of the star, or the last one.
		float born = view.phase() == StarPhase.BURST ? star.blown(gameTime, partialTick) : star.sinceBirth(gameTime, partialTick);
		boolean over = view.phase() == StarPhase.BURST;
		float bright = SWEEP_REACH + 3 * view.radius();
		float far = over ? (float) StarFury.of(view).wave() : bright;
		if (born * SWEEP < far && distance < Math.max(LINES_SEEN, far)) {
			float strength = StarComfort.sweep(StarCues.flashesAllowed(), ProtostarConfig.get().flashStrength());
			sweep(centre, born * SWEEP, far, show.kind(), show.heat(), over ? strength * 1.5F : strength, over ? 7 : 3, camera.pos, pose, collector);
		}
		float changed = view.phase() == StarPhase.TURNING ? star.age(gameTime, partialTick) - StarShow.wave(star) : -1;
		if (changed >= 0 && changed * SWEEP < bright && distance < LINES_SEEN + 3 * view.radius()) {
			sweep(centre, changed * SWEEP, bright, show.kind(), show.heat(), 1.1F * StarComfort.sweep(StarCues.flashesAllowed(), ProtostarConfig.get().flashStrength()), 3, camera.pos, pose, collector);
		}
		if (view.phase() == StarPhase.COLLAPSING) {
			StarBlast.swallow(view, star.age(gameTime, partialTick), camera.pos, pose, collector);
		} else if (over && born >= 0) {
			StarBlast.draw(star, born, camera, level(), pose, collector);
			if (view.stage() == StarStage.BLACK_HOLE) {
				HoleBlast.jets(view, born, camera.pos, pose, collector);
			}
		}
		if (show.radius() <= 0) {
			if (show.halo() > 0) {
				halo(show, star, gameTime, partialTick, seconds, middle, 2, 1, 1, simplified(), pose, collector);
			}
			return;
		}
		// Seen from everywhere, however far the land is loaded.
		QuasarJets.draw(star, gameTime, partialTick, show.radius(), camera, pose, collector);
		float night = StarSky.night();
		double seen = Mth.lerp(night, SEEN_BY_DAY, SEEN_BY_NIGHT) + SEEN_BIGGER * view.radius();
		if (distance > seen) {
			return;
		}
		float faded = (float) Math.clamp((seen - distance) / (seen * 0.25), 0, 1);
		float radius = show.radius();
		double furthest = camera.depthFar * 0.9;
		if (distance > furthest) {
			middle = middle.scale(furthest / distance);
			radius *= (float) (furthest / distance);
			distance = furthest;
		}
		// The land may be lit by a star that is behind the player.
		float apparent = (float) (radius / Math.max(1, distance) * camera.projectionMatrix.m11() * Minecraft.getInstance().getWindow().getHeight() / 2);
		PulsarBeams.draw(star, show, gameTime, partialTick, apparent, camera.pos, camera.cullFrustum,
				level(), pose, collector);
		EruptionShow.draw(star, show, gameTime, partialTick, seconds, camera.pos, pose, collector);
		// Around a hole, the picture is bent further than any glow goes.
		double reach = radius * StarMesh.HALO * 1.5;
		if (!camera.cullFrustum.isVisible(new AABB(camera.pos.add(middle), camera.pos.add(middle)).inflate(reach))) {
			return;
		}
		drawn++;
		double inside = Math.max(0.1, Math.sqrt(Math.max(0.01, distance * distance - radius * radius)));
		float pixels = (float) (radius / inside * camera.projectionMatrix.m11() * Minecraft.getInstance().getWindow().getHeight() / 2);
		boolean simple = simplified();
		if (show.kind() == StarTint.HOLE && show.glare() <= 0) {
			// Before its end, the disc races.
			float race = view.phase() == StarPhase.COLLAPSING ? 0.0009F * age * age : 0;
			HoleRenderer.draw(new HoleLook(radius, show.heat() * (view.asleep() ? 0.7F : 1) + star.white(partialTick), show.open(), show.bend(), show.strain(), seconds + race, view.seed(), star.mealColor(gameTime, partialTick), faded, false, ClientDomes.stand(view.anchor())), middle, pixels, simple, pose, collector);
			if (pixels < 4) {
				halo(show, star, gameTime, partialTick, seconds, middle, Math.max(radius, radius * 3 / Math.max(pixels, 0.2F)), 0.8F * faded * show.heat() * show.open(), night, simple, pose, collector);
			}
			return;
		}
		StarLook look = look(star, show, gameTime, partialTick, seconds);
		float grains = grains(star, show);
		Vec3 place = middle;
		float ball = radius;
		if (pixels >= 5) {
			int quads = pixels >= 900 ? 28 : pixels >= 400 ? 20 : pixels >= 120 ? 12 : pixels >= 30 ? 6 : 4;
			if (simple) {
				collector.submitCustomGeometry(pose, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> SimpleStar.surface(matrix, buffer, look, place, ball));
			} else {
				collector.submitCustomGeometry(pose, StarPipelines.SURFACE, (matrix, buffer) -> StarMesh.surface(matrix, buffer, look, place, ball, quads, grains));
			}
		}
		ClientFights.ClientFight fight = view.phase() == StarPhase.SQUEEZING ? ClientFights.at(view.anchor()) : null;
		if (fight != null && fight.swell(partialTick) > 0.02F && pixels >= 5 && !simple) {
			float swell = fight.swell(partialTick);
			Vec3 out = DomeShape.at(DomeShape.angle(fight.bulge()), 1, 0.05).normalize();
			Vec3 bulge = middle.add(out.scale(ball * (0.5 + 0.34 * swell)));
			float wide = ball * (0.44F + 0.16F * swell) * (1 + 0.03F * Mth.sin(age * 0.7F));
			collector.submitCustomGeometry(pose, StarPipelines.SURFACE, (matrix, buffer) -> StarMesh.surface(matrix, buffer, look, bulge, wide, 14, grains));
		}
		// From very far, a dot that keeps shining: never smaller than three pixels.
		float size = Math.max(radius, radius * 3 / Math.max(pixels, 0.2F));
		float strength = Mth.lerp(night, 0.8F, 0.95F) * faded * (view.asleep() ? 0.5F : 1);
		halo(show, star, gameTime, partialTick, seconds, middle, size, strength, Mth.lerp(night, 0.1F, 1), simple, pose, collector);
		boolean burning = view.phase().alight() && show.kind() != StarTint.PULSAR;
		int flames = simple || !burning ? 0 : pixels >= 400 ? 8 : pixels >= 120 ? 5 : pixels >= 30 ? 3 : 0;
		if (show.kind() == StarTint.GIANT) {
			flames *= 2;
		}
		int count = flames;
		if (flames > 0) {
			collector.submitCustomGeometry(pose, StarPipelines.FLAMES, (matrix, buffer) -> StarMesh.flames(matrix, buffer, look, place, ball, count, grains));
		}
	}

	/** The pixels of its surface: those of its real size, even while a show makes it swell or fall into itself. */
	private static float grains(ClientStar star, StarShow show) {
		StarStage stage = show.kind() == star.view().tint() ? star.view().stage() : show.kind() == StarTint.GIANT ? StarStage.BLUE_GIANT : show.kind() == StarTint.PULSAR ? StarStage.PULSAR : StarStage.YELLOW_DWARF;
		return StarMesh.pixels((float) StarBalance.radius(stage, star.view().mass()));
	}

	private static StarLook look(ClientStar star, StarShow show, long gameTime, float partialTick, float seconds) {
		int meal = show.violet() > 0 ? ARGB.color(show.violet(), MAGNETISM) : star.mealColor(gameTime, partialTick);
		return new StarLook(seconds, show.heat() * (star.view().asleep() ? 0.85F : 1), show.strain(), star.view().seed(), show.glare(), meal,
				show.kind() == StarTint.PULSAR && meal >>> 24 == 0 ? PulsarBeams.direction(star, gameTime, partialTick) : star.mealSide(), show.kind());
	}

	private static void halo(StarShow show, ClientStar star, long gameTime, float partialTick, float seconds, Vec3 middle, float radius, float strength, float reach, boolean simple,
			PoseStack pose, SubmitNodeCollector collector) {
		StarLook look = look(star, show, gameTime, partialTick, seconds);
		// Around a giant the glow is shorter: it would hide the whole sky.
		float size = radius * Math.max(1, 0.4F + 0.6F * show.halo()) * (show.kind() == StarTint.GIANT ? 0.8F : show.kind() == StarTint.PULSAR ? 1.7F : 1);
		float light = strength * Math.min(1, show.halo());
		if (simple) {
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> SimpleStar.halo(matrix, buffer, look, middle, radius, size / radius, light, reach, show.violet()));
		} else {
			collector.submitCustomGeometry(pose, StarPipelines.HALO, (matrix, buffer) -> StarMesh.halo(matrix, buffer, look, middle, radius, size / radius, light, reach, show.violet(), radius > 0.3F ? grains(star, show) : 0));
		}
	}

	// ---- What holds it

	/** The lines fade where the pylons do: past the end of the landscape, they would hang from nothing. */
	private static float pylonsSeen(StarView view, Vec3 camera) {
		double end = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
		double away = Vec3.atCenterOf(view.anchor()).subtract(camera).horizontalDistance();
		return (float) Math.clamp((end - away) / 24, 0, 1);
	}

	/** The lines hold a giant tightly, and leave some room around a pulsar. */
	private static float cage(StarShow show) {
		return show.kind() == StarTint.GIANT ? 1 : show.kind() == StarTint.PULSAR ? 1.7F : show.kind() == StarTint.HOLE ? 2.2F : 1;
	}

	/** The ring that links the heads, and the eight lines that rise from them to the star. */
	private static void lines(StarView view, Vec3 middle, StarShow show, float strength, float alert, float age, float seconds, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		boolean igniting = view.phase() == StarPhase.IGNITING;
		float beams = strength * show.beams() * (view.asleep() ? 0.3F : 1);
		if (beams <= 0) {
			return;
		}
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
				float lit = !igniting ? 1 : Math.clamp((age - pylon * Ignition.PYLON_STEP) / 10, 0F, 1F);
				if (lit <= 0 || !view.stands(pylon)) {
					continue;
				}
				Vec3 tip = Pylons.tip(view.anchor(), pylon);
				if (igniting) {
					MagnetLines.beam(matrix, buffer, camera, tip, middle, lit * beams, age, age > Ignition.CONVERGENCE);
				} else {
					MagnetLines.hold(matrix, buffer, camera, tip, middle, show.radius() * cage(show), lit * beams * (1 - 0.35F * show.strain()) * (1 + 0.7F * alert), seconds, show.strain(), alert);
				}
				if (view.stands((pylon + 1) % Pylons.COUNT) && (!igniting || age > (pylon + 1) * Ignition.PYLON_STEP)) {
					MagnetLines.ring(matrix, buffer, camera, view.anchor(), pylon, beams, seconds, alert);
				}
			}
		});
	}

	/** The first light of the star runs over the ground, up to the horizon. */
	private static void sweep(Vec3 middle, float reach, float far, int kind, float heat, float strength, float high, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || reach < 1) {
			return;
		}
		int steps = 96;
		float left = 1 - reach / far;
		int color = ARGB.color(strength * left, StarTint.of(kind, Math.max(heat, 0.6F)));
		int gone = ARGB.color(0, color);
		int[] heights = new int[steps];
		for (int step = 0; step < steps; step++) {
			float angle = Mth.TWO_PI * step / steps;
			heights[step] = Math.max(level.getMinY(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(middle.x + Mth.cos(angle) * reach), Mth.floor(middle.z + Mth.sin(angle) * reach)));
		}
		// Wide enough to look past a house on both sides.
		int sides = Math.clamp(Math.round(5 / (Mth.TWO_PI * reach / steps)), 2, 12);
		Vec3[] ground = new Vec3[steps + 1];
		for (int step = 0; step <= steps; step++) {
			float angle = Mth.TWO_PI * (step % steps) / steps;
			// It flows around a house or a trunk, and never climbs it.
			int y = heights[step % steps];
			for (int beside = -sides; beside <= sides; beside++) {
				y = Math.min(y, heights[Math.floorMod(step + beside, steps)]);
			}
			ground[step] = new Vec3(middle.x + Mth.cos(angle) * reach, y + 0.05, middle.z + Mth.sin(angle) * reach).subtract(camera);
		}
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			for (int step = 0; step < steps; step++) {
				Vec3 a = ground[step];
				Vec3 b = ground[step + 1];
				// A curtain that leans back towards the star.
				Vec3 backA = middle.subtract(camera).subtract(a).multiply(1, 0, 1).normalize().scale(5 + reach * 0.05);
				Vec3 backB = middle.subtract(camera).subtract(b).multiply(1, 0, 1).normalize().scale(5 + reach * 0.05);
				quad(matrix, buffer, a, color, b, color, b.add(0, high, 0).add(backB.scale(0.4)), gone, a.add(0, high, 0).add(backA.scale(0.4)), gone);
				quad(matrix, buffer, a, color, b, color, b.add(backB), gone, a.add(backA), gone);
				// Its front is soft too: a light has no lip.
				quad(matrix, buffer, a, color, b, color, b.subtract(backB.normalize().scale(2.5)), gone, a.subtract(backA.normalize().scale(2.5)), gone);
			}
		});
	}

	public static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, int colorA, Vec3 b, int colorB, Vec3 c, int colorC, Vec3 d, int colorD) {
		corner(pose, buffer, a, colorA);
		corner(pose, buffer, b, colorB);
		corner(pose, buffer, c, colorC);
		corner(pose, buffer, d, colorD);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, Vec3 point, int color) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
