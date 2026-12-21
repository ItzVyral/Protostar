package fr.vyral.protostar.gadget;

import fr.vyral.protostar.Protostar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Asks to switch hovering. Carries nothing: the server looks at what the player really wears. */
public record ToggleHoverPayload() implements CustomPacketPayload {
	public static final ToggleHoverPayload INSTANCE = new ToggleHoverPayload();
	public static final Type<ToggleHoverPayload> TYPE = new Type<>(Protostar.id("toggle_hover"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ToggleHoverPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public Type<ToggleHoverPayload> type() {
		return TYPE;
	}
}
