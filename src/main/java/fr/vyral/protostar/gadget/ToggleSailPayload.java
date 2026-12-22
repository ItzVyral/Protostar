package fr.vyral.protostar.gadget;

import fr.vyral.protostar.Protostar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Asks to open or to close the sail. Carries nothing: the server looks at what the player really wears, and where. */
public record ToggleSailPayload() implements CustomPacketPayload {
	public static final ToggleSailPayload INSTANCE = new ToggleSailPayload();
	public static final Type<ToggleSailPayload> TYPE = new Type<>(Protostar.id("toggle_sail"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ToggleSailPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public Type<ToggleSailPayload> type() {
		return TYPE;
	}
}
