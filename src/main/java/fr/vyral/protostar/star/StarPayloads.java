package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What the server says about the stars. The players never answer: they act through the anchor, or by throwing things. */
public final class StarPayloads {
	/** Every star of the level: sent when a player arrives in it. */
	public record Sky(List<StarView> stars) implements CustomPacketPayload {
		public static final Type<Sky> TYPE = new Type<>(Protostar.id("stars"));
		public static final StreamCodec<ByteBuf, Sky> CODEC = StreamCodec.composite(StarView.STREAM_CODEC.apply(ByteBufCodecs.list()), Sky::stars, Sky::new);

		@Override
		public Type<Sky> type() {
			return TYPE;
		}
	}

	/** One star that changed. */
	public record Changed(StarView star) implements CustomPacketPayload {
		public static final Type<Changed> TYPE = new Type<>(Protostar.id("star"));
		public static final StreamCodec<ByteBuf, Changed> CODEC = StreamCodec.composite(StarView.STREAM_CODEC, Changed::star, Changed::new);

		@Override
		public Type<Changed> type() {
			return TYPE;
		}
	}

	public record Gone(BlockPos anchor) implements CustomPacketPayload {
		public static final Type<Gone> TYPE = new Type<>(Protostar.id("star_gone"));
		public static final StreamCodec<ByteBuf, Gone> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Gone::anchor, Gone::new);

		@Override
		public Type<Gone> type() {
			return TYPE;
		}
	}

	/** It has eaten. {@code from} is the side where the food came in, seen from the middle of the star. */
	public record Ate(BlockPos anchor, StarFood.Show show, Vec3 from) implements CustomPacketPayload {
		public static final Type<Ate> TYPE = new Type<>(Protostar.id("star_ate"));
		public static final StreamCodec<ByteBuf, Ate> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Ate::anchor,
				ByteBufCodecs.idMapper(index -> StarFood.Show.values()[Math.floorMod(index, StarFood.Show.values().length)], StarFood.Show::ordinal), Ate::show,
				Vec3.STREAM_CODEC, Ate::from, Ate::new);

		@Override
		public Type<Ate> type() {
			return TYPE;
		}
	}

	/** Something has just gone past the edge of a hole, at a place of the world. It is already eaten: this is only for the eyes. */
	public record Swallowed(BlockPos anchor, ItemStack stack, Vec3 at) implements CustomPacketPayload {
		public static final Type<Swallowed> TYPE = new Type<>(Protostar.id("star_swallowed"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Swallowed> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Swallowed::anchor, ItemStack.OPTIONAL_STREAM_CODEC, Swallowed::stack,
				Vec3.STREAM_CODEC, Swallowed::at, Swallowed::new);

		@Override
		public Type<Swallowed> type() {
			return TYPE;
		}
	}

	/** This player has gone through something that no eye can follow: an iris closes, and opens again on the other side. */
	public record Iris(boolean hole) implements CustomPacketPayload {
		public static final Type<Iris> TYPE = new Type<>(Protostar.id("iris"));
		public static final StreamCodec<ByteBuf, Iris> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Iris::hole, Iris::new);

		@Override
		public Type<Iris> type() {
			return TYPE;
		}
	}

	/** One item leaves the anchor and climbs towards the star. It is already eaten: this is only for the eyes. */
	public record Rising(BlockPos anchor, ItemStack stack) implements CustomPacketPayload {
		public static final Type<Rising> TYPE = new Type<>(Protostar.id("star_rising"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Rising> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Rising::anchor, ItemStack.OPTIONAL_STREAM_CODEC, Rising::stack, Rising::new);

		@Override
		public Type<Rising> type() {
			return TYPE;
		}
	}

	/** The blocks that the collapse seems to tear away. They never leave the world: only the clients see them fly. */
	public record Pulled(BlockPos anchor, List<BlockPos> blocks) implements CustomPacketPayload {
		public static final Type<Pulled> TYPE = new Type<>(Protostar.id("star_pulled"));
		public static final StreamCodec<ByteBuf, Pulled> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Pulled::anchor, BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), Pulled::blocks, Pulled::new);

		@Override
		public Type<Pulled> type() {
			return TYPE;
		}
	}

	private StarPayloads() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Sky.TYPE, Sky.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Changed.TYPE, Changed.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Gone.TYPE, Gone.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Ate.TYPE, Ate.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Rising.TYPE, Rising.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Swallowed.TYPE, Swallowed.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Iris.TYPE, Iris.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Pulled.TYPE, Pulled.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DugPayload.TYPE, DugPayload.CODEC);
	}
}
