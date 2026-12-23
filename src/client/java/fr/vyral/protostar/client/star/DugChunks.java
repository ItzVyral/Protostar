package fr.vyral.protostar.client.star;

import fr.vyral.protostar.star.DugPayload;
import io.netty.buffer.Unpooled;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** Digs a chunk at once, as the server did, and draws again only what one can see of it: see {@link DugPayload}. */
final class DugChunks {
	private DugChunks() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(DugPayload.TYPE, (payload, context) -> {
			ClientLevel level = context.client().level;
			LevelChunk chunk = level == null ? null : level.getChunkSource().getChunk(payload.x(), payload.z(), ChunkStatus.FULL, false);
			// A chunk that has not come yet will come as it is now.
			if (chunk != null) {
				dig(level, chunk, payload);
			}
		});
	}

	private static void dig(ClientLevel level, LevelChunk chunk, DugPayload dug) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(dug.sections()));
		int first = chunk.getSectionIndex(dug.low());
		int last = chunk.getSectionIndex(dug.high());
		for (int index = first; index <= last; index++) {
			LevelChunkSection section = chunk.getSection(index);
			boolean empty = section.hasOnlyAir();
			section.read(buffer);
			if (section.hasOnlyAir() != empty) {
				level.getChunkSource().onSectionEmptinessChanged(dug.x(), chunk.getSectionYFromSectionIndex(index), dug.z(), !empty);
			}
		}
		// A black hole takes the chests and the machines too.
		for (BlockPos pos : List.copyOf(chunk.getBlockEntities().keySet())) {
			if (pos.getY() >= dug.low() && pos.getY() <= dug.high() && !chunk.getBlockState(pos).hasBlockEntity()) {
				chunk.removeBlockEntity(pos);
			}
		}
		dug.heights().forEach(chunk::setHeightmap);
		// Where the daylight stops: it can only have gone down.
		for (int column = 0; column < 256; column++) {
			int lowest = chunk.getSkyLightSources().getLowestSourceY(column & 15, column >> 4);
			if (lowest > level.getMinY()) {
				chunk.getSkyLightSources().update(chunk, column & 15, lowest - 1, column >> 4);
			}
		}
		level.queueLightUpdate(() -> {
			LevelLightEngine engine = level.getLightEngine();
			for (int index = first; index <= last; index++) {
				engine.updateSectionStatus(SectionPos.of(dug.x(), chunk.getSectionYFromSectionIndex(index), dug.z()), chunk.getSection(index).hasOnlyAir());
			}
			light(engine, dug, LightLayer.SKY, dug.light().skyYMask(), dug.light().emptySkyYMask(), dug.light().skyUpdates());
			light(engine, dug, LightLayer.BLOCK, dug.light().blockYMask(), dug.light().emptyBlockYMask(), dug.light().blockUpdates());
			// Its own blocks, and the walls that its four neighbours now show.
			int low = SectionPos.blockToSectionCoord(dug.low() - 1);
			int high = SectionPos.blockToSectionCoord(dug.high() + 1);
			level.setSectionRangeDirty(dug.x() - 1, low, dug.z(), dug.x() + 1, high, dug.z());
			level.setSectionRangeDirty(dug.x(), low, dug.z() - 1, dug.x(), high, dug.z() - 1);
			level.setSectionRangeDirty(dug.x(), low, dug.z() + 1, dug.x(), high, dug.z() + 1);
		});
	}

	private static void light(LevelLightEngine engine, DugPayload dug, LightLayer layer, BitSet full, BitSet empty, List<byte[]> updates) {
		Iterator<byte[]> next = updates.iterator();
		for (int index = 0; index < engine.getLightSectionCount(); index++) {
			if (full.get(index) || empty.get(index)) {
				engine.queueSectionData(layer, SectionPos.of(dug.x(), engine.getMinLightSection() + index, dug.z()), full.get(index) ? new DataLayer(next.next().clone()) : new DataLayer());
			}
		}
	}
}
