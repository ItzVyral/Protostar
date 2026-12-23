package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.client.lens.HoleLook;
import fr.vyral.protostar.client.lens.HoleRenderer;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.ApheliaPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Aphélie from below: its white holes, and the thread of light that tells where it is from very far away. */
public final class ApheliaSky {
	/** Of the middle of a white hole, in blocks. */
	private static final float RADIUS = 5.5F;
	private static final double SEEN = 900;
	private static final double PILLAR_SEEN = 6_000;
	private static final double PILLAR_HIGH = 900;
	private static final float OPENING = 90;

	private static @Nullable BlockPos middle;
	private static List<ApheliaPayload.Mouth> mouths = List.of();

	private ApheliaSky() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(ApheliaPayload.TYPE, (payload, context) -> {
			middle = payload.middle().orElse(null);
			mouths = payload.mouths();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			middle = null;
			mouths = List.of();
		}));
		LevelRenderEvents.COLLECT_SUBMITS.register(ApheliaSky::submit);
	}

	/** Null as long as this world has none. */
	public static @Nullable BlockPos middle() {
		return middle;
	}

	/** How far it is and which way, for somebody who stands there. Null in another world, or as long as there is none. */
	public static @Nullable Component way(ClientLevel level, Vec3 from) {
		if (middle == null || level.dimension() != Level.OVERWORLD) {
			return null;
		}
		double x = middle.getX() + 0.5 - from.x;
		double z = middle.getZ() + 0.5 - from.z;
		int direction = Math.floorMod(Math.round((float) (Math.atan2(x, -z) / Mth.TWO_PI * 8)), 8);
		return Component.translatable("gui.protostar.aphelia", String.format(java.util.Locale.ROOT, "%,d", Math.round(Math.hypot(x, z))).replace(',', ' '), Component.translatable("direction.protostar." + direction));
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (middle == null || level == null || level.dimension() != Level.OVERWORLD) {
			return;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float time = (level.getGameTime() % 480_000 + context.levelState().worldPartialTicks) / 20;
		PoseStack pose = context.poseStack();
		pillar(camera, time, pose, context.submitNodeCollector());
		for (ApheliaPayload.Mouth mouth : mouths) {
			draw(mouth, level.getGameTime() + context.levelState().worldPartialTicks, time, camera, pose, context.submitNodeCollector());
		}
	}

	private static void draw(ApheliaPayload.Mouth mouth, double now, float time, CameraRenderState camera, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 place = Aphelia.exit(middle, mouth.slot()).subtract(camera.pos);
		double distance = place.length();
		float open = StarShow.smooth((float) Math.min(OPENING, now - mouth.opened()), 0, OPENING);
		float radius = RADIUS * open * (1 + 0.03F * Mth.sin(time * 0.9F + mouth.slot()));
		double furthest = camera.depthFar * 0.9;
		if (distance > SEEN || radius <= 0) {
			return;
		}
		if (distance > furthest) {
			radius *= (float) (furthest / distance);
			place = place.scale(furthest / distance);
			distance = furthest;
		}
		if (!camera.cullFrustum.isVisible(new AABB(camera.pos.add(place), camera.pos.add(place)).inflate(radius * 5))) {
			return;
		}
		float faded = (float) Math.clamp((SEEN - distance) / 200, 0, 1);
		float pixels = (float) (radius / Math.max(1, distance) * camera.projectionMatrix.m11() * Minecraft.getInstance().getWindow().getHeight() / 2);
		HoleRenderer.draw(new HoleLook(radius, mouth.busy() ? 1 : 0.55F, mouth.busy() ? 1 : 0.7F, 0.8F, 0, time, mouth.seed(), 0, faded, true), place, pixels, StarRenderer.simplified(), pose, collector);
	}

	/** Thin, pale, and so high that it goes over every hill. Always turned towards the eye. */
	private static void pillar(CameraRenderState camera, float time, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 foot = Vec3.atBottomCenterOf(middle).subtract(camera.pos);
		double distance = Math.hypot(foot.x, foot.z);
		if (distance > PILLAR_SEEN || distance < 0.5) {
			return;
		}
		// As for the stars: past the end of the picture, closer and smaller looks the same.
		double scale = Math.min(1, camera.depthFar * 0.85 / Math.max(distance, 1));
		Vec3 low = foot.scale(scale);
		Vec3 high = foot.add(0, PILLAR_HIGH, 0).scale(scale);
		Vec3 side = new Vec3(-foot.z, 0, foot.x).normalize();
		// It comes out of the ground up close, and out of nothing from afar: its foot must not hang in the air.
		float foot_ = (float) Math.clamp(1 - (distance - 120) / 200, 0.04, 1);
		double wide = (0.35 + distance * 0.0022) * scale;
		float strength = (0.34F + 0.05F * Mth.sin(time * 0.6F)) * (float) Math.clamp((PILLAR_SEEN - distance) / 1_500, 0, 1) * (0.45F + 0.55F * StarSky.night());
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			for (int layer = 0; layer < 2; layer++) {
				double half = layer == 0 ? wide : wide * 4.5;
				int bright = ARGB.color(strength * (layer == 0 ? 1 : 0.4F), 0xFFE9E4FF);
				int gone = ARGB.color(0, 0xFF9FB4FF);
				for (int way = -1; way <= 1; way += 2) {
					Vec3 out = side.scale(way * half);
					Vec3 rise = low.lerp(high, 0.12);
					StarRenderer.quad(matrix, buffer, low, ARGB.color(foot_ * strength * (layer == 0 ? 1 : 0.4F), 0xFFE9E4FF), low.add(out), gone, rise.add(out), gone, rise, bright);
					StarRenderer.quad(matrix, buffer, rise, bright, rise.add(out), gone, high.add(out), gone, high, ARGB.color(strength * 0.05F, 0xFFE9E4FF));
				}
			}
		});
	}
}
