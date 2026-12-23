package fr.vyral.protostar.gate;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the server says about the gates. The players never answer: they walk. */
public final class GatePayloads {
	/** How wide and how high the picture of the other side is. */
	public static final int WIDTH = GateWindow.WIDTH;
	public static final int HEIGHT = GateWindow.HEIGHT;
	public static final int STAR = GateWindow.STAR & 0xFF;
	public static final int DARK = GateWindow.DARK & 0xFF;

	/** Everything around the other gate, in the colours of the maps, then those of its sky, of its horizon and of its star. */
	public record Window(BlockPos gate, byte[] picture, int sky, int fog, int star) implements CustomPacketPayload {
		public static final Type<Window> TYPE = new Type<>(Protostar.id("gate_window"));
		public static final StreamCodec<ByteBuf, Window> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Window::gate, ByteBufCodecs.byteArray(WIDTH * HEIGHT), Window::picture,
				ByteBufCodecs.INT, Window::sky, ByteBufCodecs.INT, Window::fog, ByteBufCodecs.INT, Window::star, Window::new);

		@Override
		public Type<Window> type() {
			return TYPE;
		}
	}

	private GatePayloads() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Window.TYPE, Window.CODEC);
		GateCoreBlockEntity.initialize();
	}
}
