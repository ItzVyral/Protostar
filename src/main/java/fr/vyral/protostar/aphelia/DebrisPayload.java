package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * A piece of a world is falling: from there, to there, and when.
 *
 * @param start the moment it appears, in the time of the game
 * @param lands whether something will be hit: otherwise it goes down into the void
 */
public record DebrisPayload(Vec3 from, Vec3 to, long start, boolean lands) implements CustomPacketPayload {
	public static final Type<DebrisPayload> TYPE = new Type<>(Protostar.id("debris"));
	public static final StreamCodec<ByteBuf, DebrisPayload> CODEC = StreamCodec.composite(Vec3.STREAM_CODEC, DebrisPayload::from, Vec3.STREAM_CODEC, DebrisPayload::to, ByteBufCodecs.VAR_LONG, DebrisPayload::start,
			ByteBufCodecs.BOOL, DebrisPayload::lands, DebrisPayload::new);

	@Override
	public Type<DebrisPayload> type() {
		return TYPE;
	}
}
