package fr.vyral.protostar.hole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * What the holes did in a chunk, saved with its blocks, in the same write. After a crash, a chunk then tells by itself whether it
 * was saved before or after a thing was taken from it, or put in it: nobody has to guess from what stands there.
 *
 * @param eaten  for each hole, the highest number that was taken from here
 * @param placed for each hole, the numbers that were put here, as {@link Ranges#ends()}
 */
record ChunkMarks(Map<UUID, Long> eaten, Map<UUID, List<Long>> placed) {
	private static final ChunkMarks NONE = new ChunkMarks(Map.of(), Map.of());
	private static final Codec<ChunkMarks> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("eaten", Map.of()).forGetter(ChunkMarks::eaten),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG.listOf()).optionalFieldOf("placed", Map.of()).forGetter(ChunkMarks::placed)).apply(instance, ChunkMarks::new));
	static final AttachmentType<ChunkMarks> TYPE = AttachmentRegistry.create(Protostar.id("ledger"), builder -> builder.persistent(CODEC));

	static void initialize() {
	}

	private static ChunkMarks of(LevelChunk chunk) {
		return chunk.getAttachedOrElse(TYPE, NONE);
	}

	private static void set(LevelChunk chunk, ChunkMarks marks) {
		if (marks.eaten.isEmpty() && marks.placed.isEmpty()) {
			chunk.removeAttached(TYPE);
		} else {
			chunk.setAttached(TYPE, marks);
		}
		chunk.markUnsaved();
	}

	static void eaten(LevelChunk chunk, UUID hole, long last) {
		ChunkMarks marks = of(chunk);
		if (marks.eaten.getOrDefault(hole, 0L) < last) {
			Map<UUID, Long> eaten = new HashMap<>(marks.eaten);
			eaten.put(hole, last);
			set(chunk, new ChunkMarks(Map.copyOf(eaten), marks.placed));
		}
	}

	/** Everything up to this number had been taken from this chunk when it was saved. */
	static long lastEaten(LevelChunk chunk, UUID hole) {
		return of(chunk).eaten.getOrDefault(hole, 0L);
	}

	static void placed(LevelChunk chunk, UUID hole, long from, long to) {
		ChunkMarks marks = of(chunk);
		Ranges ranges = Ranges.of(marks.placed.getOrDefault(hole, List.of()));
		ranges.add(from, to);
		set(chunk, marks.with(hole, ranges));
	}

	static boolean isPlaced(LevelChunk chunk, UUID hole, long id) {
		return Ranges.of(of(chunk).placed.getOrDefault(hole, List.of())).contains(id);
	}

	/** The file knows that they have landed: the chunk does not have to remember it any more. */
	static void settled(LevelChunk chunk, UUID hole, long from, long to) {
		ChunkMarks marks = of(chunk);
		if (marks.placed.containsKey(hole)) {
			Ranges ranges = Ranges.of(marks.placed.get(hole));
			ranges.remove(from, to);
			set(chunk, marks.with(hole, ranges));
		}
	}

	/** Forgets the holes that have nothing left to say. */
	static void clean(LevelChunk chunk, Predicate<UUID> known) {
		ChunkMarks marks = of(chunk);
		if (marks != NONE && !(marks.eaten.keySet().stream().allMatch(known) && marks.placed.keySet().stream().allMatch(known))) {
			Map<UUID, Long> eaten = new HashMap<>(marks.eaten);
			Map<UUID, List<Long>> placed = new HashMap<>(marks.placed);
			eaten.keySet().removeIf(known.negate());
			placed.keySet().removeIf(known.negate());
			set(chunk, new ChunkMarks(Map.copyOf(eaten), Map.copyOf(placed)));
		}
	}

	private ChunkMarks with(UUID hole, Ranges ranges) {
		Map<UUID, List<Long>> next = new HashMap<>(placed);
		if (ranges.isEmpty()) {
			next.remove(hole);
		} else {
			next.put(hole, List.copyOf(ranges.ends()));
		}
		return new ChunkMarks(eaten, Map.copyOf(next));
	}
}
