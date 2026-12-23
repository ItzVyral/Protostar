package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.client.lens.HoleLook;
import fr.vyral.protostar.client.lens.HoleRenderer;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.ApheliaPayload;
import java.util.Comparator;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the players know of Aphélie: its white holes over the Wound, and which way to go, there and here. */
public final class ApheliaSky {
	/** Of the middle of a white hole, in blocks. */
	private static final float RADIUS = 5.5F;
	private static final double SEEN = 900;
	private static final float OPENING = 90;

	private static @Nullable BlockPos rift;
	private static List<ApheliaPayload.Mouth> mouths = List.of();
	private static List<ApheliaPayload.Scar> scars = List.of();

	private ApheliaSky() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(ApheliaPayload.TYPE, (payload, context) -> {
			rift = payload.rift();
			mouths = payload.mouths();
			scars = payload.scars();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			rift = null;
			mouths = List.of();
			scars = List.of();
		}));
		LevelRenderEvents.COLLECT_SUBMITS.register(ApheliaSky::submit);
		AphelionDome.initialize();
		Cracks.initialize();
		DebrisShow.initialize();
	}

	/** The ground at the foot of the Rift. Null as long as the server has not said it. */
	public static @Nullable BlockPos rift() {
		return rift;
	}

	public static List<ApheliaPayload.Scar> scars() {
		return scars;
	}

	/** In Aphélie, how far the Rift is and which way. Elsewhere, the same for the closest scar. Null when there is nothing to tell. */
	public static @Nullable Component way(ClientLevel level, Vec3 from) {
		boolean there = level.dimension() == Aphelion.LEVEL;
		BlockPos to = there ? rift : scars.stream().map(ApheliaPayload.Scar::foot).filter(foot -> foot.dimension().equals(level.dimension())).map(GlobalPos::pos).min(Comparator.comparingDouble(pos -> pos.distToCenterSqr(from))).orElse(null);
		if (to == null) {
			return null;
		}
		double x = to.getX() + 0.5 - from.x;
		double z = to.getZ() + 0.5 - from.z;
		int direction = Math.floorMod(Math.round((float) (Math.atan2(x, -z) / Mth.TWO_PI * 8)), 8);
		return Component.translatable(there ? "gui.protostar.rift" : "gui.protostar.scar", String.format(java.util.Locale.ROOT, "%,d", Math.round(Math.hypot(x, z))).replace(',', ' '), Component.translatable("direction.protostar." + direction));
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || level.dimension() != Aphelion.LEVEL) {
			return;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float time = (level.getGameTime() % 480_000 + context.levelState().worldPartialTicks) / 20;
		PoseStack pose = context.poseStack();
		for (ApheliaPayload.Mouth mouth : mouths) {
			draw(mouth, level.getGameTime() + context.levelState().worldPartialTicks, time, camera, pose, context.submitNodeCollector());
		}
	}

	private static void draw(ApheliaPayload.Mouth mouth, double now, float time, CameraRenderState camera, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 place = Aphelia.exit(mouth.slot()).subtract(camera.pos);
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
}
