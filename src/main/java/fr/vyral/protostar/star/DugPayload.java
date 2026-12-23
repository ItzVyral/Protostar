package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.BitSet;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What the digging of a big crater, or the building of a mountain, changed in one chunk, all at once: the pieces that were touched and their light, nothing
 * else. The packet of the game would send the whole chunk, and make the computer of the player draw it again with its eight
 * neighbours, from the bottom of the world to the sky.
 *
 * @param low      the lowest block that changed
 * @param high     the highest one
 * @param sections the pieces of chunk between both, one after the other
 */
public record DugPayload(int x, int z, int low, int high, byte[] sections, Map<Heightmap.Types, long[]> heights, ClientboundLightUpdatePacketData light) implements CustomPacketPayload {
	public static final Type<DugPayload> TYPE = new Type<>(Protostar.id("dug"));
	public static final StreamCodec<ByteBuf, DugPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT, DugPayload::x, ByteBufCodecs.INT, DugPayload::z, ByteBufCodecs.VAR_INT, DugPayload::low,
			ByteBufCodecs.VAR_INT, DugPayload::high, ByteBufCodecs.byteArray(1 << 20), DugPayload::sections,
			ByteBufCodecs.map(size -> new EnumMap<>(Heightmap.Types.class), Heightmap.Types.STREAM_CODEC, ByteBufCodecs.LONG_ARRAY), DugPayload::heights,
			ClientboundLightUpdatePacketData.STREAM_CODEC, DugPayload::light, DugPayload::new);

	/** Tells those who see this chunk what has changed there, as soon as its new light has been worked out. */
	public static void show(ServerLevel level, ChunkPos pos, int low, int high) {
		level.getChunkSource().getLightEngine().waitForPendingTasks(pos.x(), pos.z()).thenRunAsync(() -> {
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
			Collection<ServerPlayer> players = PlayerLookup.tracking(level, pos);
			if (chunk != null && !players.isEmpty()) {
				DugPayload packet = of(level, chunk, low, high);
				players.forEach(player -> ServerPlayNetworking.send(player, packet));
			}
		}, level.getServer());
	}

	static DugPayload of(ServerLevel level, LevelChunk chunk, int low, int high) {
		int first = chunk.getSectionIndex(low);
		int last = chunk.getSectionIndex(high);
		int size = 0;
		for (int index = first; index <= last; index++) {
			size += chunk.getSection(index).getSerializedSize();
		}
		byte[] sections = new byte[size];
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(sections).writerIndex(0));
		for (int index = first; index <= last; index++) {
			chunk.getSection(index).write(buffer);
		}
		Map<Heightmap.Types, long[]> heights = new EnumMap<>(Heightmap.Types.class);
		for (Map.Entry<Heightmap.Types, Heightmap> height : chunk.getHeightmaps()) {
			if (height.getKey().sendToClient()) {
				heights.put(height.getKey(), height.getValue().getRawData().clone());
			}
		}
		// The light comes down into the hole, and what glows in it lights a little more than it.
		int bottom = level.getLightEngine().getMinLightSection();
		BitSet lit = new BitSet();
		lit.set(SectionPos.blockToSectionCoord(low) - 1 - bottom, SectionPos.blockToSectionCoord(high) + 2 - bottom);
		ChunkPos pos = chunk.getPos();
		return new DugPayload(pos.x(), pos.z(), low, high, sections, heights, new ClientboundLightUpdatePacketData(pos, level.getLightEngine(), lit, lit));
	}

	@Override
	public Type<DugPayload> type() {
		return TYPE;
	}
}
