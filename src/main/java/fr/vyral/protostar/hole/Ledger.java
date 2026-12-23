package fr.vyral.protostar.hole;

import com.mojang.serialization.Dynamic;
import fr.vyral.protostar.Protostar;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.zip.CRC32;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.VarInt;
import net.minecraft.network.VarLong;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Everything that a hole has swallowed, and what became of it. One file for each hole, that only ever grows: what is written
 * there is never touched again, so a computer that stops in the middle can only cut its last line.
 *
 * <p>A thing is written down <em>before</em> it leaves the world, and what will become of it before it comes back. If the writing
 * fails, nothing moves. Whoever uses this class must keep that order: the methods that return a refusal mean it.
 *
 * <p>Each thing has a number, given in order. It is waiting, then flung, when it is about to be put somewhere, then landed, when
 * that place has been saved with it. {@link Ledgers} sorts out what a crash leaves in between.
 *
 * <p>A record is: two marks, its length, its type, what it says, and a checksum. After a damaged one, the reading starts again at
 * the next one that holds. Only the numbers and the places in the file stay in memory.
 */
public final class Ledger implements AutoCloseable {
	private static final byte MARK_A = 'P';
	private static final byte MARK_B = '*';
	private static final int HEAD = 7;
	private static final int TAIL = 4;
	/** The size of a file that says nothing but the version of the game. */
	static final int NOTHING = HEAD + Integer.BYTES + TAIL;
	/** A single thing that is bigger than this is not a thing, it is a damaged file. */
	private static final int LONGEST = 64 << 20;
	private static final int READ_AT_ONCE = 1 << 20;
	/** Written with the name of a state: which number it has. */
	private static final String NUMBER = "protostar:number";
	/** No record of a state is shorter than this. */
	private static final int SHORTEST_STATE = 24;

	private static final byte SESSION = 1;
	private static final byte STATE = 2;
	private static final byte PLAIN = 3;
	private static final byte BLOCKS = 4;
	private static final byte ENTITY = 5;
	private static final byte FLUNG = 6;
	private static final byte LANDED = 7;
	private static final byte BACK = 8;
	private static final byte CANCELLED = 9;
	private static final byte CLOSED = 10;
	private static final byte NOTE = 11;

	/** One block, with what it holds if it holds something. */
	public record Cell(BlockPos pos, BlockState state, @Nullable CompoundTag content) {
	}

	/** Plain blocks of one chunk, that were eaten together. */
	static final class Batch {
		final long first;
		final int count;
		final long offset;
		final int version;
		final ChunkPos chunk;
		/** Whether the place they left was saved without them since. Before that, they must not appear anywhere else: after a crash they would be there twice. */
		boolean settled;
		/** When that saving was seen, or -1. */
		long savedSince = -1;

		private Batch(long first, int count, long offset, int version, ChunkPos chunk) {
			this.first = first;
			this.count = count;
			this.offset = offset;
			this.version = version;
			this.chunk = chunk;
		}

		long last() {
			return first + count - 1;
		}
	}

	/** Something that has a content: a block with what it holds, both halves of a door, a creature, an item. */
	static final class Thing {
		final long id;
		final long offset;
		final int version;
		final ChunkPos chunk;
		/** Of a creature or an item. Null for blocks. */
		final @Nullable UUID uuid;
		/** An item that was lying around, or a fish: it comes back in a barrel. */
		final boolean loose;
		/** The same as for a {@link Batch}. */
		boolean settled;
		long savedSince = -1;
		Step step = Step.WAITING;
		/** It cannot come back today: its block has left the game, or its line is damaged. The next start tries again. */
		boolean strange;

		private Thing(long id, long offset, int version, ChunkPos chunk, @Nullable UUID uuid, boolean loose) {
			this.id = id;
			this.offset = offset;
			this.version = version;
			this.chunk = chunk;
			this.uuid = uuid;
			this.loose = loose;
		}
	}

	enum Step {
		WAITING, FLUNG
	}

	/** Things that are being put somewhere. */
	static final class Flight {
		final long from;
		final long to;
		final BlockPos where;
		/** Since when the place is known to be saved, or -1. */
		long savedSince = -1;

		private Flight(long from, long to, BlockPos where) {
			this.from = from;
			this.to = to;
			this.where = where;
		}
	}

	private final Path file;
	private final FileChannel channel;
	private long end;
	private long nextId = 1;
	private int version = SharedConstants.WORLD_VERSION;
	private boolean clean = true;
	private boolean broken;
	/** Whether something was written that the disk itself may not have yet. */
	private volatile boolean unsent;

	private final Map<BlockState, Integer> statesOut = new HashMap<>();
	/** Null for a block that this game does not know any more. */
	private final List<@Nullable BlockState> statesIn = new ArrayList<>();
	private final TreeMap<Long, Batch> batches = new TreeMap<>();
	private final Ranges plainWaiting = new Ranges();
	/** Of the same kind as {@link Thing#strange}. */
	private final Ranges plainStrange = new Ranges();
	private final Map<Long, Thing> things = new LinkedHashMap<>();
	private final Map<UUID, Thing> creatures = new HashMap<>();
	private final List<Flight> flights = new ArrayList<>();
	private CompoundTag note = new CompoundTag();
	private @Nullable Batch lastRead;
	private List<Cell> lastCells = List.of();

	private Ledger(Path file, FileChannel channel) {
		this.file = file;
		this.channel = channel;
	}

	/** Opens a file, or starts a new one. When it cannot be read, it is left exactly as it is. */
	public static Ledger open(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
		Ledger ledger = new Ledger(file, channel);
		try {
			ledger.readAll();
			ByteBuf session = Unpooled.buffer();
			ledger.version = SharedConstants.WORLD_VERSION;
			session.writeInt(ledger.version);
			if (!ledger.append(SESSION, session)) {
				throw new IOException("Cannot write in " + file);
			}
			return ledger;
		} catch (IOException | RuntimeException wrong) {
			channel.close();
			throw wrong;
		}
	}

	// ---- Eating. Nothing may leave the world before these have answered with a number.

	/** @return the number of the first one, the others follow, or -1 when nothing could be written: then nothing may be taken */
	public long eatPlain(ChunkPos chunk, List<Cell> cells) {
		ByteBuf out = Unpooled.buffer(16 + cells.size() * 5);
		VarLong.write(out, nextId);
		out.writeLong(chunk.pack());
		VarInt.write(out, cells.size());
		for (Cell cell : cells) {
			int state = stateOut(cell.state);
			if (state < 0) {
				return -1;
			}
			out.writeByte((cell.pos.getX() & 15) << 4 | cell.pos.getZ() & 15);
			out.writeShort(cell.pos.getY());
			VarInt.write(out, state);
		}
		long offset = end + HEAD;
		if (cells.isEmpty() || !append(PLAIN, out)) {
			return -1;
		}
		return eaten(new Batch(nextId, cells.size(), offset, version, chunk));
	}

	/** One thing made of one block or more, such as a chest, or the two halves of a door. @return its number, or -1 */
	public long eatBlocks(List<Cell> cells) {
		ByteBuf out = Unpooled.buffer();
		VarLong.write(out, nextId);
		VarInt.write(out, cells.size());
		for (Cell cell : cells) {
			int state = stateOut(cell.state);
			if (state < 0) {
				return -1;
			}
			out.writeLong(cell.pos.asLong());
			VarInt.write(out, state);
			out.writeBoolean(cell.content != null);
			if (cell.content != null && !writeTag(out, cell.content)) {
				return -1;
			}
		}
		long offset = end + HEAD;
		if (!append(BLOCKS, out)) {
			return -1;
		}
		return eaten(new Thing(nextId, offset, version, ChunkPos.containing(cells.getFirst().pos), null, false));
	}

	/** A creature, an item, a boat, with all that it carries and all who ride it. @param loose whether it is only an item @return its number, or -1 */
	public long eatEntity(UUID uuid, BlockPos at, CompoundTag whole, boolean loose) {
		ByteBuf out = Unpooled.buffer();
		VarLong.write(out, nextId);
		out.writeLong(uuid.getMostSignificantBits());
		out.writeLong(uuid.getLeastSignificantBits());
		out.writeLong(ChunkPos.containing(at).pack());
		out.writeBoolean(loose);
		if (!writeTag(out, whole)) {
			return -1;
		}
		long offset = end + HEAD;
		if (!append(ENTITY, out)) {
			return -1;
		}
		return eaten(new Thing(nextId, offset, version, ChunkPos.containing(at), uuid, loose));
	}

	private long eaten(Batch batch) {
		batches.put(batch.first, batch);
		plainWaiting.add(batch.first, batch.last());
		nextId = Math.max(nextId, batch.last() + 1);
		return batch.first;
	}

	private long eaten(Thing thing) {
		things.put(thing.id, thing);
		if (thing.uuid != null) {
			creatures.put(thing.uuid, thing);
		}
		nextId = Math.max(nextId, thing.id + 1);
		return thing.id;
	}

	// ---- Giving back

	/** These are about to be put there. @return false when it could not be written: then nothing may be put anywhere */
	public boolean fling(long from, long to, BlockPos where) {
		ByteBuf out = range(from, to);
		out.writeLong(where.asLong());
		if (!append(FLUNG, out)) {
			return false;
		}
		flung(from, to, where);
		return true;
	}

	/** The world has been saved with them. If this cannot be written, they are only looked for again after a crash. */
	public void land(long from, long to) {
		append(LANDED, range(from, to));
		forget(from, to);
	}

	/** They never arrived: they wait again. */
	public void back(long from, long to) {
		if (append(BACK, range(from, to))) {
			waitAgain(from, to);
		}
	}

	/** They never left the world. */
	public void cancel(long from, long to) {
		append(CANCELLED, range(from, to));
		forget(from, to);
	}

	private static ByteBuf range(long from, long to) {
		ByteBuf out = Unpooled.buffer();
		VarLong.write(out, from);
		VarLong.write(out, to);
		return out;
	}

	private void flung(long from, long to, BlockPos where) {
		flights.add(new Flight(from, to, where));
		plainWaiting.remove(from, to);
		each(from, to, thing -> thing.step = Step.FLUNG);
	}

	private void waitAgain(long from, long to) {
		flights.removeIf(flight -> flight.from >= from && flight.to <= to);
		each(from, to, thing -> thing.step = Step.WAITING);
		Batch batch = batchOf(from);
		if (batch != null) {
			plainWaiting.add(from, to);
		}
	}

	private void forget(long from, long to) {
		flights.removeIf(flight -> flight.from >= from && flight.to <= to);
		plainWaiting.remove(from, to);
		each(from, to, thing -> {
			things.remove(thing.id);
			if (thing.uuid != null) {
				creatures.remove(thing.uuid, thing);
			}
		});
		for (Batch batch = batchOf(from); batch != null && batch.first <= to; batch = after(batch)) {
			Batch done = batch;
			long next = plainWaiting.next(batch.first);
			if ((next < 0 || next > batch.last()) && flights.stream().noneMatch(flight -> flight.from <= done.last() && flight.to >= done.first)) {
				batches.remove(batch.first);
			}
		}
	}

	private void each(long from, long to, java.util.function.Consumer<Thing> action) {
		for (long id = from; id <= to && !things.isEmpty(); id++) {
			// A range is either one thing, or a long row of plain blocks.
			if (batchOf(id) instanceof Batch batch) {
				id = batch.last();
			} else if (things.get(id) instanceof Thing thing) {
				action.accept(thing);
			}
		}
	}

	private @Nullable Batch batchOf(long id) {
		Map.Entry<Long, Batch> entry = batches.floorEntry(id);
		return entry != null && entry.getValue().last() >= id ? entry.getValue() : null;
	}

	private @Nullable Batch after(Batch batch) {
		Map.Entry<Long, Batch> entry = batches.higherEntry(batch.first);
		return entry == null ? null : entry.getValue();
	}

	// ---- What is in it

	/** Whether the world was closed properly after the last thing that was written, so that both agree. */
	public boolean isClean() {
		return clean;
	}

	public boolean isEmpty() {
		return things.isEmpty() && plainWaiting.isEmpty() && flights.isEmpty();
	}

	/** Everything that has not come back yet. */
	public long waiting() {
		return plainWaiting.size() + things.values().stream().filter(thing -> thing.step == Step.WAITING).count();
	}

	public long plainWaiting() {
		return plainWaiting.size();
	}

	/** Creatures and items if asked so, blocks with a content otherwise: the oldest first. */
	List<Thing> waitingThings(boolean entities) {
		return waiting(thing -> thing.uuid != null == entities);
	}

	List<Thing> waiting(Predicate<Thing> which) {
		return things.isEmpty() ? List.of() : things.values().stream().filter(thing -> thing.step == Step.WAITING && which.test(thing)).toList();
	}

	List<Flight> flights() {
		return List.copyOf(flights);
	}

	Collection<Batch> batches() {
		return List.copyOf(batches.values());
	}

	Collection<Thing> things() {
		return List.copyOf(things.values());
	}

	/** Null for plain blocks. */
	@Nullable Thing thing(long id) {
		return things.get(id);
	}

	@Nullable Thing creature(UUID uuid) {
		return creatures.get(uuid);
	}

	boolean isPlainWaiting(long id) {
		return plainWaiting.contains(id);
	}

	/** A row of plain blocks that wait and can come back, all of the same batch, from this number on. @return first and last, or null when there is none */
	public long @Nullable [] plainRow(long from, int most) {
		long first = plainWaiting.next(from);
		while (first >= 0 && plainStrange.contains(first)) {
			first = plainWaiting.next(plainStrange.runFrom(first) + 1);
		}
		Batch batch = first < 0 ? null : batchOf(first);
		if (batch == null) {
			return null;
		}
		long strange = plainStrange.next(first);
		long last = Math.min(Math.min(plainWaiting.runFrom(first), batch.last()), first + most - 1);
		return new long[] {first, strange < 0 ? last : Math.min(last, strange - 1)};
	}

	/** These plain blocks cannot come back today: they must not keep the others waiting. */
	void setAside(long from, long to) {
		plainStrange.add(from, to);
	}

	/** Whether something could come out right now, and does not. */
	boolean waitsForRoom() {
		return plainRow(0, 1) instanceof long[] row && isSettled(row[0]) || !waiting(thing -> thing.settled && !thing.strange).isEmpty();
	}

	/** Whether these blocks have left the world for good, on the disk too. */
	boolean isSettled(long id) {
		Batch batch = batchOf(id);
		return batch != null && batch.settled;
	}

	/** Free words of whoever uses it, written with the rest: where the hole was, how far it had gone. */
	public CompoundTag note() {
		return note.copy();
	}

	public boolean note(CompoundTag words) {
		ByteBuf out = Unpooled.buffer();
		if (!writeTag(out, words) || !append(NOTE, out)) {
			return false;
		}
		note = words.copy();
		return true;
	}

	/** Reads plain blocks again. A state is null when its block has left the game: it stays here until it comes back. */
	public List<Cell> plain(long from, long to) throws IOException {
		List<Cell> found = new ArrayList<>();
		for (long id = from; id <= to; ) {
			Batch batch = batchOf(id);
			if (batch == null) {
				throw new IOException("Number " + id + " is not a plain block of " + file);
			}
			if (batch != lastRead) {
				ByteBuf in = payload(batch.offset);
				lastCells = readPlain(in);
				lastRead = batch;
			}
			long last = Math.min(to, batch.last());
			found.addAll(lastCells.subList((int) (id - batch.first), (int) (last - batch.first) + 1));
			id = last + 1;
		}
		return found;
	}

	private List<Cell> readPlain(ByteBuf in) {
		VarLong.read(in);
		ChunkPos chunk = ChunkPos.unpack(in.readLong());
		int count = VarInt.read(in);
		List<Cell> cells = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			int side = in.readUnsignedByte();
			int y = in.readShort();
			cells.add(new Cell(chunk.getBlockAt(side >> 4, y, side & 15), stateIn(VarInt.read(in)), null));
		}
		return cells;
	}

	/** Reads a thing made of blocks again. */
	List<Cell> cells(Thing thing) throws IOException {
		ByteBuf in = payload(thing.offset);
		VarLong.read(in);
		int count = VarInt.read(in);
		List<Cell> cells = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			BlockPos pos = BlockPos.of(in.readLong());
			BlockState state = stateIn(VarInt.read(in));
			cells.add(new Cell(pos, state, in.readBoolean() ? fix(References.BLOCK_ENTITY, readTag(in), thing.version) : null));
		}
		return cells;
	}

	/** Reads a creature or an item again. */
	CompoundTag entity(Thing thing) throws IOException {
		ByteBuf in = payload(thing.offset);
		VarLong.read(in);
		in.skipBytes(25);
		return fix(References.ENTITY, readTag(in), thing.version);
	}

	/** What was written by an older version of the game goes through the same changes as a chunk of that time. */
	private static CompoundTag fix(com.mojang.datafixers.DSL.TypeReference type, CompoundTag tag, int from) {
		Tag fixed = from >= SharedConstants.WORLD_VERSION ? tag : DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, (Tag) tag), from, SharedConstants.WORLD_VERSION).getValue();
		return fixed instanceof CompoundTag compound ? compound : tag;
	}

	// ---- States of blocks, written once each

	private int stateOut(BlockState state) {
		Integer known = statesOut.get(state);
		if (known != null) {
			return known;
		}
		ByteBuf out = Unpooled.buffer();
		CompoundTag name = NbtUtils.writeBlockState(state);
		name.putInt(NUMBER, statesIn.size());
		if (!writeTag(out, name) || !append(STATE, out)) {
			return -1;
		}
		statesIn.add(state);
		statesOut.put(state, statesIn.size() - 1);
		return statesIn.size() - 1;
	}

	private @Nullable BlockState stateIn(int index) {
		return index < statesIn.size() ? statesIn.get(index) : null;
	}

	private static @Nullable BlockState readState(CompoundTag tag) {
		BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, tag);
		return state.isAir() && !tag.equals(NbtUtils.writeBlockState(state)) ? null : state;
	}

	private static boolean writeTag(ByteBuf out, CompoundTag tag) {
		try (ByteBufOutputStream stream = new ByteBufOutputStream(out)) {
			NbtIo.write(tag, stream);
			return true;
		} catch (IOException | RuntimeException wrong) {
			Protostar.LOGGER.error("Something could not be written down, so it stays where it is", wrong);
			return false;
		}
	}

	private static CompoundTag readTag(ByteBuf in) throws IOException {
		try (ByteBufInputStream stream = new ByteBufInputStream(in)) {
			return NbtIo.read(stream, NbtAccounter.unlimitedHeap());
		}
	}

	// ---- The file

	private static int checksum(byte type, ByteBuf payload) {
		CRC32 sum = new CRC32();
		sum.update(type);
		sum.update(payload.nioBuffer());
		return (int) sum.getValue();
	}

	/** Whether the last thing that was handed to the system went through. When it did not, the next one will not either. */
	boolean works() {
		return !broken;
	}

	/** Hands a record to the system, whole or not at all: what a failure leaves behind is written over by the next one. */
	private boolean append(byte type, ByteBuf payload) {
		if (payload.readableBytes() > LONGEST) {
			Protostar.LOGGER.error("Something is too big for the ledger {}, so it stays where it is: {} bytes", file, payload.readableBytes());
			return false;
		}
		ByteBuffer record = ByteBuffer.allocate(HEAD + payload.readableBytes() + TAIL);
		record.put(MARK_A).put(MARK_B).putInt(payload.readableBytes()).put(type).put(payload.nioBuffer()).putInt(checksum(type, payload)).flip();
		int size = record.remaining();
		try {
			long at = end;
			while (record.hasRemaining()) {
				at += channel.write(record, at);
			}
			end += size;
			broken = false;
			unsent = true;
			return true;
		} catch (IOException wrong) {
			broken = true;
			Protostar.LOGGER.error("The ledger {} cannot be written: nothing goes in or out until it can", file, wrong);
			return false;
		}
	}

	private ByteBuffer read(long at, int length) throws IOException {
		ByteBuffer bytes = ByteBuffer.allocate(length);
		while (bytes.hasRemaining()) {
			int read = channel.read(bytes, at + bytes.position());
			if (read < 0) {
				throw new IOException("The ledger " + file + " stops before " + (at + length));
			}
		}
		return bytes.flip();
	}

	/** What a record says, checked again. @param offset where it starts to say it */
	private ByteBuf payload(long offset) throws IOException {
		ByteBuffer head = read(offset - HEAD, HEAD);
		int length = head.getInt(2);
		ByteBuffer rest = read(offset, length + TAIL);
		ByteBuf payload = Unpooled.wrappedBuffer(rest.array(), 0, length);
		if (checksum(head.get(6), payload) != rest.getInt(length)) {
			throw new IOException("A record of " + file + " was damaged at " + offset);
		}
		return payload;
	}

	private void readAll() throws IOException {
		long size = channel.size();
		long at = 0;
		long good = 0;
		long lost = 0;
		boolean damaged = false;
		ByteBuffer window = ByteBuffer.allocate(0);
		long windowAt = 0;
		while (at + HEAD + TAIL <= size) {
			int length = -1;
			for (int wanted = HEAD; ; wanted = HEAD + length + TAIL) {
				if (at < windowAt || at + wanted > windowAt + window.limit()) {
					window = read(at, (int) Math.min(size - at, Math.max(wanted, READ_AT_ONCE)));
					windowAt = at;
				}
				int here = (int) (at - windowAt);
				if (length >= 0) {
					break;
				}
				length = window.get(here) == MARK_A && window.get(here + 1) == MARK_B ? window.getInt(here + 2) : -1;
				if (length < 0 || length > LONGEST || at + HEAD + length + TAIL > size) {
					length = -1;
					break;
				}
			}
			int here = (int) (at - windowAt);
			if (length >= 0) {
				byte type = window.get(here + 6);
				ByteBuf payload = Unpooled.wrappedBuffer(window.array(), here + HEAD, length);
				if (checksum(type, payload) == window.getInt(here + HEAD + length)) {
					try {
						replay(type, payload, at + HEAD);
					} catch (IOException | RuntimeException wrong) {
						Protostar.LOGGER.error("A record of {} makes no sense at {}: it is skipped", file, at, wrong);
					}
					at += HEAD + length + TAIL;
					good = at;
					continue;
				}
			}
			damaged = true;
			lost++;
			at++;
		}
		for (long state = 0; state < lost; state += SHORTEST_STATE) {
			// The last names may be among what is lost: their numbers must not be given again.
			statesIn.add(null);
		}
		end = good;
		if (good < size) {
			Protostar.LOGGER.warn("The last {} bytes of {} were cut by a crash: they are ignored", size - good, file);
			channel.truncate(good);
		} else if (damaged) {
			Protostar.LOGGER.error("A part of {} is damaged. Everything else in it was read", file);
		}
	}

	private void replay(byte type, ByteBuf in, long offset) throws IOException {
		clean = type == CLOSED;
		switch (type) {
			case SESSION -> version = in.readInt();
			case STATE -> {
				CompoundTag name = readTag(in);
				int number = name.getIntOr(NUMBER, statesIn.size());
				name.remove(NUMBER);
				while (statesIn.size() < number) {
					// The line of that one is damaged: its blocks wait, and no other state may take its number.
					statesIn.add(null);
				}
				BlockState state = readState(fix(References.BLOCK_STATE, name, version));
				statesIn.add(state);
				if (state != null) {
					statesOut.putIfAbsent(state, statesIn.size() - 1);
				}
			}
			case PLAIN -> {
				long first = VarLong.read(in);
				ChunkPos chunk = ChunkPos.unpack(in.readLong());
				eaten(new Batch(first, VarInt.read(in), offset, version, chunk));
			}
			case BLOCKS -> {
				long id = VarLong.read(in);
				VarInt.read(in);
				eaten(new Thing(id, offset, version, ChunkPos.containing(BlockPos.of(in.readLong())), null, false));
			}
			case ENTITY -> {
				long id = VarLong.read(in);
				UUID uuid = new UUID(in.readLong(), in.readLong());
				eaten(new Thing(id, offset, version, ChunkPos.unpack(in.readLong()), uuid, in.readBoolean()));
			}
			case FLUNG -> flung(VarLong.read(in), VarLong.read(in), BlockPos.of(in.readLong()));
			case LANDED, CANCELLED -> forget(VarLong.read(in), VarLong.read(in));
			case BACK -> waitAgain(VarLong.read(in), VarLong.read(in));
			case CLOSED -> {
				// The whole world was saved after this: what was taken is gone, and what was put somewhere is there.
				for (Flight flight : List.copyOf(flights)) {
					forget(flight.from, flight.to);
				}
				batches.values().forEach(batch -> batch.settled = true);
				things.values().forEach(thing -> thing.settled = true);
			}
			case NOTE -> note = readTag(in);
			default -> throw new IOException("Unknown type " + type);
		}
	}

	boolean isUnsent() {
		return unsent;
	}

	/** Makes sure that the disk itself has everything. It may take a while: never on the thread of the server. */
	void force() {
		unsent = false;
		try {
			if (channel.isOpen()) {
				channel.force(false);
			}
		} catch (IOException wrong) {
			Protostar.LOGGER.warn("The ledger {} could not be sent to the disk", file, wrong);
		}
	}

	/** Only once the world has been saved for the last time. */
	@Override
	public void close() throws IOException {
		if (channel.isOpen()) {
			append(CLOSED, Unpooled.EMPTY_BUFFER);
			force();
			channel.close();
		}
	}

	/** What a crash does. For the tests, and for a file that is thrown away. */
	void abandon() throws IOException {
		channel.close();
	}

	/** Nothing is left in it, and nothing will come. */
	void delete() throws IOException {
		if (!isEmpty()) {
			throw new IllegalStateException(file + " still holds something");
		}
		channel.close();
		Files.deleteIfExists(file);
	}

	public Path file() {
		return file;
	}
}
