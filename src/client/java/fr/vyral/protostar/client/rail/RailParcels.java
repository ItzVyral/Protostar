package fr.vyral.protostar.client.rail;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.rail.Parcel;
import fr.vyral.protostar.rail.ParcelView;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailBlockEntity;
import fr.vyral.protostar.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The parcels seen by the player. The server says once where each one goes: they are then moved here, tick after tick,
 * at the same pace. Only the parcels are drawn each frame, never the rails.
 */
public final class RailParcels {
	private static final double VIEW_DISTANCE = 64;
	private static final int SOUND_INTERVAL = 6;
	/** Items on rails always give this much light, or nobody would see them at night. */
	private static final int PARCEL_LIGHT = 12;
	private static final Int2ObjectMap<Moving> PARCELS = new Int2ObjectLinkedOpenHashMap<>();
	private static final List<Drawn> DRAWN = new ArrayList<>();
	private static @Nullable ClientLevel level;
	private static long quietUntil;

	/** One parcel, on its current rail. */
	private static final class Moving {
		private final ItemStack stack;
		private final ItemStackRenderState model = new ItemStackRenderState();
		private final byte[] route;
		private final boolean waiting;
		private final int seed;
		private BlockPos pos;
		private Direction entry;
		private int step;
		private int progress;
		/** Where it was drawn before a correction, to slide from there instead of jumping. */
		private Vec3 slide = Vec3.ZERO;

		private Moving(ParcelView view) {
			stack = view.stack();
			route = view.route();
			waiting = view.waiting();
			seed = view.id();
			pos = view.pos();
			entry = view.entry();
			progress = view.progress();
			Minecraft.getInstance().getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.FIXED, Minecraft.getInstance().level, null, seed);
		}

		private @Nullable Direction exit() {
			return step < route.length ? Direction.from3DDataValue(route[step]) : null;
		}

		/** From the side it came in by to the middle, then to the side it leaves by, along a curve. */
		private Vec3 position(float partialTick) {
			Direction exit = exit();
			Vec3 center = Vec3.atCenterOf(pos);
			Vec3 from = entry.getUnitVec3().scale(0.5);
			if (exit == null) {
				float done = Math.min(1, (progress + (progress < Parcel.STEPS / 2 ? partialTick : 0)) / (Parcel.STEPS / 2F));
				return center.add(from.scale(1 - done));
			}
			double t = Math.min(1, (progress + partialTick) / Parcel.STEPS);
			Vec3 to = exit.getUnitVec3().scale(0.5);
			return center.add(from.scale((1 - t) * (1 - t))).add(to.scale(t * t));
		}

		/** Returns false once it has left the rails. */
		private boolean tick(ClientLevel level) {
			slide = slide.scale(0.6);
			BlockState rail = level.getBlockState(pos);
			if (!(rail.getBlock() instanceof RailBlock)) {
				return false;
			}
			Direction exit = exit();
			if (exit == null) {
				progress = Math.min(progress + 1, Parcel.STEPS / 2);
				return waiting;
			}
			if (++progress >= Parcel.STEPS) {
				progress = 0;
				step++;
				if (step == route.length) {
					hum(pos, 1.25F);
					return false;
				}
				pos = pos.relative(exit);
				entry = exit.getOpposite();
			}
			return true;
		}
	}

	private record Drawn(ItemStackRenderState model, int copies, Vec3 position, float angle, boolean solid, int light, @Nullable BlockPos hoop, Direction.Axis axis, float glow) {
	}

	private RailParcels() {
	}

	public static void initialize() {
		RailBlockEntity.clientParcels = (pos, views) -> views.forEach(RailParcels::receive);
		ClientPlayNetworking.registerGlobalReceiver(ParcelView.TYPE, (payload, context) -> receive(payload));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level != level) {
				PARCELS.clear();
				level = client.level;
			}
			if (level != null && !client.isPaused()) {
				PARCELS.values().removeIf(parcel -> !parcel.tick(level));
			}
		});
		LevelRenderEvents.END_EXTRACTION.register(RailParcels::extract);
		LevelRenderEvents.COLLECT_SUBMITS.register(RailParcels::submit);
	}

	/** Whether a parcel is stuck on this rail, for the text under the crosshair. */
	public static boolean waitingAt(BlockPos pos) {
		return PARCELS.values().stream().anyMatch(parcel -> parcel.waiting && parcel.pos.equals(pos));
	}

	private static void receive(ParcelView view) {
		ClientLevel now = Minecraft.getInstance().level;
		if (now != level) {
			PARCELS.clear();
			level = now;
		}
		Moving before = PARCELS.remove(view.id());
		if (view.stack().isEmpty() || now == null) {
			return;
		}
		Moving parcel = new Moving(view);
		if (before != null) {
			Vec3 gap = before.position(0).subtract(parcel.position(0));
			parcel.slide = gap.lengthSqr() < 4 ? gap : Vec3.ZERO;
		} else {
			hum(view.pos(), 1);
		}
		PARCELS.put(view.id(), parcel);
	}

	/** A soft click when items get on or off the rails, never more than a few per second. */
	private static void hum(BlockPos pos, float pitch) {
		var player = Minecraft.getInstance().player;
		if (player == null || level == null || level.getGameTime() < quietUntil || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64) {
			return;
		}
		quietUntil = level.getGameTime() + SOUND_INTERVAL;
		level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ModSounds.RAIL, SoundSource.BLOCKS, 0.35F * ProtostarConfig.get().machineVolume(),
				pitch + level.getRandom().nextFloat() * 0.1F, false);
	}

	// ---- Drawing

	private static void extract(LevelExtractionContext context) {
		DRAWN.clear();
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float time = context.level().getGameTime() % 24000 + partialTick;
		for (Moving parcel : PARCELS.values()) {
			if (camera.distanceToSqr(Vec3.atCenterOf(parcel.pos)) > VIEW_DISTANCE * VIEW_DISTANCE) {
				continue;
			}
			Direction exit = parcel.exit();
			float passing = 1 - Math.abs((parcel.progress + partialTick) / Parcel.STEPS - 0.5F) * 2.4F;
			boolean straight = exit != null && exit == parcel.entry.getOpposite() && context.level().getBlockState(parcel.pos).getBlock().getClass() == RailBlock.class;
			Vec3 position = parcel.position(partialTick).add(parcel.slide);
			boolean solid = parcel.model.usesBlockLight();
			int light = LightCoordsUtil.lightCoordsWithEmission(LightCoordsUtil.getLightCoords(context.level(), parcel.pos), PARCEL_LIGHT);
			DRAWN.add(new Drawn(parcel.model, parcel.stack.getCount() > 4 ? 3 : parcel.stack.getCount() > 1 ? 2 : 1, position, solid ? (time * 2.5F + parcel.seed * 47) % 360 : facing(position, camera, time, parcel.seed),
					solid, light, straight && passing > 0 ? parcel.pos : null, parcel.entry.getAxis(), Math.max(0, passing)));
		}
	}

	/** Flat items would vanish each time they turn edge-on: they face the camera, and only sway. */
	private static float facing(Vec3 position, Vec3 camera, float time, int seed) {
		return (float) Math.toDegrees(Math.atan2(camera.x - position.x, camera.z - position.z)) + 180 + 25 * Mth.sin(time * 0.1F + seed);
	}

	private static void submit(LevelSubmitContext context) {
		if (DRAWN.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		TextureAtlasSprite light = Shapes3D.sprite("magnet_light");
		for (Drawn drawn : DRAWN) {
			pose.pushPose();
			pose.translate(drawn.position.x - camera.x, drawn.position.y - camera.y, drawn.position.z - camera.z);
			pose.rotateDegrees(Axis.YP, drawn.angle);
			float size = drawn.solid ? 0.6F : 0.42F;
			pose.scale(size, size, size);
			// Blocks are thick: they stay close together, to pass between the posts.
			float gap = drawn.solid ? 0.6F : 1;
			for (int copy = 0; copy < drawn.copies; copy++) {
				pose.pushPose();
				pose.translate(gap * (copy * 0.16F - 0.08F * (drawn.copies - 1)), gap * (copy % 2) * 0.1F, gap * (copy * 0.14F - 0.07F * (drawn.copies - 1)));
				drawn.model.submit(pose, context.submitNodeCollector(), drawn.light, OverlayTexture.NO_OVERLAY, 0);
				pose.popPose();
			}
			pose.popPose();
			if (drawn.hoop != null && ProtostarConfig.get().animations()) {
				flash(context, pose, camera, drawn, light);
			}
		}
	}

	/** The electromagnet lights up as the items fly through it. */
	private static void flash(LevelSubmitContext context, PoseStack pose, Vec3 camera, Drawn drawn, TextureAtlasSprite light) {
		pose.pushPose();
		pose.translate(drawn.hoop.getX() + 0.5 - camera.x, drawn.hoop.getY() + 0.5 - camera.y, drawn.hoop.getZ() + 0.5 - camera.z);
		if (drawn.axis == Direction.Axis.X) {
			pose.rotateDegrees(Axis.YP, 90);
		} else if (drawn.axis == Direction.Axis.Y) {
			pose.rotateDegrees(Axis.XP, 90);
		}
		pose.translate(-0.5F, -0.5F, -0.5F);
		int color = ARGB.color(drawn.glow * 0.8F, 0xFFFFFF);
		context.submitNodeCollector().submitCustomGeometry(pose, Shapes3D.glow(), (matrix, buffer) -> {
			Shapes3D.glowingBox(matrix, buffer, light, 3.7F, 11.8F, 6.8F, 12.3F, 12.3F, 9.2F, color);
			Shapes3D.glowingBox(matrix, buffer, light, 3.7F, 3.7F, 6.8F, 12.3F, 4.2F, 9.2F, color);
			Shapes3D.glowingBox(matrix, buffer, light, 3.7F, 4.2F, 6.8F, 4.2F, 11.8F, 9.2F, color);
			Shapes3D.glowingBox(matrix, buffer, light, 11.8F, 4.2F, 6.8F, 12.3F, 11.8F, 9.2F, color);
		});
		pose.popPose();
	}
}
