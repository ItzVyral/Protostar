package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What every player knows of Aphélie: its white holes, the scars that lead there, and the Rift that leads home.
 *
 * @param rift the ground at its foot
 */
public record ApheliaPayload(BlockPos rift, List<Mouth> mouths, List<Scar> scars) implements CustomPacketPayload {
	public static final Type<ApheliaPayload> TYPE = new Type<>(Protostar.id("aphelia"));
	public static final StreamCodec<ByteBuf, ApheliaPayload> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, ApheliaPayload::rift,
			Mouth.CODEC.apply(ByteBufCodecs.list()), ApheliaPayload::mouths, Scar.CODEC.apply(ByteBufCodecs.list()), ApheliaPayload::scars, ApheliaPayload::new);

	/** @param opened when, in the time of the game. @param busy whether something is coming out of it */
	public record Mouth(int slot, int seed, long opened, boolean busy) {
		private static final StreamCodec<ByteBuf, Mouth> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Mouth::slot, ByteBufCodecs.INT, Mouth::seed, ByteBufCodecs.VAR_LONG, Mouth::opened, ByteBufCodecs.BOOL, Mouth::busy,
				Mouth::new);
	}

	public record Scar(GlobalPos foot, long opened) {
		private static final StreamCodec<ByteBuf, Scar> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC, Scar::foot, ByteBufCodecs.VAR_LONG, Scar::opened, Scar::new);
	}

	@Override
	public Type<ApheliaPayload> type() {
		return TYPE;
	}
}
