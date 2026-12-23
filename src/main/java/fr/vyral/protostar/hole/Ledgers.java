package fr.vyral.protostar.hole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/** The {@link Ledger} of every hole of this world: opened with it, checked after a crash, and told when the world has been saved. */
public final class Ledgers {
	private static final String FOLDER = "protostar/ledger";
	private static final String ENDING = ".log";
	private static final String PLACE = "place";
	/** Once a chunk was handed over to be saved, the disk has it for sure after this many ticks. */
	private static final int SAVED_FOR_SURE = 200;
	private static final int INTERVAL = 20;
	/** That we ask for ourselves, in ticks. */
	private static final int BETWEEN_SAVES = 1_200;

	/** Where a hole eats, and where it gives back. */
	public record Place(ResourceKey<Level> from, ResourceKey<Level> to) {
		private static final Codec<ResourceKey<Level>> LEVEL = ResourceKey.codec(Registries.DIMENSION);
		private static final Codec<Place> CODEC = RecordCodecBuilder.create(instance -> instance.group(LEVEL.fieldOf("from").forGetter(Place::from), LEVEL.fieldOf("to").forGetter(Place::to)).apply(instance, Place::new));
	}

	private static final class Open {
		private final Ledger ledger;
		private @Nullable Recovery recovery;

		private Open(Ledger ledger) {
			this.ledger = ledger;
		}
	}

	private static final Map<UUID, Open> OPEN = new HashMap<>();
	/** Those that are there, but could not be read. The chunks must not forget them. */
	private static final Set<UUID> SHUT = new HashSet<>();
	private static int clock;
	private static long lastSaved = -BETWEEN_SAVES;

	private Ledgers() {
	}

	public static void initialize() {
		ChunkMarks.initialize();
		Recovery.initialize();
		// Before the first chunk: what comes back with it may be written here.
		ServerLifecycleEvents.SERVER_STARTING.register(Ledgers::openAll);
		ServerLifecycleEvents.SERVER_STARTED.register(Ledgers::recover);
		// The world has been saved for the last time.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> closeAll());
		ServerTickEvents.END_SERVER_TICK.register(Ledgers::tick);
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> OPEN.values().forEach(open -> {
			Place place = place(open.ledger);
			if (place != null) {
				creaturesSaved(open.ledger, server.overworld().getGameTime(), force || writes(server.getLevel(place.from)), force || writes(server.getLevel(place.to)));
			}
		}));
		ServerEntityEvents.ENTITY_LOAD.register(Ledgers::reappeared);
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			if (!generated && chunk.hasAttached(ChunkMarks.TYPE)) {
				ChunkMarks.clean(chunk, hole -> OPEN.containsKey(hole) || SHUT.contains(hole));
			}
		});
	}

	private static Path folder(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve(FOLDER);
	}

	private static void openAll(MinecraftServer server) {
		Path folder = folder(server);
		if (!Files.isDirectory(folder)) {
			return;
		}
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.filter(each -> each.toString().endsWith(ENDING)).toList()) {
				String name = file.getFileName().toString();
				UUID hole;
				try {
					hole = UUID.fromString(name.substring(0, name.length() - ENDING.length()));
				} catch (IllegalArgumentException other) {
					continue;
				}
				try {
					OPEN.put(hole, new Open(Ledger.open(file)));
				} catch (IOException | RuntimeException wrong) {
					SHUT.add(hole);
					Protostar.LOGGER.error("The ledger {} cannot be opened. It is left as it is: what it holds will come back once it can be read", file, wrong);
				}
			}
		} catch (IOException wrong) {
			Protostar.LOGGER.error("The ledgers of the black holes cannot be listed", wrong);
		}
	}

	private static void recover(MinecraftServer server) {
		OPEN.forEach((hole, open) -> {
			Place place = place(open.ledger);
			if (open.ledger.isClean() || place == null) {
				return;
			}
			ServerLevel from = server.getLevel(place.from);
			ServerLevel to = server.getLevel(place.to);
			if (from != null && to != null) {
				open.recovery = new Recovery(open.ledger, hole, from, to);
			}
		});
	}

	private static void closeAll() {
		OPEN.values().forEach(open -> {
			try {
				if (open.recovery == null) {
					open.ledger.close();
				} else {
					// Not everything was compared yet: the next start will begin again.
					open.ledger.abandon();
				}
			} catch (IOException wrong) {
				Protostar.LOGGER.error("The ledger {} was not closed properly: it will be checked at the next start", open.ledger.file(), wrong);
			}
		});
		OPEN.clear();
		SHUT.clear();
	}

	/** The ledger of this hole, a new one if it never had any. @return null when it cannot be written: then the hole must not eat */
	public static @Nullable Ledger start(MinecraftServer server, UUID hole, Place place) {
		Open open = OPEN.get(hole);
		if (open != null) {
			// A disk that was full may have cut its very first words.
			return place(open.ledger) != null || locate(open.ledger, place) ? open.ledger : null;
		}
		Path file = folder(server).resolve(hole + ENDING);
		try {
			if (Files.exists(file)) {
				// It could not be opened when the world started: whatever is in it comes first.
				return null;
			}
			Ledger ledger = Ledger.open(file);
			if (!locate(ledger, place)) {
				ledger.abandon();
				Files.deleteIfExists(file);
				return null;
			}
			OPEN.put(hole, new Open(ledger));
			return ledger;
		} catch (IOException wrong) {
			Protostar.LOGGER.error("No ledger can be started at {}: this hole will not eat anything", file, wrong);
			forgetEmpty(file);
			return null;
		}
	}

	private static boolean locate(Ledger ledger, Place place) {
		CompoundTag note = ledger.note();
		note.store(PLACE, Place.CODEC, place);
		return ledger.note(note);
	}

	/** As long as it is there, this hole could not start again. Only when nothing was ever written in it. */
	private static void forgetEmpty(Path file) {
		try {
			if (Files.exists(file) && Files.size(file) <= Ledger.NOTHING) {
				Files.delete(file);
			}
		} catch (IOException wrong) {
			Protostar.LOGGER.warn("The empty ledger {} could not be deleted", file, wrong);
		}
	}

	public static @Nullable Ledger of(UUID hole) {
		Open open = OPEN.get(hole);
		return open == null ? null : open.ledger;
	}

	/** Whether things may go in and out: not while a crash is being sorted out. */
	public static boolean isReady(UUID hole) {
		Open open = OPEN.get(hole);
		return open != null && open.recovery == null;
	}

	public static List<UUID> all() {
		return List.copyOf(OPEN.keySet());
	}

	public static @Nullable Place place(Ledger ledger) {
		return ledger.note().read(PLACE, Place.CODEC, NbtOps.INSTANCE).orElse(null);
	}

	/** Everything has come back, and the hole is gone. */
	public static void retire(UUID hole) {
		Open open = OPEN.get(hole);
		if (open != null && open.recovery == null && open.ledger.isEmpty()) {
			OPEN.remove(hole);
			try {
				open.ledger.delete();
			} catch (IOException wrong) {
				Protostar.LOGGER.warn("The empty ledger {} could not be deleted", open.ledger.file(), wrong);
			}
		}
	}

	private static void tick(MinecraftServer server) {
		if (OPEN.isEmpty()) {
			return;
		}
		boolean now = ++clock % INTERVAL == 0;
		for (Map.Entry<UUID, Open> entry : OPEN.entrySet()) {
			Open open = entry.getValue();
			if (open.recovery != null) {
				open.recovery = open.recovery.tick() ? null : open.recovery;
			} else if (now) {
				Place place = place(open.ledger);
				ServerLevel to = place == null ? null : server.getLevel(place.to);
				ServerLevel from = place == null ? null : server.getLevel(place.from);
				if (to != null) {
					land(open.ledger, entry.getKey(), to, server.overworld().getGameTime());
				}
				if (from != null) {
					leave(open.ledger, from, server.overworld().getGameTime());
				}
			}
			if (now && open.ledger.isUnsent()) {
				// A power cut may cost this last second. The disk takes its time, and the game does not wait for it.
				Util.ioPool().execute(open.ledger::force);
			}
		}
	}

	/** Not while an operator has turned the saving off, for a backup: then even what falls asleep is not written. */
	private static boolean writes(@Nullable ServerLevel level) {
		return level != null && !level.noSave();
	}

	/** Blocks: as soon as their chunk has been saved. Creatures: their saving cannot be seen, see {@link #creaturesSaved}. */
	static void land(Ledger ledger, UUID hole, ServerLevel to, long now) {
		if (!writes(to)) {
			return;
		}
		for (Ledger.Flight flight : ledger.flights()) {
			Ledger.Thing thing = ledger.thing(flight.from);
			LevelChunk chunk = to.getChunkSource().getChunkNow(flight.where.getX() >> 4, flight.where.getZ() >> 4);
			if (flight.savedSince < 0 && !isAlive(thing) && (chunk == null || !chunk.isUnsaved())) {
				flight.savedSince = now;
			}
			if (flight.savedSince >= 0 && now - flight.savedSince >= SAVED_FOR_SURE) {
				ledger.land(flight.from, flight.to);
				if (chunk != null) {
					ChunkMarks.settled(chunk, hole, flight.from, flight.to);
				}
			}
		}
	}

	/** Loose items come back in a barrel, which is a block. */
	private static boolean isAlive(Ledger.@Nullable Thing thing) {
		return thing != null && thing.uuid != null && !thing.loose;
	}

	private static void creaturesSaved(Ledger ledger, long now, boolean left, boolean arrived) {
		for (Ledger.Flight flight : ledger.flights()) {
			if (arrived && flight.savedSince < 0 && isAlive(ledger.thing(flight.from))) {
				flight.savedSince = now;
			}
		}
		for (Ledger.Thing thing : ledger.things()) {
			if (left && thing.uuid != null && thing.savedSince < 0) {
				thing.savedSince = now;
			}
		}
	}

	/**
	 * The two worlds of a hole are not saved at the same time. What was eaten may only come out once the place it left was saved without it:
	 * a crash between the two then finds it once, in one of them or in the ledger.
	 */
	static void leave(Ledger ledger, ServerLevel from, long now) {
		if (!writes(from)) {
			return;
		}
		for (Ledger.Batch batch : ledger.batches()) {
			if (!batch.settled) {
				batch.savedSince = batch.savedSince < 0 && isSaved(from, batch.chunk) ? now : batch.savedSince;
				batch.settled = batch.savedSince >= 0 && now - batch.savedSince >= SAVED_FOR_SURE;
			}
		}
		for (Ledger.Thing thing : ledger.things()) {
			if (!thing.settled) {
				thing.savedSince = thing.savedSince < 0 && thing.uuid == null && isSaved(from, thing.chunk) ? now : thing.savedSince;
				thing.settled = thing.savedSince >= 0 && now - thing.savedSince >= SAVED_FOR_SURE;
			}
		}
	}

	private static boolean isSaved(ServerLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
		return chunk == null || !chunk.isUnsaved();
	}

	/** Creatures and loose items are only saved every five minutes, and the rest too when the server is busy. When nothing else is left to give back, nobody waits for that. */
	static void saveSource(MinecraftServer server, UUID hole) {
		Open open = OPEN.get(hole);
		Place place = open == null ? null : place(open.ledger);
		ServerLevel from = place == null ? null : server.getLevel(place.from);
		long now = server.overworld().getGameTime();
		if (from != null && !from.noSave() && Math.abs(now - lastSaved) > BETWEEN_SAVES && (open.ledger.things().stream().anyMatch(thing -> thing.savedSince < 0 && !thing.settled) || open.ledger.batches().stream().anyMatch(batch -> batch.savedSince < 0 && !batch.settled))) {
			lastSaved = now;
			from.save(null, false, false);
			creaturesSaved(open.ledger, now, true, false);
		}
	}

	/** A crash brings back creatures that were already eaten, sometimes much later, with the chunk where they were saved. */
	private static void reappeared(Entity entity, ServerLevel level) {
		for (Open open : OPEN.values()) {
			Ledger.Thing thing = open.ledger.creature(entity.getUUID());
			if (thing != null && thing.step == Ledger.Step.WAITING) {
				Recovery.seen(open.ledger, level, thing, entity);
				return;
			}
		}
	}
}
