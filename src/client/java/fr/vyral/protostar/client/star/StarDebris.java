package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What flies around a star: the meals that climb from the anchor, and the blocks that a collapse seems to tear away. The
 * real blocks never move: this side only hides them for a while, and the server shows them again.
 */
public final class StarDebris {
	private static final BlockDisplayContext CONTEXT = BlockDisplayContext.create();
	private static final int CLIMB_TICKS = 36;
	/** Nothing flies from under the feet of a player, even one who walks there later. */
	private static final double FEET = 3;
	private static final int DELAY = 1;
	private static final int FLIGHT_TICKS = 32;
	private static final int RETURN_TICKS = 33;

	private static final class Climber {
		private final BlockPos anchor;
		private final ItemStackRenderState model = new ItemStackRenderState();
		private int age;

		private Climber(BlockPos anchor) {
			this.anchor = anchor;
		}
	}

	private static final class Flyer {
		private final BlockPos anchor;
		private final BlockPos pos;
		private final int delay;
		private final BlockModelRenderState model = new BlockModelRenderState();
		private BlockState state = Blocks.AIR.defaultBlockState();
		private boolean gone;
		private int age;

		private Flyer(BlockPos anchor, BlockPos pos, int delay) {
			this.anchor = anchor;
			this.pos = pos;
			this.delay = delay;
		}

		/** @return whether it still flies, or will */
		private boolean follow(ClientLevel level, @Nullable LocalPlayer player) {
			age++;
			boolean close = player != null && !player.isSpectator() && player.position().closerThan(Vec3.atCenterOf(pos), FEET);
			if (gone) {
				if (close && level.getBlockState(pos).isAir()) {
					level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
				return !close;
			}
			if (age < delay) {
				return true;
			}
			state = level.getBlockState(pos);
			if (close || state.isAir()) {
				return false;
			}
			gone = true;
			new BlockModelResolver(Minecraft.getInstance().getModelManager()).update(model, state, CONTEXT);
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			return true;
		}
	}

	private static final List<Climber> CLIMBERS = new ArrayList<>();
	private static final List<Flyer> FLYERS = new ArrayList<>();

	private StarDebris() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Rising.TYPE, (payload, context) -> climb(payload));
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Pulled.TYPE, (payload, context) -> {
			FLYERS.removeIf(flyer -> flyer.anchor.equals(payload.anchor()));
			int delay = 0;
			for (BlockPos pos : payload.blocks()) {
				FLYERS.add(new Flyer(payload.anchor(), pos, delay += DELAY));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(StarDebris::clear));
		ClientTickEvents.END_LEVEL_TICK.register(StarDebris::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(StarDebris::submit);
	}

	static void clear() {
		CLIMBERS.clear();
		FLYERS.clear();
	}

	private static void climb(StarPayloads.Rising payload) {
		if (!ProtostarConfig.get().animations() || CLIMBERS.size() > 32) {
			return;
		}
		Climber climber = new Climber(payload.anchor());
		Minecraft client = Minecraft.getInstance();
		client.getItemModelResolver().updateForTopItem(climber.model, payload.stack(), ItemDisplayContext.FIXED, client.level, null, 0);
		CLIMBERS.add(climber);
	}

	private static void tick(ClientLevel level) {
		CLIMBERS.removeIf(climber -> ++climber.age >= CLIMB_TICKS);
		LocalPlayer player = Minecraft.getInstance().player;
		FLYERS.removeIf(flyer -> !flyer.follow(level, player));
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || CLIMBERS.isEmpty() && FLYERS.isEmpty()) {
			return;
		}
		float partialTick = context.levelState().worldPartialTicks;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		for (Climber climber : CLIMBERS) {
			float t = (climber.age + partialTick) / CLIMB_TICKS;
			Vec3 from = Vec3.atBottomCenterOf(climber.anchor).add(0, 0.8, 0);
			Vec3 place = from.lerp(StarView.centre(climber.anchor), t * t * (3 - 2 * t)).subtract(camera);
			pose.pushPose();
			pose.translate(place.x, place.y, place.z);
			pose.rotateDegrees(Axis.YP, (climber.age + partialTick) * 14);
			float size = 0.55F * (1 - 0.6F * t);
			pose.scale(size, size, size);
			climber.model.submit(pose, context.submitNodeCollector(), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		for (Flyer flyer : FLYERS) {
			fly(level, flyer, partialTick, camera, context);
		}
	}

	private static void fly(ClientLevel level, Flyer flyer, float partialTick, Vec3 camera, LevelSubmitContext context) {
		ClientStar star = ClientStars.at(flyer.anchor);
		if (!flyer.gone || star == null) {
			return;
		}
		boolean back = star.view().phase() == StarPhase.BURST;
		float t = back ? 1 - Math.min(1, star.age(level.getGameTime(), partialTick) / RETURN_TICKS) : Math.min(1, (flyer.age - flyer.delay + partialTick) / FLIGHT_TICKS);
		if (!back && t >= 1) {
			return;
		}
		Vec3 home = Vec3.atCenterOf(flyer.pos);
		Vec3 middle = StarView.centre(flyer.anchor);
		// It resists, gives in, then turns around the star before it disappears.
		float rise = t * t;
		float turn = rise * 2.2F * (flyer.delay % 2 == 0 ? 1 : -1);
		Vec3 offset = home.subtract(middle).multiply(1 - rise, 1 - rise, 1 - rise);
		double x = offset.x * Mth.cos(turn) - offset.z * Mth.sin(turn);
		double z = offset.x * Mth.sin(turn) + offset.z * Mth.cos(turn);
		Vec3 place = middle.add(x, offset.y, z);
		if (!context.levelState().cameraRenderState.cullFrustum.isVisible(new AABB(place, place).inflate(1))) {
			return;
		}
		int light = LightCoordsUtil.max(LightCoordsUtil.getLightCoords(level, BlockPos.containing(place)), LightCoordsUtil.pack(Math.round(9 + 6 * rise), 0));
		PoseStack pose = context.poseStack();
		pose.pushPose();
		pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
		float spin = rise * 540;
		pose.rotateDegrees(Axis.YP, spin);
		pose.rotateDegrees(Axis.XP, spin * 0.6F);
		float size = 1 - 0.75F * rise;
		pose.scale(size, size, size);
		pose.translate(-0.5F, -0.5F, -0.5F);
		flyer.model.submit(pose, context.submitNodeCollector(), light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
