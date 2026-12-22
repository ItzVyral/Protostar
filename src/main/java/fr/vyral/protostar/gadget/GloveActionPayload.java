package fr.vyral.protostar.gadget;

import fr.vyral.protostar.Protostar;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What a player asks of the thing held by the glove. Says nothing about what it is: only the server knows. */
public record GloveActionPayload(Action action, int amount) implements CustomPacketPayload {
	public enum Action {
		THROW, REACH, TURN;

		private static final Action[] VALUES = values();
	}

	public static final Type<GloveActionPayload> TYPE = new Type<>(Protostar.id("glove_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, GloveActionPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> buffer.writeByte(payload.action.ordinal()).writeByte(payload.amount),
			buffer -> new GloveActionPayload(Action.VALUES[Math.floorMod(buffer.readByte(), Action.VALUES.length)], buffer.readByte()));

	@Override
	public Type<GloveActionPayload> type() {
		return TYPE;
	}
}
