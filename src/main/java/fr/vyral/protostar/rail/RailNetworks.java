package fr.vyral.protostar.rail;

import fr.vyral.protostar.network.NetworkManager;
import net.minecraft.server.level.ServerLevel;

/** The rail networks. */
public final class RailNetworks {
	private static final NetworkManager.Kind<RailNetwork> KIND = new NetworkManager.Kind<>(RailBlockEntity.class, RailNetwork::new);

	private RailNetworks() {
	}

	public static NetworkManager<RailNetwork> of(ServerLevel level) {
		return KIND.of(level);
	}

	public static void initialize() {
		KIND.listen();
	}
}
