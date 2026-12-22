package fr.vyral.protostar.client.star;

import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarView;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The stars that this player can see, as the server tells them. */
public final class ClientStars {
	private static final Map<BlockPos, ClientStar> STARS = new HashMap<>();
	private static @Nullable ClientLevel level;

	private ClientStars() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Sky.TYPE, (payload, context) -> replace(payload.stars()));
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Changed.TYPE, (payload, context) -> put(payload.star()));
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Gone.TYPE, (payload, context) -> STARS.remove(payload.anchor()));
		ClientPlayNetworking.registerGlobalReceiver(StarPayloads.Ate.TYPE, (payload, context) -> {
			ClientStar star = STARS.get(payload.anchor());
			if (star != null) {
				star.ate(payload.show(), payload.from());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(STARS::clear));
		ClientTickEvents.END_LEVEL_TICK.register(current -> {
			if (current != level) {
				level = current;
			}
			STARS.values().forEach(star -> star.tick(current));
		});
	}

	private static void replace(List<StarView> stars) {
		STARS.clear();
		stars.forEach(ClientStars::put);
	}

	public static void put(StarView view) {
		ClientStar known = STARS.get(view.anchor());
		if (known == null) {
			STARS.put(view.anchor(), new ClientStar(view));
		} else {
			known.receive(view);
		}
	}

	public static void remove(BlockPos anchor) {
		STARS.remove(anchor);
	}

	public static Collection<ClientStar> all() {
		return STARS.values();
	}

	public static @Nullable ClientStar at(BlockPos anchor) {
		return STARS.get(anchor);
	}

	public static @Nullable ClientStar nearest(Vec3 place) {
		ClientStar nearest = null;
		for (ClientStar star : STARS.values()) {
			if (nearest == null || star.view().centre().distanceToSqr(place) < nearest.view().centre().distanceToSqr(place)) {
				nearest = star;
			}
		}
		return nearest;
	}
}
