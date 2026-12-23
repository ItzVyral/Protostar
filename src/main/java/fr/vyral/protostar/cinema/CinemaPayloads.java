package fr.vyral.protostar.cinema;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The server says that something is worth watching, and the player says when they have their eyes back. */
public final class CinemaPayloads {
	/** @param film its name, @param anchor what it is about, @param first whether this player has never seen it */
	public record Show(String film, BlockPos anchor, boolean first) implements CustomPacketPayload {
		public static final Type<Show> TYPE = new Type<>(Protostar.id("film"));
		public static final StreamCodec<ByteBuf, Show> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Show::film, BlockPos.STREAM_CODEC, Show::anchor, ByteBufCodecs.BOOL, Show::first, Show::new);

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** It has ended, it was skipped, or it was never shown. */
	public record Over(boolean watched) implements CustomPacketPayload {
		public static final Type<Over> TYPE = new Type<>(Protostar.id("film_over"));
		public static final StreamCodec<ByteBuf, Over> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Over::watched, Over::new);

		@Override
		public Type<Over> type() {
			return TYPE;
		}
	}

	private CinemaPayloads() {
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Over.TYPE, Over.CODEC);
	}
}
