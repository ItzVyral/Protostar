package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What every player knows of Aphélie, as soon as a hole was born: where it is, and the white holes above it. */
public record ApheliaPayload(Optional<BlockPos> middle, List<Mouth> mouths) implements CustomPacketPayload {
	public static final Type<ApheliaPayload> TYPE = new Type<>(Protostar.id("aphelia"));
	public static final StreamCodec<ByteBuf, ApheliaPayload> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC.apply(ByteBufCodecs::optional), ApheliaPayload::middle,
			Mouth.CODEC.apply(ByteBufCodecs.list()), ApheliaPayload::mouths, ApheliaPayload::new);

	/** @param opened when, in the time of the game. @param busy whether something is coming out of it */
	public record Mouth(int slot, int seed, long opened, boolean busy) {
		private static final StreamCodec<ByteBuf, Mouth> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Mouth::slot, ByteBufCodecs.INT, Mouth::seed, ByteBufCodecs.VAR_LONG, Mouth::opened, ByteBufCodecs.BOOL, Mouth::busy,
				Mouth::new);
	}

	@Override
	public Type<ApheliaPayload> type() {
		return TYPE;
	}
}
