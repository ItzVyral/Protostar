package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * After a stop that was not one: some chunks were saved after the last meal, others before. One by one, the places where something
 * was put, then those where something was taken, are woken up and compared with the {@link Ledger}. Nothing goes in or out of the
 * ledger until this is over.
 *
 * <p>The rule is that nothing is lost. When the same thing is still in the world, its record is crossed out. When something else is
 * there, or the same with another content, both are kept: a crash may leave a thing twice, never zero times.
 */
final class Recovery {
	private static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Protostar.id("ledger"), new TicketType(60, TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
	private static final int RENEWAL = 20;
	/** A creature has had the time to walk a little. */
	private static final int AROUND = 1;
	private static final int DEEPEST = 32;

	private record Stop(boolean landing, ChunkPos chunk) {
	}

	private final Ledger ledger;
	private final UUID hole;
	private final ServerLevel from;
	private final ServerLevel to;
	private final Deque<Stop> stops = new ArrayDeque<>();
	private final Map<ChunkPos, Long> savedMarks = new HashMap<>();
	private int clock;
	/** For the console: what was found again, and what was never saved. */
	private long again;
	private long cancelled;

	/** @param from where the hole ate, @param to where it gives back */
	Recovery(Ledger ledger, UUID hole, ServerLevel from, ServerLevel to) {
		this.ledger = ledger;
		this.hole = hole;
		this.from = from;
		this.to = to;
		Set<Stop> places = new LinkedHashSet<>();
		ledger.flights().forEach(flight -> places.add(new Stop(true, ChunkPos.containing(flight.where))));
		ledger.batches().stream().filter(batch -> !batch.settled).forEach(batch -> places.add(new Stop(false, batch.chunk)));
		ledger.things().stream().filter(thing -> !thing.settled).forEach(thing -> places.add(new Stop(false, thing.chunk)));
		stops.addAll(places);
	}

	static void initialize() {
	}

	/** @return whether everything has been checked */
	boolean tick() {
		Stop stop = stops.peek();
		if (stop == null) {
			return true;
		}
		ServerLevel level = stop.landing ? to : from;
		if (clock++ % RENEWAL == 0) {
			level.getChunkSource().addTicketWithRadius(TICKET, stop.chunk, AROUND + 1);
		}
		LevelChunk chunk = level.getChunkSource().getChunkNow(stop.chunk.x(), stop.chunk.z());
		if (chunk == null || !entitiesAreHere(level, stop.chunk)) {
			return false;
		}
		if (stop.landing) {
			landings(chunk, stop.chunk);
		} else {
			sources(chunk, stop.chunk);
		}
		stops.poll();
		clock = 0;
		if (stops.isEmpty()) {
			Protostar.LOGGER.info("The ledger {} was checked after a crash: {} thing(s) had never left the world, {} wait again, {} are kept", ledger.file().getFileName(), cancelled, again, ledger.waiting());
		}
		return stops.isEmpty();
	}

	private static boolean entitiesAreHere(ServerLevel level, ChunkPos middle) {
		for (int x = -AROUND; x <= AROUND; x++) {
			for (int z = -AROUND; z <= AROUND; z++) {
				if (!level.areEntitiesLoaded(new ChunkPos(middle.x() + x, middle.z() + z).pack())) {
					return false;
				}
			}
		}
		return true;
	}

	// ---- Where something was put

	private void landings(LevelChunk chunk, ChunkPos pos) {
		for (Ledger.Flight flight : ledger.flights()) {
			if (!ChunkPos.containing(flight.where).equals(pos)) {
				continue;
			}
			Ledger.Thing thing = ledger.thing(flight.from);
			boolean there = ChunkMarks.isPlaced(chunk, hole, flight.from) || thing != null && thing.uuid != null && to.getEntityInAnyDimension(thing.uuid) != null;
			if (there) {
				ledger.land(flight.from, flight.to);
			} else {
				ledger.back(flight.from, flight.to);
				again += flight.to - flight.from + 1;
			}
		}
	}

	// ---- Where something was taken

	private void sources(LevelChunk chunk, ChunkPos pos) {
		long last = 0;
		for (Ledger.Batch batch : ledger.batches()) {
			if (!batch.settled && batch.chunk.equals(pos)) {
				last = Math.max(last, batch.last());
				if (savedMark(chunk) < batch.last()) {
					plain(chunk, batch);
				}
			}
		}
		for (Ledger.Thing thing : ledger.things()) {
			if (!thing.settled && thing.step == Ledger.Step.WAITING && thing.chunk.equals(pos)) {
				last = Math.max(last, thing.id);
				if (thing.uuid == null) {
					blocks(thing);
				} else if (from.getEntityInAnyDimension(thing.uuid) instanceof Entity entity) {
					cancelled += seen(ledger, from, thing, entity) ? 1 : 0;
				}
			}
		}
		// From now on, whatever is built there is something new.
		savedMark(chunk);
		ChunkMarks.eaten(chunk, hole, last);
	}

	/** What the chunk said when it was read from the disk: this check changes it as it goes. */
	private long savedMark(LevelChunk chunk) {
		return savedMarks.computeIfAbsent(chunk.getPos(), pos -> ChunkMarks.lastEaten(chunk, hole));
	}

	private void plain(LevelChunk chunk, Ledger.Batch batch) {
		try {
			List<Ledger.Cell> cells = ledger.plain(batch.first, batch.last());
			long start = -1;
			for (int index = 0; index <= cells.size(); index++) {
				long id = batch.first + index;
				boolean still = index < cells.size() && ledger.isPlainWaiting(id) && chunk.getBlockState(cells.get(index).pos()).equals(cells.get(index).state());
				if (still && start < 0) {
					start = id;
				} else if (!still && start >= 0) {
					ledger.cancel(start, id - 1);
					cancelled += id - start;
					start = -1;
				}
			}
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("Some blocks of {} could not be compared: they are kept", ledger.file(), wrong);
		}
	}

	private void blocks(Ledger.Thing thing) {
		try {
			List<Ledger.Cell> cells = ledger.cells(thing);
			List<Ledger.Cell> left = new ArrayList<>();
			boolean same = true;
			for (Ledger.Cell cell : cells) {
				LevelChunk chunk = from.getChunkAt(cell.pos());
				BlockState state = from.getBlockState(cell.pos());
				if (savedMark(chunk) >= thing.id || cell.state() == null || !Swallow.alone(state).equals(cell.state())) {
					same = false;
					continue;
				}
				left.add(cell);
				BlockEntity entity = from.getBlockEntity(cell.pos());
				// A machine that worked for one more second is still the same machine. What it holds is what counts.
				same &= treasure(cell.content()).equals(treasure(entity == null ? null : Swallow.content(from, entity)));
			}
			if (same) {
				ledger.cancel(thing.id, thing.id);
				cancelled++;
			} else if (left.size() < cells.size()) {
				// One half of a door on the line between two chunks: the whole door is in the ledger.
				left.stream().filter(cell -> cell.content() == null).forEach(cell -> Swallow.remove(from, cell.pos(), Block.UPDATE_CLIENTS));
			}
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("Something in {} could not be compared: it is kept", ledger.file(), wrong);
		}
	}

	/** Something that was eaten is in the world, as it was before. @return whether it was all there, and its record crossed out */
	static boolean seen(Ledger ledger, ServerLevel level, Ledger.Thing thing, Entity entity) {
		if (thing.step != Ledger.Step.WAITING) {
			return false;
		}
		try {
			CompoundTag now = Swallow.save(level, entity.getRootVehicle());
			if (now != null && treasure(ledger.entity(thing)).equals(treasure(now))) {
				ledger.cancel(thing.id, thing.id);
				return true;
			}
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("A creature of {} could not be compared: it is kept", ledger.file(), wrong);
		}
		return false;
	}

	/** Who is there and what they carry, in a fixed order. Their place, their health and their mood do not count. */
	static List<String> treasure(@Nullable CompoundTag thing) {
		return thing == null ? List.of() : Stream.concat(crew(thing), items(thing, 0)).sorted().toList();
	}

	private static Stream<String> crew(CompoundTag thing) {
		return Stream.concat(Stream.of(thing.getStringOr("id", "")), thing.getListOrEmpty("Passengers").stream().filter(CompoundTag.class::isInstance).flatMap(rider -> crew((CompoundTag) rider)));
	}

	/** Every stack, wherever it is written: in a chest, in a hand, in a box inside a chest. */
	private static Stream<String> items(Tag tag, int depth) {
		if (depth > DEEPEST) {
			return Stream.empty();
		}
		if (tag instanceof ListTag list) {
			return list.stream().flatMap(each -> items(each, depth + 1));
		}
		if (!(tag instanceof CompoundTag compound)) {
			return Stream.empty();
		}
		Stream<String> inside = compound.keySet().stream().flatMap(key -> items(compound.get(key), depth + 1));
		if (!compound.contains("id") || !compound.contains("count")) {
			return inside;
		}
		CompoundTag item = compound.copy();
		item.remove("Slot");
		return Stream.concat(Stream.of(item.toString()), inside);
	}
}
