package fr.vyral.protostar.gadget;

import fr.vyral.protostar.Protostar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the players around who holds what, so that they see the beam. */
public record GloveHoldPayload(int player, int held) implements CustomPacketPayload {
	public static final int NOTHING = -1;
	public static final Type<GloveHoldPayload> TYPE = new Type<>(Protostar.id("glove_hold"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GloveHoldPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, GloveHoldPayload::player, ByteBufCodecs.VAR_INT, GloveHoldPayload::held, GloveHoldPayload::new);

	@Override
	public Type<GloveHoldPayload> type() {
		return TYPE;
	}
}
