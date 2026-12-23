package fr.vyral.protostar.client.dome;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.DomeLift;
import fr.vyral.protostar.dome.DomePayloads;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.DomeView;
import fr.vyral.protostar.dome.Domes;
import fr.vyral.protostar.registry.ModSounds;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The domes that this player can see, as the server tells them. */
public final class ClientDomes {
	/** Ticks between two breaths of a lift. */
	private static final int HUM = 35;
	private static final Map<BlockPos, ClientDome> DOMES = new HashMap<>();

	private ClientDomes() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(DomePayloads.All.TYPE, (payload, context) -> {
			DOMES.keySet().removeIf(anchor -> payload.domes().stream().noneMatch(dome -> dome.anchor().equals(anchor)));
			payload.domes().forEach(ClientDomes::put);
			tellBlocks();
		});
		ClientPlayNetworking.registerGlobalReceiver(DomePayloads.Changed.TYPE, (payload, context) -> {
			put(payload.dome());
			tellBlocks();
		});
		ClientPlayNetworking.registerGlobalReceiver(DomePayloads.Gone.TYPE, (payload, context) -> {
			// Its walkways are still there for a moment, and keep their shape until they go: the server says which.
			DOMES.remove(payload.anchor());
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			DOMES.clear();
			Domes.keepOnly(null);
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> DOMES.values().forEach(dome -> dome.tick(level.getGameTime())));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player != null && client.level != null && !client.isPaused()) {
				carry(client.player);
			}
		});
	}

	private static void tellBlocks() {
		if (Minecraft.getInstance().level != null) {
			Domes.keepOnly(Minecraft.getInstance().level);
			Domes.know(Minecraft.getInstance().level, List.copyOf(DOMES.keySet()));
		}
	}

	private static void put(DomeView view) {
		ClientDome known = DOMES.get(view.anchor());
		if (known == null) {
			DOMES.put(view.anchor(), new ClientDome(view));
		} else {
			known.receive(view);
		}
	}

	public static Collection<ClientDome> all() {
		return DOMES.values();
	}

	public static @Nullable ClientDome at(BlockPos anchor) {
		return DOMES.get(anchor);
	}

	/** Whether the ribs of a dome stand around this anchor. */
	public static boolean stand(BlockPos anchor) {
		ClientDome dome = DOMES.get(anchor);
		return dome != null && dome.stands();
	}

	/** The dome that a point is in, or null. */
	public static @Nullable ClientDome around(Vec3 point) {
		for (ClientDome dome : DOMES.values()) {
			if (DomeShape.contains(dome.view().anchor(), point)) {
				return dome;
			}
		}
		return null;
	}

	/** The lifts of light: the client moves its own player. */
	private static void carry(LocalPlayer player) {
		if (DOMES.isEmpty()) {
			return;
		}
		Double speed = DomeLift.speed(player, player.input.keyPresses.shift());
		if (speed != null && !(player.onGround() && player.input.keyPresses.shift())) {
			Vec3 motion = player.getDeltaMovement();
			player.setDeltaMovement(motion.x * 0.9, motion.y + (speed - motion.y) * 0.35, motion.z * 0.9);
			player.resetFallDistance();
			if (player.tickCount % HUM == 0) {
				player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), ModSounds.DOME_LIFT, SoundSource.BLOCKS, 0.5F * ProtostarConfig.get().machineVolume(), speed < 0 ? 0.9F : 1.1F, false);
			}
		}
	}
}
