package fr.vyral.protostar.machine.menu;

import fr.vyral.protostar.Protostar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MachineViewPayload(int containerId, MachineView view) implements CustomPacketPayload {
	public static final Type<MachineViewPayload> TYPE = new Type<>(Protostar.id("machine_view"));
	public static final StreamCodec<RegistryFriendlyByteBuf, MachineViewPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, MachineViewPayload::containerId, MachineView.STREAM_CODEC, MachineViewPayload::view, MachineViewPayload::new);

	@Override
	public Type<MachineViewPayload> type() {
		return TYPE;
	}
}
