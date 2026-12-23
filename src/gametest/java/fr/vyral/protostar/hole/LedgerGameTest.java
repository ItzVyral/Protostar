package fr.vyral.protostar.hole;

import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.aphelia.Aphelion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Nothing that a hole swallows may ever be lost: not in its file, not between two chunks, not when the computer stops at the worst moment. */
public class LedgerGameTest {
	private static final UUID HOLE = UUID.nameUUIDFromBytes(new byte[] {1, 2, 3});

	/** A file of its own for each test. */
	private static Path file(GameTestHelper helper, String name) {
		try {
			Path file = helper.getLevel().getServer().getServerDirectory().resolve("ledger-tests").resolve(name + ".log");
			Files.createDirectories(file.getParent());
			Files.deleteIfExists(file);
			return file;
		} catch (IOException wrong) {
			throw new AssertionError(wrong);
		}
	}

	private interface Attempt {
		void run() throws IOException;
	}

	private static void attempt(Attempt attempt) {
		try {
			attempt.run();
		} catch (IOException wrong) {
			throw new AssertionError(wrong);
		}
	}

	// ---- The numbers

	@GameTest
	public void rangesCountLikeASet(GameTestHelper helper) {
		Random random = new Random(7);
		Ranges ranges = new Ranges();
		TreeSet<Long> set = new TreeSet<>();
		for (int step = 0; step < 4_000; step++) {
			long from = random.nextInt(300);
			long to = from + random.nextInt(random.nextInt(40) + 1);
			boolean adds = random.nextBoolean();
			if (adds) {
				ranges.add(from, to);
			} else {
				ranges.remove(from, to);
			}
			for (long number = from; number <= to; number++) {
				if (adds) {
					set.add(number);
				} else {
					set.remove(number);
				}
			}
			long asked = random.nextInt(340);
			Long next = set.ceiling(asked);
			helper.assertTrue(ranges.size() == set.size() && ranges.contains(asked) == set.contains(asked) && ranges.next(asked) == (next == null ? -1 : next), "the ranges went wrong at step " + step);
			if (next != null) {
				long run = next;
				while (set.contains(run + 1)) {
					run++;
				}
				helper.assertTrue(ranges.runFrom(next) == run, "the run from " + next + " should end at " + run);
			}
		}
		helper.assertTrue(Ranges.of(ranges.ends()).ends().equals(ranges.ends()), "written and read again, the ranges changed");
		helper.succeed();
	}

	// ---- The file

	private static List<Ledger.Cell> stones(ChunkPos chunk, int y, int count) {
		BlockState[] states = {Blocks.STONE.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState(), Blocks.DIAMOND_BLOCK.defaultBlockState()};
		List<Ledger.Cell> cells = new ArrayList<>();
		for (int index = 0; index < count; index++) {
			cells.add(new Ledger.Cell(chunk.getBlockAt(index & 15, y + (index >> 8), index >> 4 & 15), states[index % 3], null));
		}
		return cells;
	}

	@GameTest
	public void aCutLineIsIgnoredAndTheRestIsThere(GameTestHelper helper) {
		attempt(() -> {
			Path file = file(helper, "cut");
			Ledger ledger = Ledger.open(file);
			ChunkPos chunk = new ChunkPos(-3, 7);
			long first = ledger.eatPlain(chunk, stones(chunk, -20, 700));
			long whole = Files.size(file);
			long second = ledger.eatPlain(chunk, stones(chunk, 40, 300));
			helper.assertTrue(first == 1 && second == 701, "the numbers should follow: " + first + ", " + second);
			ledger.abandon();
			byte[] all = Files.readAllBytes(file);
			// Wherever the last line is cut, the first is read and the file goes on.
			for (long length : new long[] {whole, whole + 1, whole + 5, whole + 9, whole + 400, all.length - 1}) {
				Files.write(file, java.util.Arrays.copyOf(all, (int) length));
				Ledger again = Ledger.open(file);
				helper.assertTrue(!again.isClean() && again.waiting() == 700, "cut at " + length + ", the file should still hold 700 blocks, not " + again.waiting());
				helper.assertTrue(again.plain(1, 700).equals(stones(chunk, -20, 700)), "cut at " + length + ", the blocks changed");
				helper.assertTrue(again.eatPlain(chunk, stones(chunk, 90, 10)) == 701, "the file should go on after a cut");
				again.close();
				Ledger last = Ledger.open(file);
				helper.assertTrue(last.isClean() && last.waiting() == 710 && last.plain(701, 710).equals(stones(chunk, 90, 10)), "what was written after the cut must be there");
				last.abandon();
			}
			Files.delete(file);
		});
		helper.succeed();
	}

	@GameTest
	public void aDamagedLineOnlyLosesItself(GameTestHelper helper) {
		attempt(() -> {
			Path file = file(helper, "damaged");
			Ledger ledger = Ledger.open(file);
			ChunkPos chunk = new ChunkPos(2, 2);
			ledger.eatPlain(chunk, stones(chunk, 0, 256));
			long from = Files.size(file);
			ledger.eatPlain(chunk, stones(chunk, 10, 256));
			long to = Files.size(file);
			ledger.eatPlain(chunk, stones(chunk, 20, 256));
			ledger.close();
			byte[] all = Files.readAllBytes(file);
			all[(int) (from + to) / 2] ^= 0x55;
			Files.write(file, all);
			Ledger again = Ledger.open(file);
			helper.assertTrue(again.waiting() == 512 && again.plain(513, 768).equals(stones(chunk, 20, 256)), "the lines around the damaged one must be read: " + again.waiting());
			helper.assertTrue(again.eatPlain(chunk, stones(chunk, 30, 1)) == 769, "a number must never be given twice");
			again.abandon();
			Files.delete(file);
		});
		helper.succeed();
	}

	@GameTest
	public void whatCannotBeWrittenIsNotTaken(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		attempt(() -> {
			Path file = file(helper, "closed");
			Ledger ledger = Ledger.open(file);
			arena.set(arena.middle, Blocks.CHEST.defaultBlockState());
			((Container) arena.level.getBlockEntity(arena.middle)).setItem(3, new ItemStack(Items.DIAMOND, 5));
			arena.set(arena.middle.above(2), Blocks.GOLD_BLOCK.defaultBlockState());
			Entity cow = EntityTypes.COW.spawn(arena.level, arena.middle.offset(3, 0, 3), EntitySpawnReason.COMMAND);
			List<String> before = arena.inventory();
			// As a full disk would do.
			ledger.abandon();
			boolean took = Swallow.whole(arena.level, ledger, HOLE, arena.middle, Block.UPDATE_CLIENTS)
					| Swallow.plain(arena.level, ledger, HOLE, arena.level.getChunkAt(arena.middle), List.of(arena.middle.above(2)), Block.UPDATE_CLIENTS) | Swallow.entity(arena.level, ledger, HOLE, cow);
			helper.assertTrue(!took && before.equals(arena.inventory()), "nothing may leave the world when it cannot be written: " + arena.inventory());
			Files.delete(file);
		});
		arena.close();
		helper.succeed();
	}

	/** The biggest hole: 700,000 blocks. It must open quickly, and stay small in memory and on the disk. */
	@GameTest(maxTicks = 400)
	public void sevenHundredThousandBlocksFit(GameTestHelper helper) {
		attempt(() -> {
			Path file = file(helper, "huge");
			Ledger ledger = Ledger.open(file);
			long start = System.nanoTime();
			long worst = 0;
			int batches = 700_000 / 1_024;
			for (int batch = 0; batch < batches; batch++) {
				ChunkPos chunk = new ChunkPos(batch % 13, batch / 13 % 13);
				List<Ledger.Cell> cells = stones(chunk, batch % 60, 1_024);
				long from = System.nanoTime();
				helper.assertTrue(ledger.eatPlain(chunk, cells) > 0, "the ledger refused a batch");
				worst = Math.max(worst, System.nanoTime() - from);
			}
			long wrote = System.nanoTime() - start;
			ledger.abandon();
			start = System.nanoTime();
			Ledger again = Ledger.open(file);
			long read = System.nanoTime() - start;
			fr.vyral.protostar.Protostar.LOGGER.info("Benchmark: a ledger of {} blocks, {} KB, written in {} ms ({} ms for the longest batch), opened in {} ms", batches * 1_024, Files.size(file) / 1_024, wrote / 1_000_000,
					String.format(java.util.Locale.ROOT, "%.2f", worst / 1.0E6), read / 1_000_000);
			helper.assertTrue(again.waiting() == batches * 1_024L && Files.size(file) < 8 << 20, "the ledger should hold everything in 8 MB: " + again.waiting() + " in " + Files.size(file));
			helper.assertTrue(read < 5_000_000_000L, "it must open in less than five seconds");
			again.abandon();
			Files.delete(file);
		});
		helper.succeed();
	}

	// ---- The world

	/** A bit of everything that a player may care about, across four chunks. */
	private static void village(HoleArena arena) {
		ServerLevel level = arena.level;
		BlockPos at = arena.middle;
		for (int x = -9; x <= 9; x++) {
			for (int z = -9; z <= 9; z++) {
				arena.set(at.offset(x, -1, z), ((x + z) % 3 == 0 ? Blocks.STONE_BRICKS : Blocks.OAK_PLANKS).defaultBlockState());
			}
		}
		// A double chest whose halves are in two chunks.
		arena.set(at.offset(-1, 0, -6), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.CHEST_TYPE, ChestType.RIGHT));
		arena.set(at.offset(0, 0, -6), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.CHEST_TYPE, ChestType.LEFT));
		((Container) level.getBlockEntity(at.offset(-1, 0, -6))).setItem(0, new ItemStack(Items.DIAMOND, 17));
		ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
		sword.set(DataComponents.CUSTOM_NAME, Component.literal("Gertrude"));
		((Container) level.getBlockEntity(at.offset(0, 0, -6))).setItem(26, sword);
		// A bed and a door, on the line between two chunks for the bed.
		arena.set(at.offset(-1, 0, 2), Blocks.BED.red().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
		arena.set(at.offset(0, 0, 2), Blocks.BED.red().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
		arena.set(at.offset(4, 0, 4), Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
		arena.set(at.offset(4, 1, 4), Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		// Machines of the mod, and a furnace at work.
		for (Block block : new Block[] {ModBlocks.BATTERY, ModBlocks.ROLLER_MILL, ModBlocks.STAR_ANCHOR}) {
			arena.set(at.offset(-8 + 2 * List.of(ModBlocks.BATTERY, ModBlocks.ROLLER_MILL, ModBlocks.STAR_ANCHOR).indexOf(block), 0, 7), block.defaultBlockState());
		}
		((Container) level.getBlockEntity(at.offset(-6, 0, 7))).setItem(0, new ItemStack(Items.RAW_IRON, 33));
		arena.set(at.offset(7, 0, -7), Blocks.FURNACE.defaultBlockState());
		((Container) level.getBlockEntity(at.offset(7, 0, -7))).setItem(1, new ItemStack(Items.COAL, 9));
		// Creatures: a pet with a name, a trader, somebody in a boat, a chest on wheels, armour on its stand, a picture on a wall.
		LivingEntity wolf = (LivingEntity) spawn(arena, EntityTypes.WOLF, -4, 3);
		wolf.setCustomName(Component.literal("Médor"));
		wolf.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.WOLF_ARMOR));
		spawn(arena, EntityTypes.VILLAGER, 5, -3);
		Entity boat = spawn(arena, EntityTypes.OAK_BOAT, 6, 6);
		spawn(arena, EntityTypes.CHICKEN, 6, 6).startRiding(boat, true, false);
		Entity cart = spawn(arena, EntityTypes.CHEST_MINECART, -6, -6);
		((Container) cart).setItem(4, new ItemStack(Items.EMERALD, 40));
		LivingEntity stand = (LivingEntity) spawn(arena, EntityTypes.ARMOR_STAND, 2, 7);
		stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
		ItemEntity item = new ItemEntity(level, at.getX() - 2.5, at.getY() + 0.2, at.getZ() + 5.5, new ItemStack(Items.NETHER_STAR, 3), 0, 0, 0);
		level.addFreshEntity(item);
	}

	private static Entity spawn(HoleArena arena, EntityType<?> type, int x, int z) {
		Entity entity = type.spawn(arena.level, arena.middle.offset(x, 0, z), EntitySpawnReason.COMMAND);
		if (entity instanceof net.minecraft.world.entity.Mob mob) {
			mob.setNoAi(true);
			mob.setPersistenceRequired();
		}
		return entity;
	}

	/** Eats everything in some of the four chunks: creatures first, then blocks with a content, then the rest. */
	private static void eat(HoleArena arena, Ledger ledger, List<LevelChunk> chunks) {
		for (LevelChunk chunk : chunks) {
			for (Entity entity : arena.entities(chunk)) {
				if (!Swallow.entity(arena.level, ledger, HOLE, entity)) {
					throw new AssertionError("refused: " + entity);
				}
			}
			List<BlockPos> plain = new ArrayList<>();
			for (BlockPos pos : arena.places()) {
				BlockState state = arena.level.getBlockState(pos);
				if (state.isAir() || !ChunkPos.containing(pos).equals(chunk.getPos())) {
					continue;
				}
				if (Swallow.isPlain(state)) {
					plain.add(pos.immutable());
				} else if (!Swallow.whole(arena.level, ledger, HOLE, pos.immutable(), Block.UPDATE_CLIENTS)) {
					throw new AssertionError("refused: " + state);
				}
			}
			if (!plain.isEmpty() && !Swallow.plain(arena.level, ledger, HOLE, chunk, plain, Block.UPDATE_CLIENTS)) {
				throw new AssertionError("refused the ground");
			}
		}
	}

	/** Gives everything back, in rows, wherever there is room. Loose items stay loose here, to be counted. */
	private static void giveBack(HoleArena arena, Ledger ledger, int most) {
		int given = 0;
		int slot = 0;
		for (boolean entities : new boolean[] {false, true}) {
			for (Ledger.Thing thing : ledger.waitingThings(entities)) {
				if (given++ >= most) {
					return;
				}
				BlockPos at = arena.middle.offset(-10 + slot % 7 * 3, 4, -10 + slot / 7 * 3);
				slot++;
				boolean done = entities ? GiveBack.entity(arena.level, ledger, thing, Vec3.atBottomCenterOf(at), Vec3.ZERO) != null : GiveBack.whole(arena.level, ledger, HOLE, thing, at);
				if (!done) {
					throw new AssertionError("the number " + thing.id + " found no place");
				}
			}
		}
		List<BlockPos> free = new ArrayList<>();
		for (LevelChunk chunk : arena.chunks()) {
			free.clear();
			for (BlockPos pos : arena.places()) {
				if (pos.getY() < arena.middle.getY() + 3 && ChunkPos.containing(pos).equals(chunk.getPos()) && arena.level.getBlockState(pos).isAir()) {
					free.add(pos.immutable());
				}
			}
			for (int used = 0; used < free.size(); ) {
				long[] row = ledger.plainRow(0, free.size() - used);
				if (row == null || given >= most) {
					break;
				}
				int count = (int) (row[1] - row[0] + 1);
				if (!GiveBack.plain(arena.level, ledger, HOLE, row[0], free.subList(used, used + count), Block.UPDATE_CLIENTS)) {
					throw new AssertionError("the row at " + row[0] + " found no place");
				}
				used += count;
				given += count;
			}
		}
	}

	private static Ledger reopen(Path file, byte[] disk, HoleArena arena) throws IOException {
		return reopen(file, disk, arena, arena);
	}

	private static Ledger reopen(Path file, byte[] disk, HoleArena from, HoleArena to) throws IOException {
		Files.write(file, disk);
		Ledger ledger = Ledger.open(file);
		Recovery recovery = new Recovery(ledger, HOLE, from.level, to.level);
		for (int tick = 0; !recovery.tick(); tick++) {
			if (tick > 200) {
				throw new AssertionError("the recovery never ends");
			}
		}
		return ledger;
	}

	private static String describe(HoleArena arena, Ledger ledger) throws IOException {
		StringBuilder words = new StringBuilder();
		for (Ledger.Thing thing : ledger.things()) {
			words.append(thing.uuid == null ? ledger.cells(thing) + " " : Recovery.treasure(ledger.entity(thing)) + (arena.level.getEntity(thing.uuid) instanceof Entity there ? " but " + Recovery.treasure(Swallow.save(arena.level, there)) : " nowhere "));
		}
		return words + "" + ledger.plainWaiting() + " plain";
	}

	private static List<String> missing(List<String> wanted, List<String> found) {
		List<String> left = new ArrayList<>(wanted);
		found.forEach(left::remove);
		return left;
	}

	/** In a test, everything happens between two ticks: the disk is the one that the test pretends. */
	private static void inArena(GameTestHelper helper, String name, java.util.function.BiConsumer<HoleArena, Path> test) {
		inArena(helper, name, () -> true, test);
	}

	private static void inArena(GameTestHelper helper, String name, java.util.function.BooleanSupplier ready, java.util.function.BiConsumer<HoleArena, Path> test) {
		HoleArena arena = new HoleArena(helper.getLevel());
		RuntimeException[] wrong = new RuntimeException[1];
		helper.succeedWhen(() -> {
			helper.assertTrue(ready.getAsBoolean() & arena.ready(), "the creatures of the arena are not awake yet");
			if (wrong[0] != null) {
				// Once is enough: the arena is not what it was any more.
				throw wrong[0];
			}
			Path file = file(helper, name);
			// The world of the tests is kept from one run to the next: creatures of the last one may have woken up.
			arena.wipe();
			try {
				test.accept(arena, file);
			} catch (RuntimeException | AssertionError failure) {
				wrong[0] = failure instanceof RuntimeException exception ? exception : new IllegalStateException(failure);
				fr.vyral.protostar.Protostar.LOGGER.error("The test {} failed", name, failure);
				throw wrong[0];
			}
			arena.close();
			attempt(() -> Files.deleteIfExists(file));
		});
	}

	@GameTest(maxTicks = 200)
	public void aVillageGoesInAndComesOutTheSame(GameTestHelper helper) {
		inArena(helper, "village", (arena, file) -> attempt(() -> {
			village(arena);
			List<String> before = arena.inventory();
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			helper.assertTrue(arena.inventory().isEmpty(), "everything should have gone: " + arena.inventory());
			ledger.close();
			Ledger again = Ledger.open(file);
			helper.assertTrue(again.isClean(), "a file that was closed is clean");
			giveBack(arena, again, Integer.MAX_VALUE);
			List<String> after = arena.inventory();
			helper.assertTrue(again.waiting() == 0 && after.equals(before), "missing " + missing(before, after) + ", too much " + missing(after, before));
			// Closed properly, everything has landed.
			again.close();
			Ledger last = Ledger.open(file);
			helper.assertTrue(last.isEmpty(), "nothing should be left in the ledger");
			last.abandon();
		}));
	}

	/**
	 * The computer stops during a meal. Each chunk was saved before it or after it, in every combination, and the file of the ledger
	 * is always whole. Nothing may be missing, and nothing may be there twice.
	 */
	@GameTest(maxTicks = 200)
	public void aCrashWhileEatingLosesNothing(GameTestHelper helper) {
		inArena(helper, "eating", (arena, file) -> attempt(() -> {
			village(arena);
			List<String> before = arena.inventory();
			List<HoleArena.Saved> old = arena.saveAll();
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			List<HoleArena.Saved> young = arena.saveAll();
			ledger.abandon();
			byte[] disk = Files.readAllBytes(file);
			for (int which = 0; which < 16; which++) {
				List<HoleArena.Saved> mixed = new ArrayList<>();
				for (int chunk = 0; chunk < 4; chunk++) {
					mixed.add((which >> chunk & 1) == 0 ? old.get(chunk) : young.get(chunk));
				}
				arena.crash(mixed);
				reopen(file, disk, arena).abandon();
				// And once more, before anything could be saved.
				arena.crash(mixed);
				Ledger again = reopen(file, Files.readAllBytes(file), arena);
				giveBack(arena, again, Integer.MAX_VALUE);
				List<String> after = arena.inventory();
				helper.assertTrue(again.waiting() == 0 && missing(before, after).isEmpty(), "saved as " + which + ", missing " + missing(before, after));
				helper.assertTrue(missing(after, before).isEmpty(), "saved as " + which + ", there twice: " + missing(after, before));
				again.abandon();
			}
		}));
	}

	/** The line was written, and the computer stopped before anything left the world: at every line of the file, and in the middle of it. */
	@GameTest(maxTicks = 200)
	public void aCrashBetweenTheLineAndTheWorldLosesNothing(GameTestHelper helper) {
		inArena(helper, "between", (arena, file) -> attempt(() -> {
			village(arena);
			List<String> before = arena.inventory();
			List<HoleArena.Saved> old = arena.saveAll();
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			ledger.abandon();
			byte[] all = Files.readAllBytes(file);
			Random random = new Random(11);
			for (int turn = 0; turn < 12; turn++) {
				byte[] disk = java.util.Arrays.copyOf(all, turn == 0 ? all.length : random.nextInt(all.length));
				arena.crash(old);
				Ledger again = reopen(file, disk, arena);
				helper.assertTrue(again.waiting() == 0, "cut at " + disk.length + ", nothing had left, but these wait: " + describe(arena, again));
				helper.assertTrue(arena.inventory().equals(before), "cut at " + disk.length + ", the village changed: " + missing(before, arena.inventory()));
				again.abandon();
			}
		}));
	}

	/** The same while things come back: flung but never put, put but not saved, saved but not written down as landed. */
	@GameTest(maxTicks = 200)
	public void aCrashWhileGivingBackLosesNothing(GameTestHelper helper) {
		inArena(helper, "giving", (arena, file) -> attempt(() -> {
			village(arena);
			List<String> before = arena.inventory();
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			ledger.close();
			ledger = Ledger.open(file);
			List<HoleArena.Saved> old = arena.saveAll();
			giveBack(arena, ledger, 14);
			List<HoleArena.Saved> young = arena.saveAll();
			ledger.abandon();
			byte[] disk = Files.readAllBytes(file);
			for (int which = 0; which < 16; which++) {
				List<HoleArena.Saved> mixed = new ArrayList<>();
				for (int chunk = 0; chunk < 4; chunk++) {
					mixed.add((which >> chunk & 1) == 0 ? old.get(chunk) : young.get(chunk));
				}
				arena.crash(mixed);
				Ledger again = reopen(file, disk, arena);
				helper.assertTrue(again.flights().isEmpty(), "after a check, nothing is in the air");
				// The rest comes next to what is already there.
				long left = again.waiting();
				List<String> there = arena.inventory();
				arena.wipe();
				giveBack(arena, again, Integer.MAX_VALUE);
				List<String> after = new ArrayList<>(there);
				after.addAll(arena.inventory());
				Collections.sort(after);
				helper.assertTrue(after.equals(before), "saved as " + which + " with " + left + " left, missing " + missing(before, after) + ", twice " + missing(after, before));
				again.abandon();
			}
		}));
	}

	/**
	 * A hole in one world, its white hole in another: they are never saved at the same time. Sixteen crashes while eating, sixteen while giving
	 * back, with any part of any of the two worlds saved: everything is there once, here, there or in the ledger. And if the order of the saves
	 * was broken all the same, things may be there twice, but never zero times.
	 */
	@GameTest(maxTicks = 400)
	public void aCrashBetweenTwoWorldsLosesNothing(GameTestHelper helper) {
		ServerLevel aphelion = Aphelion.level(helper.getLevel().getServer());
		helper.assertTrue(aphelion != null, "Aphélie is missing from this world");
		HoleArena there = new HoleArena(aphelion);
		boolean[] awake = new boolean[1];
		inArena(helper, "worlds", () -> awake[0] |= there.ready(), (arena, file) -> attempt(() -> {
			there.wipe();
			village(arena);
			List<String> before = arena.inventory();
			List<HoleArena.Saved> full = arena.saveAll();
			List<HoleArena.Saved> nothing = there.saveAll();
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			List<HoleArena.Saved> empty = arena.saveAll();
			ledger.force();
			byte[] eaten = Files.readAllBytes(file);
			giveBack(there, ledger, 14);
			List<HoleArena.Saved> given = there.saveAll();
			ledger.abandon();
			byte[] disk = Files.readAllBytes(file);
			for (int which = 0; which < 48; which++) {
				boolean eating = which < 16;
				boolean wrongOrder = which >= 32;
				arena.crash(eating || wrongOrder ? mixed(full, empty, which & 15) : empty);
				there.crash(eating ? nothing : wrongOrder ? given : mixed(nothing, given, which & 15));
				Ledger again = reopen(file, eating ? eaten : disk, arena, there);
				helper.assertTrue(again.flights().isEmpty(), "after a check, nothing is in the air");
				List<String> after = new ArrayList<>(arena.inventory());
				after.addAll(there.inventory());
				there.wipe();
				giveBack(there, again, Integer.MAX_VALUE);
				after.addAll(there.inventory());
				Collections.sort(after);
				helper.assertTrue(missing(before, after).isEmpty() && (wrongOrder || after.equals(before)), "crash " + which + ", missing " + missing(before, after) + ", twice " + missing(after, before));
				again.abandon();
			}
			there.close();
		}));
	}

	private static List<HoleArena.Saved> mixed(List<HoleArena.Saved> old, List<HoleArena.Saved> young, int which) {
		List<HoleArena.Saved> mixed = new ArrayList<>();
		for (int chunk = 0; chunk < 4; chunk++) {
			mixed.add((which >> chunk & 1) == 0 ? old.get(chunk) : young.get(chunk));
		}
		return mixed;
	}

	/** Something else stands there after the crash, or the same with another content: both are kept. */
	@GameTest(maxTicks = 200)
	public void whatIsNotTheSameIsKeptTwice(GameTestHelper helper) {
		inArena(helper, "other", (arena, file) -> attempt(() -> {
			arena.set(arena.middle, Blocks.CHEST.defaultBlockState());
			Container chest = (Container) arena.level.getBlockEntity(arena.middle);
			chest.setItem(0, new ItemStack(Items.DIAMOND, 1));
			arena.set(arena.middle.above(), Blocks.DIRT.defaultBlockState());
			// Saved now. Then the player fills the chest, and changes the dirt for gold.
			List<HoleArena.Saved> old = arena.saveAll();
			chest.setItem(0, new ItemStack(Items.DIAMOND, 64));
			arena.set(arena.middle.above(), Blocks.GOLD_BLOCK.defaultBlockState());
			Ledger ledger = Ledger.open(file);
			eat(arena, ledger, arena.chunks());
			ledger.abandon();
			arena.crash(old);
			Ledger again = reopen(file, Files.readAllBytes(file), arena);
			helper.assertTrue(again.waiting() == 2, "the gold and the full chest must wait, not " + again.waiting());
			helper.assertTrue(arena.inventory().size() == 2, "the dirt and the old chest stay: " + arena.inventory());
			again.abandon();
		}));
	}

	/** A creature that was saved far away comes back with its chunk, long after the crash: it does not come back a second time. */
	@GameTest(maxTicks = 200)
	public void aCreatureThatReappearsIsCrossedOut(GameTestHelper helper) {
		inArena(helper, "unused", (arena, unused) -> {
			UUID hole = UUID.randomUUID();
			ServerLevel level = arena.level;
			Ledger ledger = Ledgers.start(level.getServer(), hole, new Ledgers.Place(level.dimension(), level.dimension()));
			helper.assertTrue(ledger != null && Ledgers.isReady(hole), "a new ledger should be ready");
			Entity pig = spawn(arena, EntityTypes.PIG, 1, 1);
			HoleArena.Saved saved = arena.save(level.getChunkAt(pig.blockPosition()));
			helper.assertTrue(Swallow.entity(level, ledger, hole, pig) && ledger.waiting() == 1, "the pig should be in the ledger");
			level.addFreshEntity(EntityType.loadEntityRecursive(saved.entities().getFirst(), level, new net.minecraft.world.entity.EntitySpawnRequest(EntitySpawnReason.LOAD, true), entity -> entity));
			helper.assertTrue(ledger.waiting() == 0, "the pig is back: its line should be crossed out");
			Ledgers.retire(hole);
			helper.assertTrue(Ledgers.of(hole) == null && Files.notExists(ledger.file()), "an empty ledger should go");
		});
	}

	/** In a real game: once its chunk is saved, a thing has landed, and the chunk forgets its number. */
	@GameTest(maxTicks = 400)
	public void whatWasSavedHasLanded(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		attempt(() -> {
			Path file = file(helper, "landing");
			Ledger ledger = Ledger.open(file);
			arena.set(arena.middle, Blocks.CHEST.defaultBlockState());
			LevelChunk chunk = arena.level.getChunkAt(arena.middle);
			Swallow.whole(arena.level, ledger, HOLE, arena.middle, Block.UPDATE_CLIENTS);
			GiveBack.whole(arena.level, ledger, HOLE, ledger.waitingThings(false).getFirst(), arena.middle.above(3));
			helper.assertTrue(ledger.flights().size() == 1 && ChunkMarks.isPlaced(chunk, HOLE, 1), "the chest is in the air, and its chunk knows it");
			Ledgers.land(ledger, HOLE, arena.level, 1_000);
			helper.assertTrue(ledger.flights().getFirst().savedSince < 0, "its chunk was not saved yet");
			arena.level.getChunkSource().save(true);
			helper.assertTrue(!chunk.isUnsaved(), "the chunk should be saved now");
			Ledgers.land(ledger, HOLE, arena.level, 2_000);
			Ledgers.land(ledger, HOLE, arena.level, 2_100);
			helper.assertTrue(ledger.flights().size() == 1, "the disk needs a moment");
			Ledgers.land(ledger, HOLE, arena.level, 2_300);
			helper.assertTrue(ledger.isEmpty() && !ChunkMarks.isPlaced(chunk, HOLE, 1), "it has landed, and nobody has to remember it");
			ledger.abandon();
			Files.delete(file);
		});
		arena.close();
		helper.succeed();
	}
}
