package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.render.StellarLight;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The end of a black hole: the land climbs into it, block after block, and then it gives everything back at once. */
final class HoleBlast {
	private static final BlockDisplayContext CONTEXT = BlockDisplayContext.create();
	private static final int MOST = 420;
	private static final int EACH_TICK = 13;
	private static final int FLIGHT = 38;
	private static final double SEEN = 192;
	/** How far the two jets go, and how long they are seen, in blocks and ticks. */
	private static final float JET = 190;
	/** The hole for which these numbers were chosen, as the reach of its crater. A bigger one tears off whole pieces of land. */
	private static final double SMALL = 48;
	private static final float JET_TICKS = 150;

	/** One block on its way in. It is only a picture: the server has already dealt with the real one. */
	private static final class Stream {
		private final StarView star;
		private final Vec3 from;
		private final float turn;
		private final BlockModelRenderState model = new BlockModelRenderState();
		private int age;

		private Stream(StarView star, BlockPos pos, BlockState state, float turn) {
			this.star = star;
			this.turn = turn;
			from = Vec3.atCenterOf(pos);
			new BlockModelResolver(Minecraft.getInstance().getModelManager()).update(model, state, CONTEXT);
		}
	}

	private static final List<Stream> STREAMS = new ArrayList<>();

	private HoleBlast() {
	}

	static void initialize() {
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(STREAMS::clear));
		ClientTickEvents.END_LEVEL_TICK.register(HoleBlast::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(HoleBlast::submit);
	}

	private static void tick(ClientLevel level) {
		STREAMS.removeIf(stream -> ++stream.age >= FLIGHT);
		var player = Minecraft.getInstance().player;
		if (player == null || !ProtostarConfig.get().animations()) {
			return;
		}
		for (ClientStar star : ClientStars.all()) {
			StarView view = star.view();
			float age = star.age(level.getGameTime(), 0);
			if (view.stage() != StarStage.BLACK_HOLE || view.phase() != StarPhase.DEVOURING || view.danger() <= 0 || age >= Collapse.devourTicks(StarFury.of(view)) || view.centre().distanceTo(player.position()) > SEEN + view.danger()) {
				continue;
			}
			RandomSource random = level.getRandom();
			// The ring that is about to go: what the server takes at the next gulp.
			double front = Collapse.devoured(StarFury.of(view), age + 14) * StarFury.of(view).reach();
			for (int count = 0; count < EACH_TICK && STREAMS.size() < MOST; count++) {
				double angle = random.nextDouble() * Mth.TWO_PI;
				double away = Math.max(1, front - random.nextDouble() * 5);
				BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, view.anchor().offset((int) Math.round(Math.cos(angle) * away), 0, (int) Math.round(Math.sin(angle) * away))).below(1 + random.nextInt(3));
				BlockState state = level.getBlockState(pos);
				if (!state.isAir() && state.getFluidState().isEmpty() && !state.hasBlockEntity()) {
					STREAMS.add(new Stream(view, pos, state, 1.2F + 1.6F * random.nextFloat()));
				}
			}
		}
	}

	private static void submit(LevelSubmitContext context) {
		if (STREAMS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		for (Stream stream : STREAMS) {
			float t = Math.clamp((stream.age + context.levelState().worldPartialTicks) / FLIGHT, 0F, 1F);
			Vec3 middle = stream.star.centre().subtract(0, stream.star.phase() == StarPhase.DEVOURING ? Collapse.sunk(stream.star.radius(), 200) : 0, 0);
			Vec3 out = stream.from.subtract(middle);
			double fallen = Math.pow(t, 2.2);
			double turn = stream.turn * fallen * 2;
			// It leaves the ground straight up, then everything turns the same way, faster and faster.
			Vec3 place = middle.add(out.yRot((float) -turn).scale(1 - 0.93 * fallen));
			if (!context.levelState().cameraRenderState.cullFrustum.isVisible(new AABB(place, place).inflate(1))) {
				continue;
			}
			float size = (1 - 0.55F * t * t) * (float) Math.max(1, stream.star.danger() / SMALL * 1.3);
			pose.pushPose();
			pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
			pose.rotateDegrees(Axis.YP, t * t * 400 * stream.turn);
			pose.rotateDegrees(Axis.XP, t * t * 260);
			pose.scale(size, size, size);
			pose.translate(-0.5F, -0.5F, -0.5F);
			stream.model.submit(pose, context.submitNodeCollector(), LightCoordsUtil.pack(10, 6), OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	/** Everything that went in comes out by the two poles, as light. */
	static void jets(StarView star, float since, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		if (since < 0 || since >= JET_TICKS) {
			return;
		}
		Vec3 middle = star.centre().subtract(camera);
		Vec3 axis = HoleShape.axis(star.seed());
		float strength = StarComfort.flashing(0.45F, 1) * (1 - StarShow.smooth(since, JET_TICKS * 0.35F, JET_TICKS));
		float reach = JET * (float) Math.max(1, StarFury.of(star).reach() / SMALL) * (1 - (float) Math.exp(-since / 9));
		float wide = (1.5F + 3.5F * (float) Math.exp(-since / 30)) * (float) (star.radius() / 5);
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
			for (int way = -1; way <= 1; way += 2) {
				Vec3 tip = middle.add(axis.scale(way * reach));
				beam(matrix, buffer, middle, tip, wide * 0.35, 0xFFFFFF, strength);
				beam(matrix, buffer, middle, tip, wide, 0xDCD2FF, 0.55F * strength);
				beam(matrix, buffer, middle, tip, wide * 3.2, 0x9D86FF, 0.22F * strength);
			}
			StellarLight.glow(matrix, buffer, middle, wide * 6, 0xFFF1ECFF, 0.9F * strength);
		});
	}

	/** Bright in its middle, nothing on its sides, and thinner towards its end. */
	private static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, double wide, int color, float strength) {
		Vec3 side = to.subtract(from).cross(from.add(to).scale(0.5)).normalize().scale(wide);
		int bright = ARGB.color(Math.clamp(strength, 0F, 1F), color);
		int gone = ARGB.color(0, color);
		StarRenderer.quad(pose, buffer, from, bright, from.add(side), gone, to.add(side.scale(0.3)), gone, to, ARGB.color(Math.clamp(strength * 0.3F, 0F, 1F), color));
		StarRenderer.quad(pose, buffer, from, bright, from.subtract(side), gone, to.subtract(side.scale(0.3)), gone, to, ARGB.color(Math.clamp(strength * 0.3F, 0F, 1F), color));
	}
}
