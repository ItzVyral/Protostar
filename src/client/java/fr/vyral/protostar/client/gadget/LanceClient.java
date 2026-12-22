package fr.vyral.protostar.client.gadget;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.LanceState;
import fr.vyral.protostar.gadget.PlasmaLance;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The beam of the plasma lance, its breath and its gauge. The server aims by itself, from the same view. */
public final class LanceClient {
	private static final int SPIRALS = 2;
	private static final int SPIRAL_STEPS = 40;
	/** Above it, the gauge asks for care. */
	private static final float CAREFUL = 0.8F;
	private static final Map<Integer, Float> HEAT = new HashMap<>();
	private static final Set<Integer> HISSING = new HashSet<>();
	private static final List<Beam> BEAMS = new ArrayList<>();
	private static float shownHeat;

	/** @param face the side of the block it burns, or null in the air or on a creature */
	private record Beam(Vec3 from, Vec3 to, @Nullable Direction face, boolean hits, float heat, float time, int seed) {
	}

	private LanceClient() {
	}

	public static void initialize() {
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			HEAT.clear();
			HISSING.clear();
			shownHeat = 0;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(LanceClient::tick);
		LevelRenderEvents.END_EXTRACTION.register(LanceClient::extract);
		LevelRenderEvents.COLLECT_SUBMITS.register(LanceClient::submit);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Protostar.id("lance_gauge"), LanceClient::drawGauge);
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			return;
		}
		for (Player player : client.level.players()) {
			if (!PlasmaLanceItem.isUsedBy(player)) {
				HEAT.remove(player.getId());
				continue;
			}
			// The item is only sent from time to time: in between, the client counts by itself.
			float known = PlasmaLanceItem.state(player.getUseItem()).heat();
			float heat = Math.min(1, HEAT.getOrDefault(player.getId(), known) + LanceState.RISE);
			HEAT.put(player.getId(), Math.max(heat, known));
			Beam beam = aim(player, 1);
			if (beam.hits && ProtostarConfig.get().animations()) {
				sparkle(client.level, beam);
			}
			if (HISSING.add(player.getId())) {
				client.getSoundManager().play(new Breath(player));
			}
		}
		ItemStack lance = held(client.player);
		float real = lance.isEmpty() ? 0 : HEAT.getOrDefault(client.player.getId(), PlasmaLanceItem.state(lance).heat());
		shownHeat += (real - shownHeat) * 0.4F;
	}

	private static ItemStack held(Player player) {
		for (InteractionHand hand : InteractionHand.values()) {
			if (player.getItemInHand(hand).is(ModItems.PLASMA_LANCE)) {
				return player.getItemInHand(hand);
			}
		}
		return ItemStack.EMPTY;
	}

	private static void sparkle(ClientLevel level, Beam beam) {
		RandomSource random = level.getRandom();
		Vec3 back = beam.from.subtract(beam.to).normalize().scale(0.08);
		for (int spark = 0; spark < 2; spark++) {
			level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.SMOKE : ParticleTypes.ELECTRIC_SPARK, beam.to.x + back.x, beam.to.y + back.y, beam.to.z + back.z,
					(random.nextDouble() - 0.5) * 0.4 + back.x * 2, random.nextDouble() * 0.25, (random.nextDouble() - 0.5) * 0.4 + back.z * 2);
		}
		if (random.nextInt(5) == 0) {
			level.addParticle(ParticleTypes.LAVA, beam.to.x + back.x, beam.to.y + back.y, beam.to.z + back.z, 0, 0, 0);
		}
	}

	// ---- The beam

	/** The same path as on the server, seen from this client. */
	private static Beam aim(Player player, float partialTick) {
		Vec3 eyes = player.getEyePosition(partialTick);
		Vec3 end = eyes.add(player.getViewVector(partialTick).scale(player.isEyeInFluid(FluidTags.WATER) ? PlasmaLance.RANGE_UNDER_WATER : PlasmaLance.RANGE));
		BlockHitResult block = player.level().clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		boolean hits = block.getType() != HitResult.Type.MISS;
		Vec3 to = hits ? block.getLocation() : end;
		EntityHitResult creature = ProjectileUtil.getEntityHitResult(player.level(), player, eyes, to, player.getBoundingBox().expandTowards(to.subtract(eyes)).inflate(1),
				entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator(), 0.15F);
		return new Beam(muzzle(player, partialTick), creature == null ? to : creature.getLocation(), creature == null && hits ? block.getDirection() : null, hits || creature != null,
				HEAT.getOrDefault(player.getId(), 0F), player.level().getGameTime() % 10_000 + partialTick, player.getId());
	}

	private static boolean onTheRight(Player player, InteractionHand hand) {
		return (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
	}

	private static Vec3 muzzle(Player player, float partialTick) {
		boolean right = onTheRight(player, player.getUsedItemHand());
		Vec3 look = player.getViewVector(partialTick);
		// From the turn of the head alone: straight up or down, the look has no side any more.
		float turn = player.getViewYRot(partialTick) * Mth.DEG_TO_RAD;
		Vec3 aside = new Vec3(-Mth.cos(turn), 0, -Mth.sin(turn)).scale(right ? 1 : -1);
		Minecraft client = Minecraft.getInstance();
		if (player == client.player && client.options.getCameraType().isFirstPerson()) {
			// The hand is always drawn at the same place on the screen, whatever the field of view.
			double spread = Math.tan(Math.toRadians(client.options.fov().get()) / 2);
			return player.getEyePosition(partialTick).add(look).add(aside.scale(0.7 * spread)).add(player.getUpVector(partialTick).scale(-0.45 * spread));
		}
		// The lance turns around the shoulder, and its barrel is a little lower than the arm.
		return player.getEyePosition(partialTick).add(look.scale(0.9)).add(aside.scale(0.02)).add(0, -0.25, 0).add(player.getUpVector(partialTick).scale(-0.13));
	}

	private static void extract(LevelExtractionContext context) {
		BEAMS.clear();
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		for (Player player : context.level().players()) {
			if (PlasmaLanceItem.isUsedBy(player)) {
				BEAMS.add(aim(player, partialTick));
			}
		}
	}

	private static void submit(LevelSubmitContext context) {
		if (BEAMS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		TextureAtlasSprite band = Shapes3D.sprite("plasma_beam");
		TextureAtlasSprite thread = Shapes3D.sprite("magnet_beam");
		for (Beam beam : List.copyOf(BEAMS)) {
			float heat = 0.45F + 0.55F * beam.heat;
			float throb = 1 + 0.12F * Mth.sin(beam.time * 1.9F) + 0.3F * beam.heat;
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Shapes3D.light(), (pose, buffer) -> {
				halo(pose, buffer, beam, camera, 0.26F * throb, ARGB.color(0.42F, HeatColor.of(0.4F + 0.2F * beam.heat)));
				if (beam.hits) {
					scorch(pose, buffer, beam, camera, 0.75F * throb, HeatColor.of(0.42F + 0.2F * beam.heat));
				}
			});
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Shapes3D.glow(), (pose, buffer) -> {
				line(pose, buffer, band, beam, camera, 0.1F * throb, ARGB.color(0.95F, HeatColor.of(0.52F + 0.25F * beam.heat)));
				line(pose, buffer, thread, beam, camera, 0.06F * throb, ARGB.opaque(HeatColor.of(0.8F + 0.2F * beam.heat)));
				for (int spiral = 0; spiral < SPIRALS; spiral++) {
					spiral(pose, buffer, thread, beam, camera, spiral * Mth.PI, ARGB.color(0.95F, HeatColor.of(heat + 0.1F)));
				}
				if (beam.hits) {
					impact(pose, buffer, thread, beam, camera, heat);
				}
			});
		}
	}

	/** The air that glows around the beam: light added to what is behind, fading to nothing on both sides. */
	private static void halo(PoseStack.Pose pose, VertexConsumer buffer, Beam beam, Vec3 camera, float halfWidth, int color) {
		Vec3 path = beam.to.subtract(beam.from);
		int pieces = Math.max(3, (int) path.length());
		int gone = ARGB.color(0, color);
		for (int piece = 0; piece < pieces; piece++) {
			Vec3 from = beam.from.add(path.scale((double) piece / pieces));
			Vec3 to = beam.from.add(path.scale((double) (piece + 1) / pieces));
			Vec3 fromSide = side(camera, from, path, halfWidth * swell(piece, pieces));
			Vec3 toSide = side(camera, to, path, halfWidth * swell(piece + 1, pieces));
			// Nothing at the muzzle: the light must not start with a wall.
			int start = piece == 0 ? gone : color;
			for (int half = -1; half <= 1; half += 2) {
				Shapes3D.lightQuad(pose, buffer, from.subtract(camera), start, from.add(fromSide.scale(half)).subtract(camera), gone, to.add(toSide.scale(half)).subtract(camera), gone, to.subtract(camera), color);
			}
		}
	}

	/** The surface that heats up around the impact. In the air or on a creature, a ball of light facing the camera. */
	private static void scorch(PoseStack.Pose pose, VertexConsumer buffer, Beam beam, Vec3 camera, float radius, int color) {
		Vec3 normal = beam.face == null ? camera.subtract(beam.to).normalize() : beam.face.getUnitVec3();
		Vec3 along = Math.abs(normal.y) > 0.7 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 across = normal.cross(along).normalize();
		along = across.cross(normal);
		Vec3 center = beam.to.add(normal.scale(0.015)).subtract(camera);
		int hot = ARGB.color(0.85F, color);
		int gone = ARGB.color(0, color);
		int parts = 12;
		for (int part = 0; part < parts; part += 2) {
			Vec3[] rim = new Vec3[3];
			for (int step = 0; step < 3; step++) {
				double angle = Math.PI * 2 * (part + step) / parts;
				rim[step] = center.add(along.scale(Math.cos(angle) * radius)).add(across.scale(Math.sin(angle) * radius));
			}
			Shapes3D.lightQuad(pose, buffer, center, hot, rim[0], gone, rim[1], gone, rim[2], gone);
		}
	}

	/** A straight band that always faces the camera, narrow at the muzzle. */
	private static void line(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, Beam beam, Vec3 camera, float halfWidth, int color) {
		Vec3 path = beam.to.subtract(beam.from);
		int pieces = Math.max(1, (int) (path.length() * 1.5));
		for (int piece = 0; piece < pieces; piece++) {
			Vec3 from = beam.from.add(path.scale((double) piece / pieces));
			Vec3 to = beam.from.add(path.scale((double) (piece + 1) / pieces));
			Shapes3D.ribbon(pose, buffer, sprite, from.subtract(camera), side(camera, from, path, halfWidth * swell(piece, pieces)),
					to.subtract(camera), side(camera, to, path, halfWidth * swell(piece + 1, pieces)), color);
		}
	}

	private static float swell(int piece, int pieces) {
		return Math.min(1, 0.45F + 1.6F * piece / pieces);
	}

	private static Vec3 side(Vec3 camera, Vec3 point, Vec3 along, float halfWidth) {
		return camera.subtract(point).cross(along).normalize().scale(halfWidth);
	}

	private static void spiral(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, Beam beam, Vec3 camera, float phase, int color) {
		Vec3 path = beam.to.subtract(beam.from);
		double length = path.length();
		Vec3 axis = path.normalize();
		Vec3 up = Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 first = axis.cross(up).normalize();
		Vec3 second = axis.cross(first);
		Vec3 before = null;
		for (int step = 0; step <= SPIRAL_STEPS; step++) {
			double t = (double) step / SPIRAL_STEPS;
			double angle = phase + t * length * 2.4 - beam.time * 0.9;
			double radius = 0.11 * Math.min(1, 4 * t) * (1 + 0.5 * beam.heat);
			Vec3 point = beam.from.add(path.scale(t)).add(first.scale(Math.cos(angle) * radius)).add(second.scale(Math.sin(angle) * radius));
			if (before != null) {
				Vec3 piece = point.subtract(before);
				Shapes3D.ribbon(pose, buffer, sprite, before.subtract(camera), side(camera, before, piece, 0.024F), point.subtract(camera), side(camera, point, piece, 0.024F), color);
			}
			before = point;
		}
	}

	/** A star of light where the beam ends. */
	private static void impact(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite thread, Beam beam, Vec3 camera, float heat) {
		Vec3 center = beam.to.add(beam.from.subtract(beam.to).normalize().scale(0.03));
		Vec3 view = camera.subtract(center).normalize();
		Vec3 right = view.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 0.0001 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 above = right.cross(view);
		RandomSource random = RandomSource.createThreadLocalInstance((long) beam.time * 31 + beam.seed);
		int color = ARGB.color(0.95F, HeatColor.of(heat + 0.25F));
		for (int ray = 0; ray < 7; ray++) {
			double angle = Math.PI * 2 * ray / 7 + random.nextDouble();
			double length = 0.16 + random.nextDouble() * 0.3 * (1 + beam.heat);
			Vec3 tip = center.add(right.scale(Math.cos(angle) * length)).add(above.scale(Math.sin(angle) * length));
			Vec3 along = tip.subtract(center);
			Shapes3D.ribbon(pose, buffer, thread, center.subtract(camera), side(camera, center, along, 0.06F), tip.subtract(camera), side(camera, tip, along, 0.005F), color);
		}
	}

	// ---- Gauge and sound

	/** Beside the crosshair, on the side that the beam leaves free, only while the lance is warm: how close it is to its limit, with a mark where care begins. */
	private static void drawGauge(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || shownHeat < 0.02F) {
			return;
		}
		ItemStack lance = held(client.player);
		if (lance.isEmpty()) {
			return;
		}
		boolean locked = PlasmaLanceItem.state(lance).locked();
		boolean right = onTheRight(client.player, client.player.getItemInHand(InteractionHand.MAIN_HAND) == lance ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
		int x = graphics.guiWidth() / 2 + (right ? -17 : 13);
		int bottom = graphics.guiHeight() / 2 + 12;
		int height = 24;
		graphics.fill(x - 1, bottom - height - 1, x + 5, bottom + 1, 0xB0141A2E);
		int filled = Math.round(height * Math.min(1, shownHeat));
		for (int row = 0; row < filled; row++) {
			int color = locked ? 0xFF8E2A2E : HeatColor.of(0.2F + 0.75F * row / height);
			graphics.fill(x, bottom - row - 1, x + 4, bottom - row, color);
		}
		int mark = bottom - Math.round(height * (locked ? LanceState.UNLOCK : CAREFUL));
		graphics.fill(x - 3, mark, x + 7, mark + 1, locked ? 0xFF4DE1FF : 0xFFFFF7DC);
		if (!locked && shownHeat > CAREFUL && client.player.tickCount / 3 % 2 == 0) {
			graphics.fill(x - 2, bottom - height - 2, x + 6, bottom - height - 1, 0xFFFF6A3D);
			graphics.fill(x - 2, bottom + 1, x + 6, bottom + 2, 0xFFFF6A3D);
		}
	}

	/** The breath of the lance, higher as it heats up. */
	private static final class Breath extends AbstractTickableSoundInstance {
		private final Player player;

		private Breath(Player player) {
			super(ModSounds.LANCE, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.player = player;
			looping = true;
			volume = 0.05F;
			follow();
		}

		private void follow() {
			x = player.getX();
			y = player.getEyeY();
			z = player.getZ();
		}

		@Override
		public void tick() {
			follow();
			Float heat = HEAT.get(player.getId());
			boolean over = heat == null || player.isRemoved();
			volume += ((over ? 0 : 0.6F) - volume) * 0.45F;
			if (heat != null) {
				pitch = 0.8F + 0.6F * heat;
			}
			if (over && volume < 0.03F) {
				HISSING.remove(player.getId());
				stop();
			}
		}
	}
}
