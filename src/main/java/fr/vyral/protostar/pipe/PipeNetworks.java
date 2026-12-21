package fr.vyral.protostar.pipe;

import fr.vyral.protostar.network.NetworkManager;
import net.minecraft.server.level.ServerLevel;

/** The fluid networks. */
public final class PipeNetworks {
	private static final NetworkManager.Kind<PipeNetwork> KIND = new NetworkManager.Kind<>(FluidPipeBlockEntity.class, PipeNetwork::new);

	private PipeNetworks() {
	}

	public static NetworkManager<PipeNetwork> of(ServerLevel level) {
		return KIND.of(level);
	}

	public static void initialize() {
		KIND.listen();
	}
}
