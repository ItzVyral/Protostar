package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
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
	private static final int MOST_HEAVED = 300;
	private static final double HEAVE_SEEN = 128;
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
		/** How long it stays in the air, or below 0 when the server says when it comes back. */
		private final int hop;
		private final float height;
		private final BlockModelRenderState model = new BlockModelRenderState();
		private BlockState state = Blocks.AIR.defaultBlockState();
		private boolean gone;
		private int age;

		private Flyer(BlockPos anchor, BlockPos pos, int delay) {
			this(anchor, pos, delay, -1, 0);
		}

		private Flyer(BlockPos anchor, BlockPos pos, int delay, int hop, float height) {
			this.anchor = anchor;
			this.pos = pos;
			this.delay = delay;
			this.hop = hop;
			this.height = height;
		}

		/** @return whether it still flies, or will */
		private boolean follow(ClientLevel level, @Nullable LocalPlayer player) {
			age++;
			boolean close = player != null && !player.isSpectator() && player.position().closerThan(Vec3.atCenterOf(pos), FEET);
			if (gone) {
				boolean home = close || hop > 0 && age >= delay + hop;
				if (home && level.getBlockState(pos).isAir()) {
					level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
				return !home;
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
			FLYERS.removeIf(flyer -> flyer.hop < 0 && flyer.anchor.equals(payload.anchor()));
			int delay = 0;
			for (BlockPos pos : payload.blocks()) {
				FLYERS.add(new Flyer(payload.anchor(), pos, delay += DELAY));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(StarDebris::clear));
		ClientTickEvents.END_LEVEL_TICK.register(StarDebris::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(StarDebris::submit);
		HoleMeals.initialize();
		HoleBlast.initialize();
	}

	static void clear() {
		CLIMBERS.clear();
		FLYERS.clear();
	}

	/** The land around the hole jumps as the shock passes under it, and falls back in place. */
	static void heave(ClientLevel level, StarView star) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !ProtostarConfig.get().animations() || star.centre().distanceTo(player.position()) > HEAVE_SEEN + star.danger()) {
			return;
		}
		double inside = star.danger();
		double size = inside + 6 + 8 * StarFury.of(star).scale();
		RandomSource random = level.getRandom();
		double kept = Math.min(1, MOST_HEAVED / (Math.PI * (size * size - inside * inside)));
		for (int x = (int) -size; x <= size; x++) {
			for (int z = (int) -size; z <= size; z++) {
				double away = Math.sqrt(x * x + z * z);
				if (away > size || away < 2 || random.nextDouble() > kept || inside > 0 && StarFury.outward(star, inside, x, z) < 1.02) {
					continue;
				}
				BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, star.anchor().offset(x, 0, z)).below();
				BlockState state = level.getBlockState(pos);
				if (state.hasBlockEntity() || state.getBlock() instanceof PartBlock || !state.getFluidState().isEmpty() || !state.isCollisionShapeFullBlock(level, pos)) {
					continue;
				}
				float strong = (float) (1 - (away - inside) / (size - inside + 1));
				int hop = 10 + Math.round(10 * strong) + random.nextInt(5);
				FLYERS.add(new Flyer(star.anchor(), pos.immutable(), 2 + (int) (away / 2), hop, (0.5F + 2.8F * random.nextFloat()) * strong));
			}
		}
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
			ClientStar star = ClientStars.at(climber.anchor);
			Vec3 place = from.lerp(star == null ? StarView.centre(climber.anchor) : star.view().centre(), t * t * (3 - 2 * t)).subtract(camera);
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
		if (flyer.hop > 0) {
			hop(level, flyer, partialTick, camera, context);
			return;
		}
		if (star.view().phase() == StarPhase.BURST && star.view().stage() == StarStage.BLACK_HOLE) {
			return;
		}
		boolean back = star.view().phase() == StarPhase.BURST;
		if (back && StarFury.outward(star.view(), Math.max(0.1, star.view().danger()), flyer.pos.getX() - flyer.anchor.getX(), flyer.pos.getZ() - flyer.anchor.getZ()) < 1) {
			// Its place is a hole now: it went with the fire.
			return;
		}
		float t = back ? 1 - Math.min(1, star.age(level.getGameTime(), partialTick) / RETURN_TICKS) : Math.min(1, (flyer.age - flyer.delay + partialTick) / FLIGHT_TICKS);
		if (!back && t >= 1) {
			return;
		}
		Vec3 home = Vec3.atCenterOf(flyer.pos);
		Vec3 middle = star.view().centre();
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
		submit(level, flyer, place, rise * 540, 1 - 0.75F * rise, Math.round(9 + 6 * rise), camera, context);
	}

	private static void hop(ClientLevel level, Flyer flyer, float partialTick, Vec3 camera, LevelSubmitContext context) {
		float t = Math.clamp((flyer.age - flyer.delay + partialTick) / flyer.hop, 0F, 1F);
		float high = 4 * t * (1 - t) * flyer.height;
		submit(level, flyer, Vec3.atCenterOf(flyer.pos).add(0, high, 0), (flyer.pos.getX() * 7 + flyer.pos.getZ() * 13) % 40 * high * 0.4F, 1, 4, camera, context);
	}

	private static void submit(ClientLevel level, Flyer flyer, Vec3 place, float spin, float size, int glow, Vec3 camera, LevelSubmitContext context) {
		int light = LightCoordsUtil.max(LightCoordsUtil.getLightCoords(level, BlockPos.containing(place).above()), LightCoordsUtil.pack(glow, 0));
		PoseStack pose = context.poseStack();
		pose.pushPose();
		pose.translate(place.x - camera.x, place.y - camera.y, place.z - camera.z);
		pose.rotateDegrees(Axis.YP, spin);
		pose.rotateDegrees(Axis.XP, spin * 0.6F);
		pose.scale(size, size, size);
		pose.translate(-0.5F, -0.5F, -0.5F);
		flyer.model.submit(pose, context.submitNodeCollector(), light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
