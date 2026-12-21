package fr.vyral.protostar.cable;

import fr.vyral.protostar.network.NetworkManager;
import net.minecraft.server.level.ServerLevel;

/** The energy networks. */
public final class CableNetworks {
	private static final NetworkManager.Kind<CableNetwork> KIND = new NetworkManager.Kind<>(CableBlockEntity.class, CableNetwork::new);

	private CableNetworks() {
	}

	public static NetworkManager<CableNetwork> of(ServerLevel level) {
		return KIND.of(level);
	}

	public static void initialize() {
		KIND.listen();
	}
}
