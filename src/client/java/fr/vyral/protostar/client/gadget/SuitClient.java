package fr.vyral.protostar.client.gadget;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.render.StarTintSource;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.Sail;
import fr.vyral.protostar.gadget.StellarArmorItem;
import fr.vyral.protostar.gadget.StellarSuit;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.gadget.ToggleSailPayload;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.StarLink;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The sail under the fingers of the player, its wind, and the energy of the armour. The gliding itself is that of the game. */
public final class SuitClient {
	private static final Set<Integer> WINDS = new HashSet<>();

	private SuitClient() {
	}

	public static void initialize(KeyMapping.Category category) {
		KeyMapping sail = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.protostar.sail", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, category));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (sail.consumeClick()) {
				if (client.player != null && StellarSuit.has(client.player, SuitModule.SAIL)) {
					ClientPlayNetworking.send(ToggleSailPayload.INSTANCE);
				}
			}
			if (client.player != null && client.level != null && !client.isPaused()) {
				push(client.player);
				client.level.players().forEach(SuitClient::blow);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(WINDS::clear));
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Protostar.id("stellar_energy"), SuitClient::drawGauge);
	}

	/** Whether the helmet of this player shows what is behind the walls. */
	public static boolean seesThroughWalls() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && StellarSuit.has(player, SuitModule.GAZE);
	}

	private static boolean sailing(Player player) {
		return player.isFallFlying() && StellarSuit.has(player, SuitModule.SAIL);
	}

	/** The light pushes as long as the jump key is held, and the server counts it. */
	private static void push(LocalPlayer player) {
		Input input = player.input.keyPresses;
		boolean sprinting = input.sprint() || player.isSprinting();
		if (sailing(player) && input.jump() && (player.hasInfiniteMaterials() || StellarSuit.stored(player) >= Sail.use(sprinting))) {
			player.setDeltaMovement(Sail.push(player.getDeltaMovement(), player.getLookAngle(), sprinting));
		}
	}

	/** Dust of light at the tips of the wings, and the wind. */
	private static void blow(Player player) {
		if (!sailing(player)) {
			return;
		}
		if (WINDS.add(player.getId())) {
			Minecraft.getInstance().getSoundManager().play(new Wind(player));
		}
		Vec3 speed = player.position().subtract(player.xo, player.yo, player.zo);
		boolean mine = player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		if (!ProtostarConfig.get().animations() || mine || speed.length() < 0.9) {
			return;
		}
		if (player.tickCount % 2 == 0) {
			// A thin thread of sparks, left behind.
			Vec3 behind = player.position().add(0, 0.4, 0).subtract(speed);
			player.level().addParticle(ParticleTypes.ELECTRIC_SPARK, behind.x, behind.y, behind.z, speed.x * -0.2, 0, speed.z * -0.2);
		}
	}

	/** Beside that of the jetpack. */
	private static void drawGauge(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.isSpectator()) {
			return;
		}
		ItemStack chest = StellarSuit.chestplate(client.player);
		if (chest.isEmpty()) {
			return;
		}
		float filled = (float) StellarSuit.stored(client.player) / StellarArmorItem.Chestplate.CAPACITY;
		int x = graphics.guiWidth() / 2 + 110;
		int y = graphics.guiHeight() - 40;
		graphics.fill(x, y, x + 7, y + 38, 0xFF3B4A66);
		graphics.fill(x + 1, y + 1, x + 6, y + 37, 0xFF090C18);
		int height = Math.round(34 * Math.clamp(filled, 0F, 1F));
		graphics.fill(x + 2, y + 36 - height, x + 5, y + 36, filled < 0.1F ? 0xFFFF6A3D : 0xFF4DE1FF);
		// The heart of the armour, in the colour of its star.
		int star = StarTintSource.colorOf(StarLink.of(chest));
		graphics.fill(x + 2, y - 5, x + 5, y - 2, star);
		if (sailing(client.player)) {
			graphics.fill(x - 1, y - 6, x + 1, y - 5, star);
			graphics.fill(x + 6, y - 6, x + 8, y - 5, star);
			graphics.fill(x - 2, y - 7, x, y - 6, star);
			graphics.fill(x + 7, y - 7, x + 9, y - 6, star);
		}
	}

	/** The faster, the louder. */
	private static final class Wind extends AbstractTickableSoundInstance {
		private final Player player;

		private Wind(Player player) {
			super(ModSounds.SAIL_WIND, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.player = player;
			looping = true;
			volume = 0.02F;
			follow();
		}

		private void follow() {
			x = player.getX();
			y = player.getY();
			z = player.getZ();
		}

		@Override
		public void tick() {
			follow();
			boolean over = player.isRemoved() || !sailing(player);
			float speed = (float) player.position().distanceTo(new Vec3(player.xo, player.yo, player.zo));
			volume += ((over ? 0 : Math.min(0.7F, speed * 0.3F)) - volume) * 0.2F;
			pitch = 0.7F + Math.min(0.9F, speed * 0.3F);
			if (over && volume < 0.03F) {
				WINDS.remove(player.getId());
				stop();
			}
		}
	}
}
