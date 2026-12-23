package fr.vyral.protostar.client.star;

import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The stars that this player can see, as the server tells them. */
public final class ClientStars {
	private static final Map<BlockPos, ClientStar> STARS = new HashMap<>();
	private static final double HUSHED = 32;

	private ClientStars() {
	}

	public static void initialize() {
		DugChunks.initialize();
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
		ClientTickEvents.END_LEVEL_TICK.register(level -> STARS.values().forEach(star -> star.tick(level)));
	}

	/** The player has just arrived in a dimension: what belonged to the last one is forgotten. */
	private static void replace(List<StarView> stars) {
		StarDebris.clear();
		// The same star keeps the face it had: only those that are not there any more leave.
		STARS.values().removeIf(known -> stars.stream().noneMatch(star -> star.anchor().equals(known.view().anchor()) && star.seed() == known.view().seed()));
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

	/** How much of the sound of a machine is left, between 0 and 1: under a black hole, everything seems far away. */
	public static float quiet(BlockPos machine) {
		for (ClientStar star : STARS.values()) {
			if (star.view().stage() == StarStage.BLACK_HOLE && star.view().phase() != StarPhase.BURST && star.view().phase() != StarPhase.FADING && star.view().anchor().closerThan(machine, HUSHED)) {
				return 0.4F;
			}
		}
		return 1;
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
