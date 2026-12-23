package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarStage;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The last journey of what a black hole swallows: round and round, longer and thinner, and then nothing. */
final class HoleMeals {
	private static final int TICKS = 50;
	private static final int MOST = 48;
	private static final double TURNS = 2.4;

	private static final class Meal {
		private final BlockPos anchor;
		private final Vec3 at;
		private final ItemStackRenderState model = new ItemStackRenderState();
		private int age;

		private Meal(StarPayloads.Swallowed payload) {
			anchor = payload.anchor();
			at = payload.at();
			Minecraft client = Minecraft.getInstance();
			client.getItemModelResolver().updateForTopItem(model, payload.stack(), ItemDisplayContext.FIXED, client.level, null, 0);
		}
	}

	private static final List<Meal> MEALS = new ArrayList<>();

	private HoleMeals() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Swallowed.TYPE, (payload, context) -> {
			if (ProtostarConfig.get().animations() && MEALS.size() < MOST) {
				MEALS.add(new Meal(payload));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(MEALS::clear));
		ClientTickEvents.END_LEVEL_TICK.register(level -> MEALS.removeIf(meal -> ++meal.age >= TICKS));
		LevelRenderEvents.COLLECT_SUBMITS.register(HoleMeals::submit);
	}

	private static void submit(LevelSubmitContext context) {
		Vec3 camera = context.levelState().cameraRenderState.pos;
		for (Meal meal : MEALS) {
			ClientStar star = ClientStars.at(meal.anchor);
			if (star == null || star.view().stage() != StarStage.BLACK_HOLE) {
				continue;
			}
			float t = Math.clamp((meal.age + context.levelState().worldPartialTicks) / TICKS, 0F, 1F);
			Vec3 middle = star.view().centre();
			Vec3 place = place(meal, star, middle, t);
			Vec3 inward = place.subtract(middle);
			double away = inward.length();
			if (away < star.view().radius() * 0.98) {
				continue;
			}
			// What is closer falls faster: every part of it leaves the others behind.
			float stretched = 1 + 3.5F * t * t;
			PoseStack pose = context.poseStack();
			pose.pushPose();
			pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
			pose.rotate(new Quaternionf().rotationTo(1, 0, 0, (float) (inward.x / away), (float) (inward.y / away), (float) (inward.z / away)));
			// Far away, it is drawn bigger, so that one can still tell what it was.
			float size = 1.2F + (float) Math.max(0, place.distanceTo(camera) - 12) / 24;
			pose.scale(size * stretched, size / (float) Math.sqrt(stretched), size / (float) Math.sqrt(stretched));
			pose.rotateDegrees(Axis.XP, t * 200);
			meal.model.submit(pose, context.submitNodeCollector(), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	private static Vec3 place(Meal meal, ClientStar star, Vec3 middle, float t) {
		int seed = star.view().seed();
		Vec3 from = meal.at.subtract(middle);
		double away = Mth.lerp(Math.pow(t, 1.5), from.length(), star.view().radius() * 0.9);
		Vec3 onDisc = HoleShape.onDisc(seed, HoleShape.angle(seed, from) + TURNS * Mth.TWO_PI * t * t, away);
		// Wherever it came from, it soon turns with everything else.
		return middle.add(from.lerp(onDisc, StarShow.smooth(t, 0, 0.35F)));
	}
}
