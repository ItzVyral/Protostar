package fr.vyral.protostar.client.gadget;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.GloveActionPayload;
import fr.vyral.protostar.gadget.GloveHoldPayload;
import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The keys of the gravity glove, its beam, its hum and its kick. What is held and where it goes is up to the server. */
public final class GloveClient {
	private static final int MAGNETISM = 0x9D86FF;
	private static final int SEGMENTS = 14;
	private static final int STRANDS = 3;
	private static final int HINT_TICKS = 80;
	private static final int HINT_WIDTH = 200;
	private static final int HINT_LINE = 10;
	private static final Int2IntMap HOLDING = new Int2IntOpenHashMap();
	private static final Set<Integer> HUMMING = new HashSet<>();
	private static final List<Beam> BEAMS = new ArrayList<>();
	private static KeyMapping turnKey;
	private static int heldFor;

	/** From the hand to the thing. The middle point lies on the line of sight, so the beam bends when the thing lags behind. */
	private record Beam(Vec3 from, Vec3 through, Vec3 to, float time) {
		private Vec3 at(double t) {
			return from.scale((1 - t) * (1 - t)).add(through.scale(2 * t * (1 - t))).add(to.scale(t * t));
		}
	}

	private GloveClient() {
	}

	public static void initialize(KeyMapping.Category category) {
		HOLDING.defaultReturnValue(GloveHoldPayload.NOTHING);
		turnKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.protostar.glove_turn", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, category));
		ClientPlayNetworking.registerGlobalReceiver(GloveHoldPayload.TYPE, (payload, context) -> {
			if (payload.held() == GloveHoldPayload.NOTHING) {
				HOLDING.remove(payload.player());
			} else {
				HOLDING.put(payload.player(), payload.held());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			HOLDING.clear();
			HUMMING.clear();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(GloveClient::tick);
		// The left button throws, instead of hitting.
		ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
			if (!GravityGloveItem.isUsedBy(player)) {
				return false;
			}
			if (clicks > 0 && heldBy(player) != null) {
				send(GloveActionPayload.Action.THROW, 0);
				recoil(player);
			}
			return true;
		});
		// The wheel brings the thing closer or pushes it away, instead of changing the item in hand.
		ClientHotbarScrollEvents.ALLOW.register((inventory, from, to, horizontal, vertical) -> {
			LocalPlayer player = Minecraft.getInstance().player;
			if (player == null || !GravityGloveItem.isUsedBy(player) || heldBy(player) == null) {
				return true;
			}
			send(GloveActionPayload.Action.REACH, (int) Math.signum(vertical));
			return false;
		});
		LevelRenderEvents.END_EXTRACTION.register(GloveClient::extract);
		LevelRenderEvents.COLLECT_SUBMITS.register(GloveClient::submit);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Protostar.id("glove_hint"), GloveClient::drawHint);
	}

	private static void send(GloveActionPayload.Action action, int amount) {
		ClientPlayNetworking.send(new GloveActionPayload(action, amount));
	}

	/** What a player holds, as far as this client can see. */
	public static @Nullable Entity heldBy(Player player) {
		int held = HOLDING.get(player.getId());
		return held == GloveHoldPayload.NOTHING ? null : player.level().getEntity(held);
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			return;
		}
		Entity mine = heldBy(client.player);
		heldFor = mine == null ? 0 : heldFor + 1;
		while (turnKey.consumeClick()) {
			if (mine != null) {
				send(GloveActionPayload.Action.TURN, 0);
			}
		}
		for (Player player : client.level.players()) {
			Entity held = heldBy(player);
			if (held == null) {
				continue;
			}
			sparkle(client.level, held);
			if (HUMMING.add(player.getId())) {
				client.getSoundManager().play(new Hum(player));
			}
		}
	}

	private static void recoil(LocalPlayer player) {
		Vec3 look = player.getLookAngle();
		double strength = player.onGround() ? 0.22 : 0.12;
		player.setDeltaMovement(player.getDeltaMovement().add(-look.x * strength, Math.max(0, -look.y) * strength, -look.z * strength));
	}

	private static void sparkle(ClientLevel level, Entity held) {
		if (!ProtostarConfig.get().animations()) {
			return;
		}
		var random = level.getRandom();
		double angle = random.nextDouble() * Math.PI * 2;
		double radius = held.getBbWidth() * 0.75 + 0.1;
		level.addParticle(new DustParticleOptions(MAGNETISM, 0.7F), held.getX() + Math.cos(angle) * radius, held.getY() + random.nextDouble() * held.getBbHeight(),
				held.getZ() + Math.sin(angle) * radius, 0, 0, 0);
	}

	// ---- The beam

	private static void extract(LevelExtractionContext context) {
		BEAMS.clear();
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		for (Player player : context.level().players()) {
			Entity held = heldBy(player);
			if (held != null) {
				Vec3 to = held.getPosition(partialTick).add(0, held.getBbHeight() / 2, 0);
				Vec3 eyes = player.getEyePosition(partialTick);
				Vec3 through = eyes.add(player.getViewVector(partialTick).scale(eyes.distanceTo(to) * 0.55)).add(0, -0.1, 0);
				BEAMS.add(new Beam(hand(player, partialTick), through, to, context.level().getGameTime() % 10_000 + partialTick));
			}
		}
	}

	private static Vec3 hand(Player player, float partialTick) {
		boolean right = (player.getUsedItemHand() == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
		Vec3 look = player.getViewVector(partialTick);
		Vec3 aside = new Vec3(-look.z, 0, look.x);
		aside = aside.lengthSqr() < 0.0001 ? Vec3.ZERO : aside.normalize().scale(right ? 1 : -1);
		if (player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
			// The hand is always drawn at the same place on the screen, whatever the field of view: aim at the fingers.
			double spread = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get()) / 2);
			return player.getEyePosition(partialTick).add(look).add(aside.scale(0.63 * spread)).add(player.getUpVector(partialTick).scale(-0.37 * spread));
		}
		// The arm leans inwards while it reaches out: the fingers end almost in front of the chin, a little lower.
		return player.getEyePosition(partialTick).add(look.scale(0.66)).add(aside.scale(-0.09)).add(0, -0.4, 0);
	}

	private static void submit(LevelSubmitContext context) {
		if (BEAMS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		TextureAtlasSprite light = Shapes3D.sprite("magnet_beam");
		for (Beam beam : BEAMS) {
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Shapes3D.glow(), (pose, buffer) -> {
				strand(pose, buffer, light, beam, camera, 0, 0, 0.16F, ARGB.color(0.75F, 0x9D86FF));
				strand(pose, buffer, light, beam, camera, 0, 0, 0.05F, ARGB.color(1F, 0xF4F0FF));
				for (int strand = 0; strand < STRANDS; strand++) {
					strand(pose, buffer, light, beam, camera, 0.16, beam.time * 0.25 + strand * Math.PI * 2 / STRANDS, 0.035F, ARGB.color(1F, 0xC4B4FF));
				}
			});
		}
	}

	/** One line of light along the beam, narrow at the fingers. With a radius, it winds around it like a line of a magnetic field. */
	private static void strand(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite light, Beam beam, Vec3 camera, double radius, double phase, float halfWidth, int color) {
		Vec3 axis = beam.to.subtract(beam.from).normalize();
		Vec3 up = Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 first = axis.cross(up).normalize();
		Vec3 second = axis.cross(first);
		Vec3 previous = null;
		Vec3 previousSide = null;
		for (int index = 0; index <= SEGMENTS; index++) {
			double t = (double) index / SEGMENTS;
			double swell = radius * Math.sin(Math.PI * t);
			double angle = phase + t * Math.PI * 3;
			Vec3 point = beam.at(t).add(first.scale(Math.cos(angle) * swell)).add(second.scale(Math.sin(angle) * swell));
			Vec3 next = beam.at(Math.min(1, t + 0.02)).subtract(beam.at(Math.max(0, t - 0.02)));
			// Turned so that the front of the band faces the camera: the game darkens the back.
			Vec3 side = camera.subtract(point).cross(next).normalize().scale(halfWidth * Math.min(1, 0.25 + 3 * t));
			if (previous != null) {
				Shapes3D.ribbon(pose, buffer, light, previous.subtract(camera), previousSide, point.subtract(camera), side, color);
			}
			previous = point;
			previousSide = side;
		}
	}

	// ---- Help and sound

	/** Reminds the keys for a moment after each catch. */
	private static void drawHint(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || heldFor == 0 || heldFor > HINT_TICKS) {
			return;
		}
		int alpha = Math.clamp((HINT_TICKS - heldFor) * 16, 8, 255);
		List<FormattedCharSequence> lines = client.font.split(Component.translatable("hint.protostar.glove", Component.keybind("key.attack"), Component.keybind("key.protostar.glove_turn")), HINT_WIDTH);
		int half = lines.stream().mapToInt(client.font::width).max().orElse(0) / 2 + 5;
		int middle = graphics.guiWidth() / 2;
		// Narrow and right above the name of the item: the glove and its beam stay in sight.
		int bottom = graphics.guiHeight() - 65;
		int top = bottom - 5 - lines.size() * HINT_LINE;
		graphics.fill(middle - half, top, middle + half, bottom, alpha * 3 / 4 << 24 | 0x141A2E);
		graphics.fill(middle - half, top, middle + half, top + 1, alpha << 24 | MAGNETISM);
		for (int index = 0; index < lines.size(); index++) {
			FormattedCharSequence line = lines.get(index);
			graphics.text(client.font, line, middle - client.font.width(line) / 2, top + 4 + index * HINT_LINE, alpha << 24 | 0xDCD2FF, false);
		}
	}

	/** Hums for as long as a player holds something, higher when the thing moves fast. */
	private static final class Hum extends AbstractTickableSoundInstance {
		private final Player player;

		private Hum(Player player) {
			super(ModSounds.GLOVE_HOLD, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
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
			Entity held = heldBy(player);
			volume += ((held == null || player.isRemoved() ? 0 : 0.45F) - volume) * 0.3F;
			if (held != null) {
				pitch += (0.9F + (float) Math.min(0.7, held.position().distanceTo(new Vec3(held.xo, held.yo, held.zo))) - pitch) * 0.3F;
			}
			if (volume < 0.02F && held == null) {
				HUMMING.remove(player.getId());
				stop();
			}
		}
	}
}
