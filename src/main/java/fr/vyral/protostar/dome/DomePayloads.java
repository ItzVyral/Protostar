package fr.vyral.protostar.dome;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the server says about the domes. The players never answer: they act through the console. */
public final class DomePayloads {
	/** Every dome of the level: sent when a player arrives in it. */
	public record All(List<DomeView> domes) implements CustomPacketPayload {
		public static final Type<All> TYPE = new Type<>(Protostar.id("domes"));
		public static final StreamCodec<ByteBuf, All> CODEC = StreamCodec.composite(DomeView.STREAM_CODEC.apply(ByteBufCodecs.list()), All::domes, All::new);

		@Override
		public Type<All> type() {
			return TYPE;
		}
	}

	public record Changed(DomeView dome) implements CustomPacketPayload {
		public static final Type<Changed> TYPE = new Type<>(Protostar.id("dome"));
		public static final StreamCodec<ByteBuf, Changed> CODEC = StreamCodec.composite(DomeView.STREAM_CODEC, Changed::dome, Changed::new);

		@Override
		public Type<Changed> type() {
			return TYPE;
		}
	}

	public record Gone(BlockPos anchor) implements CustomPacketPayload {
		public static final Type<Gone> TYPE = new Type<>(Protostar.id("dome_gone"));
		public static final StreamCodec<ByteBuf, Gone> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Gone::anchor, Gone::new);

		@Override
		public Type<Gone> type() {
			return TYPE;
		}
	}

	private DomePayloads() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(All.TYPE, All.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Changed.TYPE, Changed.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Gone.TYPE, Gone.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(FightView.TYPE, FightView.CODEC);
	}
}
