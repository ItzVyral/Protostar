package fr.vyral.protostar.client.gadget;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.gadget.JetpackFlight;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.gadget.ToggleHoverPayload;
import fr.vyral.protostar.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Flying: the engine takes a moment to spool up, and the player keeps gliding after letting go. */
public final class JetpackClient {
	private static final double MAX_RISE = 0.62;
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;
	/** From 0 to 1: how much of its thrust the engine gives. */
	private static float spool;

	private JetpackClient() {
	}

	public static void initialize(KeyMapping.Category category) {
		KeyMapping hover = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.protostar.hover", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (hover.consumeClick()) {
				if (client.player != null && !JetpackItem.wornBy(client.player).isEmpty()) {
					ClientPlayNetworking.send(ToggleHoverPayload.INSTANCE);
				}
			}
			if (client.player != null && client.level != null && !client.isPaused()) {
				fly(client.player);
				client.level.players().forEach(JetpackClient::trail);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Protostar.id("jetpack"), JetpackClient::drawGauge);
	}

	private static void fly(LocalPlayer player) {
		Input input = player.input.keyPresses;
		JetpackFlight.Mode mode = JetpackFlight.mode(player, JetpackItem.wornBy(player), input.jump());
		spool = Math.clamp(spool + (mode == JetpackFlight.Mode.OFF ? -0.12F : 0.14F), 0F, 1F);
		if (mode == JetpackFlight.Mode.OFF) {
			return;
		}
		Vec3 motion = player.getDeltaMovement();
		double vertical = mode == JetpackFlight.Mode.THRUST
				? Math.min(MAX_RISE, motion.y + 0.06 + 0.09 * spool)
				: hoverSpeed(player, motion.y, input.shift());
		double push = (mode == JetpackFlight.Mode.THRUST ? 0.022 : 0.03) * spool * (input.sprint() ? 1.7 : 1);
		double forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
		double sideways = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
		double yaw = Math.toRadians(player.getYRot());
		player.setDeltaMovement(motion.x + (-Math.sin(yaw) * forward + Math.cos(yaw) * sideways) * push, vertical,
				motion.z + (Math.cos(yaw) * forward + Math.sin(yaw) * sideways) * push);
	}

	/** Cancels gravity, breathes a little, and sinks gently when sneaking. */
	private static double hoverSpeed(Player player, double current, boolean sinking) {
		double wanted = sinking ? -0.28 : 0.012 * Mth.sin(player.tickCount * 0.16F);
		// The game has already applied gravity and drag to the current speed: take them back, then settle.
		double beforeGravity = current / DRAG + GRAVITY;
		return Mth.lerp(0.3 * spool, Mth.lerp(spool, current, beforeGravity), wanted);
	}

	/** How strong the flames look, from 0 to 1. Hovering only needs small ones, and under a sail nothing burns. */
	public static float flames(Player player, JetpackState state) {
		boolean hovering = state.hovering() && !player.onGround() && !player.isFallFlying() && state.fuel() > 0 && !player.isInWater() && !player.getAbilities().flying;
		return state.thrusting() ? 1 : hovering ? 0.5F : 0;
	}

	/** Sparks and noise under the two nozzles, for everyone around. */
	private static void trail(Player player) {
		ItemStack jetpack = JetpackItem.wornBy(player);
		JetpackState state = JetpackItem.state(jetpack);
		if (jetpack.isEmpty() || flames(player, state) == 0) {
			return;
		}
		var random = player.getRandom();
		if (player.tickCount % 4 == 0) {
			player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), ModSounds.THRUST, SoundSource.PLAYERS, state.thrusting() ? 0.5F : 0.22F,
					state.thrusting() ? 1 + random.nextFloat() * 0.1F : 0.75F, false);
		}
		if (!ProtostarConfig.get().animations() || !state.thrusting() && player.tickCount % 4 != 0) {
			return;
		}
		double yaw = Math.toRadians(player.yBodyRot);
		for (int side = -1; side <= 1; side += 2) {
			double x = player.getX() + Math.sin(yaw) * 0.23 + Math.cos(yaw) * 0.16 * side;
			double z = player.getZ() - Math.cos(yaw) * 0.23 + Math.sin(yaw) * 0.16 * side;
			double y = player.getY() + (player.isCrouching() ? 0.5 : 0.7);
			player.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z,
					(random.nextDouble() - 0.5) * 0.04, state.thrusting() ? -0.35 : -0.14, (random.nextDouble() - 0.5) * 0.04);
			if (state.thrusting() && random.nextInt(3) == 0) {
				player.level().addParticle(ParticleTypes.CLOUD, x, y - 0.3, z, 0, -0.2, 0);
			}
		}
	}

	/** Hydrogen left, next to the hotbar. Turns orange when it runs low. */
	private static void drawGauge(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isSpectator()) {
			return;
		}
		ItemStack jetpack = JetpackItem.wornBy(client.player);
		if (jetpack.isEmpty()) {
			return;
		}
		JetpackState state = JetpackItem.state(jetpack);
		int x = graphics.guiWidth() / 2 + 98;
		int y = graphics.guiHeight() - 40;
		graphics.fill(x, y, x + 9, y + 38, 0xFF3B4A66);
		graphics.fill(x + 1, y + 1, x + 8, y + 37, 0xFF090C18);
		int height = Math.round(34 * state.ratio());
		int color = state.ratio() < 0.15F ? 0xFFFF6A3D : FluidColors.HYDROGEN;
		graphics.fill(x + 2, y + 36 - height, x + 7, y + 36, color);
		for (int mark = 1; mark < 4; mark++) {
			graphics.fill(x + 5, y + 2 + mark * 34 / 4, x + 7, y + 3 + mark * 34 / 4, 0xFF3B4A66);
		}
		if (state.hovering()) {
			graphics.fill(x + 1, y - 5, x + 8, y - 4, 0xFFF6D88A);
			graphics.fill(x + 3, y - 8, x + 6, y - 7, 0xFFF6D88A);
		}
	}
}
