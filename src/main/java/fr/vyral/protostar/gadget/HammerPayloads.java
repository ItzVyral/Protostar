package fr.vyral.protostar.gadget;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** What the server says about the hammers. Nothing goes the other way: it knows where the players look. */
public final class HammerPayloads {
	/** Whether the ring that a player draws would do something where it is. Sent only when it changes. */
	public record Aim(int player, boolean allowed) implements CustomPacketPayload {
		public static final Type<Aim> TYPE = new Type<>(Protostar.id("hammer_aim"));
		public static final StreamCodec<ByteBuf, Aim> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Aim::player, ByteBufCodecs.BOOL, Aim::allowed, Aim::new);

		@Override
		public Type<Aim> type() {
			return TYPE;
		}
	}

	/**
	 * The light has been called: it will fall there.
	 *
	 * @param start when it was called, in the time of the game. It falls {@link OrbitalHammer#FALL} ticks later
	 * @param color of the star
	 * @param angle for a pulsar, the direction of its row of strokes, in radians
	 */
	public record Strike(BlockPos anchor, Vec3 target, long start, OrbitalHammer.Style style, int color, float angle) implements CustomPacketPayload {
		public static final Type<Strike> TYPE = new Type<>(Protostar.id("hammer_strike"));
		public static final StreamCodec<ByteBuf, Strike> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Strike::anchor, Vec3.STREAM_CODEC, Strike::target, ByteBufCodecs.VAR_LONG, Strike::start,
				ByteBufCodecs.idMapper(index -> OrbitalHammer.Style.values()[Math.floorMod(index, OrbitalHammer.Style.values().length)], OrbitalHammer.Style::ordinal), Strike::style,
				ByteBufCodecs.INT, Strike::color, ByteBufCodecs.FLOAT, Strike::angle, Strike::new);

		@Override
		public Type<Strike> type() {
			return TYPE;
		}
	}

	private HammerPayloads() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Aim.TYPE, Aim.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Strike.TYPE, Strike.CODEC);
	}
}
