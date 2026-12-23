package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Crater;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import fr.vyral.protostar.star.Stomach;
import fr.vyral.protostar.test.TestProtection;
import fr.vyral.protostar.test.Wait;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** What may go wrong around a hole, one accident at a time: nothing is lost, nobody dies, and the rest goes on. */
public class NothingIsLostGameTest {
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

	private static Path file(GameTestHelper helper, String name) throws IOException {
		Path file = helper.getLevel().getServer().getServerDirectory().resolve("ledger-tests").resolve(name + ".log");
		Files.createDirectories(file.getParent());
		Files.deleteIfExists(file);
		return file;
	}

	/** Changes a word in one kind of record, with or without a checksum that agrees. */
	private static void rewrite(Path file, byte type, String word, String by, boolean honest) throws IOException {
		byte[] all = Files.readAllBytes(file);
		ByteBuffer bytes = ByteBuffer.wrap(all);
		for (int at = 0; at + 11 <= all.length; ) {
			int length = bytes.getInt(at + 2);
			String said = new String(all, at + 7, length, StandardCharsets.ISO_8859_1);
			if (all[at + 6] == type && said.contains(word)) {
				System.arraycopy(by.getBytes(StandardCharsets.ISO_8859_1), 0, all, at + 7 + said.indexOf(word), word.length());
				if (honest) {
					CRC32 sum = new CRC32();
					sum.update(type);
					sum.update(all, at + 7, length);
					bytes.putInt(at + 7 + length, (int) sum.getValue());
				}
			}
			at += 11 + length;
		}
		Files.write(file, all);
	}

	private static final byte STATE = 2;

	// ---- The file

	/** The mod of a block has been taken out of the game: its blocks wait for it, and only they do. */
	@GameTest
	public void aBlockThatLeftTheGameKeepsNobodyWaiting(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		attempt(() -> {
			Path file = file(helper, "unknown");
			Ledger ledger = Ledger.open(file);
			LevelChunk chunk = arena.chunks().getFirst();
			List<Ledger.Cell> cells = new ArrayList<>();
			for (int index = 0; index < 9; index++) {
				cells.add(new Ledger.Cell(chunk.getPos().getBlockAt(index, 100, 3), (index % 4 == 1 ? Blocks.SPONGE : Blocks.STONE).defaultBlockState(), null));
			}
			ledger.eatPlain(chunk.getPos(), cells);
			ledger.close();
			rewrite(file, STATE, "sponge", "spongy", true);
			Ledger again = Ledger.open(file);
			int put = 0;
			for (int attempt = 0; attempt < 40; attempt++) {
				long[] row = again.plainRow(0, 5);
				if (row == null) {
					break;
				}
				List<BlockPos> places = new ArrayList<>();
				for (long id = row[0]; id <= row[1]; id++) {
					places.add(chunk.getPos().getBlockAt(put % 16, 100 + put++ / 16, 8));
				}
				if (!GiveBack.plain(arena.level, again, UUID.randomUUID(), row[0], places, 0)) {
					put -= places.size();
				}
			}
			helper.assertValueEqual(7, put, "stones that came back");
			helper.assertValueEqual(2L, again.waiting(), "blocks that wait for their mod");
			again.abandon();
			Files.delete(file);
		});
		arena.close();
		helper.succeed();
	}

	/** Each state is written once, and called by its number: one that is damaged must not give its number to the next one. */
	@GameTest
	public void aDamagedNameNeverChangesTheOthers(GameTestHelper helper) {
		attempt(() -> {
			Path file = file(helper, "names");
			Ledger ledger = Ledger.open(file);
			ChunkPos chunk = new ChunkPos(0, 0);
			List<Ledger.Cell> cells = new ArrayList<>();
			for (Block block : List.of(Blocks.STONE, Blocks.SPONGE, Blocks.DIAMOND_BLOCK, Blocks.DIRT)) {
				cells.add(new Ledger.Cell(new BlockPos(cells.size(), 5, 0), block.defaultBlockState(), null));
			}
			ledger.eatPlain(chunk, cells);
			ledger.close();
			rewrite(file, STATE, "sponge", "sp*nge", false);
			Ledger again = Ledger.open(file);
			List<BlockState> read = again.plain(1, 4).stream().map(Ledger.Cell::state).toList();
			helper.assertTrue(read.get(0) == cells.get(0).state() && read.get(1) == null && read.get(2) == cells.get(2).state() && read.get(3) == cells.get(3).state(), "only the damaged one may be unknown: " + read);
			again.eatPlain(chunk, List.of(new Ledger.Cell(BlockPos.ZERO, Blocks.GOLD_BLOCK.defaultBlockState(), null)));
			helper.assertTrue(again.plain(5, 5).getFirst().state().is(Blocks.GOLD_BLOCK), "a new name must get a number of its own");
			again.abandon();
			Files.delete(file);
		});
		helper.succeed();
	}

	/** The first words of a file could not be written: it does not know where it gives back, and must learn it before it takes anything. */
	@GameTest
	public void aLedgerAlwaysKnowsWhereItGivesBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		UUID hole = UUID.randomUUID();
		Ledger ledger = WhiteHoles.ledger(level, hole);
		ledger.note(new CompoundTag());
		WhiteHoles.ledger(level, hole);
		helper.assertTrue(Ledgers.place(ledger) != null, "this ledger has forgotten where it gives back");
		Ledgers.retire(hole);
		helper.succeed();
	}

	/** The list of the white holes is saved every five minutes, a ledger at once: after a crash, one may know more than the other. */
	@GameTest(maxTicks = 600)
	public void aLedgerNeverStaysWithoutItsWhiteHole(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		UUID hole = UUID.randomUUID();
		WhiteHoles.SHUT.add(hole);
		Ledger ledger = WhiteHoles.ledger(level, hole);
		ledger.eatPlain(new ChunkPos(900, 900), List.of(new Ledger.Cell(new BlockPos(14_401, 5, 14_401), Blocks.STONE.defaultBlockState(), null)));
		Wait.until(helper, "a white hole for what waits", 500, () -> Aphelia.of(level.getServer()).mouth(hole) != null, () -> {
			ledger.cancel(1, 1);
			Aphelia.of(level.getServer()).close(Aphelia.of(level.getServer()).mouth(hole));
			WhiteHoles.SHUT.remove(hole);
			Ledgers.retire(hole);
			helper.succeed();
		});
	}

	/** While a backup is made, the game writes nothing at all. */
	@GameTest
	public void nothingHasLandedWhileTheWorldIsNotSaved(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		attempt(() -> {
			Path file = file(helper, "backup");
			Ledger ledger = Ledger.open(file);
			ChunkPos asleep = new ChunkPos(-5_000, 5_000);
			ledger.eatPlain(asleep, List.of(new Ledger.Cell(asleep.getBlockAt(1, 1, 1), Blocks.STONE.defaultBlockState(), null), new Ledger.Cell(asleep.getBlockAt(2, 1, 1), Blocks.STONE.defaultBlockState(), null)));
			ledger.fling(1, 1, asleep.getBlockAt(3, 1, 3));
			boolean before = level.noSave;
			level.noSave = true;
			for (int now = 0; now < 1_000; now += 250) {
				Ledgers.land(ledger, UUID.randomUUID(), level, now);
				Ledgers.leave(ledger, level, now);
			}
			level.noSave = before;
			helper.assertTrue(ledger.flights().size() == 1 && !ledger.isSettled(2), "nothing was written on the disk, neither what left nor what came");
			ledger.abandon();
			Files.delete(file);
		});
		helper.succeed();
	}

	// ---- The meal

	private static Stomach stomach(ServerLevel level, Ledger ledger, UUID hole) {
		return new Stomach() {
			@Override
			public boolean plain(LevelChunk chunk, List<BlockPos> places) {
				return Swallow.plain(level, ledger, hole, chunk, places, 0);
			}

			@Override
			public boolean whole(BlockPos pos) {
				return Swallow.whole(level, ledger, hole, pos, 0);
			}

			@Override
			public boolean holdsSomething(BlockState state) {
				return !Swallow.isPlain(state);
			}

			@Override
			public boolean isSteam(BlockState state) {
				return Swallow.isSteam(state);
			}
		};
	}

	/** A block of another mod that cannot even be written down: the game would only complain in its log. */
	private static void broken(HoleArena arena, BlockPos pos) {
		arena.set(pos, Blocks.CHEST.defaultBlockState());
		arena.level.setBlockEntity(new ChestBlockEntity(pos, arena.level.getBlockState(pos)) {
			@Override
			protected void saveAdditional(ValueOutput output) {
				throw new IllegalStateException("this block cannot be saved (test)");
			}
		});
	}

	@GameTest(maxTicks = 200)
	public void whatCannotBeSavedStaysAndTheMealGoesOn(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		attempt(() -> {
			Path file = file(helper, "unsavable");
			Ledger ledger = Ledger.open(file);
			UUID hole = UUID.randomUUID();
			for (BlockPos pos : BlockPos.betweenClosed(arena.middle.offset(-13, -1, -13), arena.middle.offset(13, -1, 13))) {
				arena.set(pos, Blocks.STONE.defaultBlockState());
			}
			BlockPos bad = arena.middle.offset(3, 0, 2);
			broken(arena, bad);
			arena.set(arena.middle.offset(-9, 0, 2), Blocks.BARREL.defaultBlockState());
			StarFury fury = new StarFury(StarStage.BLACK_HOLE, 11.5);
			Crater crater = new Crater(arena.level, arena.middle, fury, 5, 10, stomach(arena.level, ledger, hole));
			for (int age = 0; age < Collapse.devourTicks(fury) + 100 && crater.tick(age); age++) {
				helper.assertTrue(age < Collapse.devourTicks(fury) + 90, "it never ends");
			}
			helper.assertTrue(arena.level.getBlockState(bad).is(Blocks.CHEST), "the chest that cannot be written must stay");
			helper.assertTrue(!crater.wasRefused() && arena.level.getBlockState(arena.middle.offset(-9, 0, 2)).isAir(), "the meal must go on without it");
			arena.level.removeBlockEntity(bad);
			ledger.abandon();
			Files.delete(file);
		});
		arena.close();
		helper.succeed();
	}

	private static StarView small(BlockPos anchor, boolean digs) {
		return hole(anchor, 14, digs);
	}

	private static StarView hole(BlockPos anchor, float mass, boolean digs) {
		float danger = digs ? (float) StarFury.of(StarStage.BLACK_HOLE, StarBalance.radius(StarStage.BLACK_HOLE, mass)).reach() : 0;
		return new StarView(anchor, "", StarStage.BLACK_HOLE, mass, 7_000, 0, StarPhase.DEVOURING, 0, new java.util.Random().nextInt(), 0, 0, false, danger);
	}

	/** A meal as a server finds it when it starts, at its last gulps. */
	private static UUID resume(ServerLevel level, StarView star) {
		UUID hole = WhiteHoles.nameOf(level, star.anchor(), star.seed());
		WhiteHoles.SHUT.add(hole);
		WhiteHoles.open(level, star.anchor(), star.seed());
		Ledger ledger = WhiteHoles.ledger(level, hole);
		CompoundTag note = ledger.note();
		note.store("meal", StarView.CODEC, star);
		note.putInt("age", Collapse.devourTicks(StarFury.of(star)) - 2 * Collapse.GULP);
		ledger.note(note);
		Devourer.reload(level.getServer());
		return hole;
	}

	/** Nothing of this hole may come out in the next tests, nor in the next run. */
	private static void forget(ServerLevel level, UUID hole) {
		Ledger ledger = Ledgers.of(hole);
		ledger.batches().forEach(batch -> ledger.cancel(batch.first, batch.last()));
		ledger.things().forEach(thing -> ledger.cancel(thing.id, thing.id));
		Aphelia aphelia = Aphelia.of(level.getServer());
		aphelia.scars().stream().filter(scar -> scar.hole().equals(hole)).forEach(aphelia::sew);
		aphelia.close(aphelia.mouth(hole));
		WhiteHoles.SHUT.remove(hole);
		Ledgers.retire(hole);
	}

	/** The computer has just been switched on: the chunk of the anchor wakes up before the others. */
	@GameTest(maxTicks = 40_000)
	public void aMealThatIsTakenUpAgainWaitsForAllItsLand(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos middle = new BlockPos(-20_000, 100, 20_000);
		ChunkPos chunk = ChunkPos.containing(middle);
		int wide = 90;
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 8);
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				level.getChunk(chunk.x() + x, chunk.z() + z);
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-wide, -1, -wide), middle.offset(wide, -1, wide))) {
			level.setBlock(pos, Blocks.PRISMARINE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 8);
		StarView star = hole(middle, 100, true);
		Wait.until(helper, "the sleep of this place, and the turn of this hole", 10_000, () -> !Devourer.isBusy(level) && ChunkPos.rangeClosed(chunk, 7).allMatch(one -> level.getChunkSource().getChunkNow(one.x(), one.z()) == null), () -> {
			UUID hole = resume(level, star);
			Wait.until(helper, "the end of the meal", 20_000, () -> !Ledgers.of(hole).note().contains("meal"), () -> {
				int left = 0;
				for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-wide, -1, -wide), middle.offset(wide, -1, wide))) {
					left += Math.hypot(pos.getX() - middle.getX(), pos.getZ() - middle.getZ()) < wide && level.getBlockState(pos).is(Blocks.PRISMARINE) ? 1 : 0;
				}
				helper.assertValueEqual(0, left, "blocks that the meal forgot");
				forget(level, hole);
				helper.succeed();
			});
		});
	}

	private static ItemFrame frame(HoleArena arena, BlockPos pos, ItemStack stack, boolean fixed) {
		arena.set(pos.east(), Blocks.STONE.defaultBlockState());
		ItemFrame frame = new ItemFrame(arena.level, pos, Direction.WEST);
		frame.setItem(stack);
		if (fixed) {
			CompoundTag tag = Swallow.save(arena.level, frame);
			tag.putBoolean("Fixed", true);
			frame.load(TagValueInput.create(ProblemReporter.DISCARDING, arena.level.registryAccess(), tag));
		}
		arena.level.addFreshEntity(frame);
		return frame;
	}

	private static List<String> treasures(Ledger ledger) throws IOException {
		List<String> found = new ArrayList<>();
		for (Ledger.Thing thing : ledger.things()) {
			if (thing.uuid != null) {
				found.addAll(Recovery.treasure(ledger.entity(thing)));
			}
		}
		return found;
	}

	/** A frame that nobody can break gives its picture too, and what lives in a protected place is protected as well. */
	@GameTest(maxTicks = 40_000)
	public void framesGiveTheirItemAndProtectedPlacesKeepTheirAnimals(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		HoleArena arena = new HoleArena(level);
		Wait.until(helper, "the turn of this hole", 10_000, () -> arena.ready() && !Devourer.isBusy(level), () -> {
			for (BlockPos pos : BlockPos.betweenClosed(arena.middle.offset(-13, -1, -13), arena.middle.offset(13, -1, 13))) {
				arena.set(pos, Blocks.STONE.defaultBlockState());
			}
			frame(arena, arena.middle.offset(4, 0, 2), new ItemStack(Items.NETHERITE_INGOT, 1), true);
			BoundingBox claim = TestProtection.protect(arena.middle.offset(-9, -5, -9), arena.middle.offset(-4, 40, -4));
			Entity cow = EntityTypes.COW.spawn(level, arena.middle.offset(-6, 0, -6), EntitySpawnReason.COMMAND);
			((Mob) cow).setNoAi(true);
			ItemFrame theirs = frame(arena, arena.middle.offset(-7, 0, -7), new ItemStack(Items.CLOCK), false);
			Entity pig = EntityTypes.PIG.spawn(level, arena.middle.offset(5, 0, -5), EntitySpawnReason.COMMAND);
			UUID hole = resume(level, small(arena.middle, true));
			Wait.until(helper, "the end of the meal", 20_000, () -> !Ledgers.of(hole).note().contains("meal"), () -> attempt(() -> {
				TestProtection.open(claim);
				List<String> kept = treasures(Ledgers.of(hole));
				helper.assertTrue(pig.isRemoved() && kept.contains("minecraft:pig"), "the pig should have gone: " + kept);
				helper.assertTrue(kept.stream().anyMatch(thing -> thing.contains("netherite_ingot")) && kept.stream().anyMatch(thing -> thing.contains("minecraft:item_frame")), "the frame and its ingot should be kept: " + kept);
				helper.assertTrue(cow.isAlive() && theirs.isAlive() && !theirs.getItem().isEmpty(), "nothing may be taken from a protected place");
				forget(level, hole);
				arena.close();
				helper.succeed();
			}));
		});
	}

	/** The server said that no star may touch the land: what hangs on a wall is a part of it. */
	@GameTest(maxTicks = 40_000)
	public void withoutDamageToTheLandTheWallsKeepTheirPictures(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		HoleArena arena = new HoleArena(level);
		Wait.until(helper, "the turn of this hole", 10_000, () -> arena.ready() && !Devourer.isBusy(level), () -> {
			ItemFrame frame = frame(arena, arena.middle.offset(4, 0, 2), new ItemStack(Items.CLOCK), false);
			Entity pig = EntityTypes.PIG.spawn(level, arena.middle.offset(5, 0, -5), EntitySpawnReason.COMMAND);
			((Mob) pig).setNoAi(true);
			UUID hole = resume(level, small(arena.middle, false));
			Wait.until(helper, "the end of the meal", 20_000, () -> !Ledgers.of(hole).note().contains("meal"), () -> {
				helper.assertTrue(pig.isRemoved(), "creatures go all the same");
				helper.assertTrue(frame.isAlive() && frame.getItem().is(Items.CLOCK), "the frame must stay on its wall");
				forget(level, hole);
				arena.close();
				helper.succeed();
			});
		});
	}

	// ---- The giving back

	/** A mountain grows where somebody stands: they are lifted with it. */
	@GameTest(maxTicks = 3_000)
	public void nobodyIsBuriedByTheMountains(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		Wait.until(helper, "the arena", 2_500, arena::ready, () -> {
			attempt(() -> {
				Path file = file(helper, "buried");
				Ledger ledger = Ledger.open(file);
				LevelChunk chunk = arena.level.getChunkAt(arena.middle);
				BlockPos feet = arena.middle.offset(6, 0, 6);
				arena.set(feet.below(), Blocks.STONE.defaultBlockState());
				Mob villager = EntityTypes.VILLAGER.spawn(arena.level, feet, EntitySpawnReason.COMMAND);
				villager.setNoAi(true);
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				player.setGameMode(GameType.SURVIVAL);
				player.snapTo(Vec3.atBottomCenterOf(feet.east(3)));
				List<BlockPos> places = new ArrayList<>();
				List<Ledger.Cell> cells = new ArrayList<>();
				for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, 0, -2), feet.offset(5, 5, 5))) {
					places.add(pos.immutable());
					cells.add(new Ledger.Cell(pos.immutable(), Blocks.STONE.defaultBlockState(), null));
				}
				ledger.eatPlain(chunk.getPos(), cells);
				helper.assertTrue(GiveBack.plain(arena.level, ledger, UUID.randomUUID(), 1, places, 0), "the mountain should be there");
				helper.assertTrue(!villager.isInWall() && villager.getY() >= feet.getY() + 6, "the villager is buried at " + villager.position());
				helper.assertTrue(!player.isInWall() && player.getY() >= feet.getY() + 6, "the player is buried at " + player.position());
				arena.level.getServer().getPlayerList().remove(player);
				ledger.abandon();
				Files.delete(file);
			});
			arena.close();
			helper.succeed();
		});
	}

	/** In the mountains, a block of redstone may land beside a charge that it never touched before. */
	@GameTest
	public void theMountainsDoNotExplode(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		attempt(() -> {
			Path file = file(helper, "charge");
			Ledger ledger = Ledger.open(file);
			LevelChunk chunk = arena.level.getChunkAt(arena.middle);
			BlockPos at = arena.middle.offset(6, 0, 6);
			ledger.eatPlain(chunk.getPos(), List.of(new Ledger.Cell(at, Blocks.REDSTONE_BLOCK.defaultBlockState(), null), new Ledger.Cell(at.above(4), Blocks.TNT.defaultBlockState(), null)));
			GiveBack.plain(arena.level, ledger, UUID.randomUUID(), 1, List.of(at, at.east()), 0);
			helper.assertTrue(arena.level.getBlockState(at.east()).is(Blocks.TNT) && arena.level.getEntitiesOfClass(PrimedTnt.class, arena.box()).isEmpty(), "the charge has gone off");
			ledger.abandon();
			Files.delete(file);
		});
		arena.close();
		helper.succeed();
	}

	/** There is no water in Aphélie: what cannot live without it comes back in a bucket, with its name. */
	@GameTest(maxTicks = 3_000)
	public void fishComeBackInTheirBuckets(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		Wait.until(helper, "the arena", 2_500, arena::ready, () -> {
			attempt(() -> {
				Path file = file(helper, "fish");
				Ledger ledger = Ledger.open(file);
				UUID hole = UUID.randomUUID();
				for (var type : List.of(EntityTypes.TROPICAL_FISH, EntityTypes.AXOLOTL)) {
					Entity fish = type.spawn(arena.level, arena.middle.offset(3, 1, 3), EntitySpawnReason.COMMAND);
					fish.setCustomName(Component.literal("Bulle"));
					helper.assertTrue(Swallow.entity(arena.level, ledger, hole, fish), "it should have been eaten");
				}
				int came = GiveBack.crate(arena.level, ledger, hole, ledger.waiting(thing -> thing.loose), arena.middle);
				helper.assertValueEqual(2, came, "buckets");
				Container barrel = (Container) arena.level.getBlockEntity(arena.middle);
				helper.assertTrue(barrel.getItem(0).is(Items.TROPICAL_FISH_BUCKET) && barrel.getItem(1).is(Items.AXOLOTL_BUCKET) && barrel.getItem(1).getHoverName().getString().equals("Bulle") && barrel.getItem(1).has(DataComponents.BUCKET_ENTITY_DATA),
						"both should be in their buckets, not " + barrel.getItem(0) + " and " + barrel.getItem(1));
				ledger.abandon();
				Files.delete(file);
			});
			arena.close();
			helper.succeed();
		});
	}

	// ---- The crossing

	/** Somebody left the game in the middle of the meal, standing on land that is not there any more. */
	@GameTest
	public void whoeverLeftInTheMiddleComesBackGently(GameTestHelper helper) {
		HoleArena arena = new HoleArena(helper.getLevel());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(Vec3.atBottomCenterOf(arena.middle));
		player.setOnGround(true);
		arena.set(arena.middle.below(2), Blocks.STONE.defaultBlockState());
		Crossing.welcome(player);
		helper.assertTrue(!player.hasEffect(MobEffects.SLOW_FALLING), "the ground is still there, or nearly");
		arena.set(arena.middle.below(2), arena.air());
		Crossing.welcome(player);
		helper.assertTrue(player.hasEffect(MobEffects.SLOW_FALLING), "the ground has gone: they must float down");
		helper.getLevel().getServer().getPlayerList().remove(player);
		arena.close();
		helper.succeed();
	}

	/** The white holes further out hang over the mountains: a steep side may stand right beside the way out. */
	@GameTest
	public void nobodyComesOutInsideTheMountain(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerLevel there = Aphelion.level(level.getServer());
		Aphelia.Mouth mouth = new Aphelia.Mouth(UUID.randomUUID(), 7, 1, 0, -1, 0, java.util.Optional.empty());
		BlockPos exit = BlockPos.containing(Aphelia.exit(mouth.slot()));
		int top = Math.max(there.getChunk(exit).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, exit.getX(), exit.getZ()), exit.getY()) + 6;
		List<BlockPos> wall = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(exit.offset(-1, 0, -1).atY(exit.getY() - 12), exit.offset(1, 0, 1).atY(top))) {
			if ((pos.getX() != exit.getX() || pos.getZ() != exit.getZ()) && there.getBlockState(pos).isAir()) {
				wall.add(pos.immutable());
				there.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		boolean gone = Crossing.through(player, mouth);
		boolean free = there.noCollision(player) && player.getY() > top;
		Vec3 place = player.position();
		wall.forEach(pos -> there.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
		level.getServer().getPlayerList().remove(player);
		helper.assertTrue(gone && free, "the player came out inside the mountain at " + place + ", under " + top);
		helper.succeed();
	}

	/** They come out thirty blocks above the ground: whoever goes with a player must float down too. */
	@GameTest(maxTicks = 9_000)
	public void theAnimalsAndTheOtherRidersFloatDownToo(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos home = helper.absolutePos(BlockPos.ZERO).above(30);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ServerPlayer friend = helper.makeMockServerPlayerInLevel();
		for (ServerPlayer one : List.of(player, friend)) {
			one.setGameMode(GameType.SURVIVAL);
			one.snapTo(Vec3.atBottomCenterOf(home));
		}
		Entity boat = EntityTypes.OAK_BOAT.spawn(level, home, EntitySpawnReason.COMMAND);
		player.startRiding(boat, true, false);
		friend.startRiding(boat, true, false);
		Mob sheep = EntityTypes.SHEEP.spawn(level, home.east(2), EntitySpawnReason.COMMAND);
		sheep.setLeashedTo(player, true);
		String name = "sheep " + UUID.randomUUID();
		sheep.setCustomName(Component.literal(name));
		Aphelia.Mouth mouth = WhiteHoles.open(level, home, 78);
		helper.assertTrue(Crossing.through(player, mouth), "the player should have gone");
		ServerLevel there = Aphelion.level(level.getServer());
		helper.assertTrue(friend.level() == there && friend.hasEffect(MobEffects.SLOW_FALLING) && GlobalPos.of(level.dimension(), home).equals(friend.getAttached(Crossing.CAME_BY)), "the other rider must float too, and know the way home");
		List<LivingEntity> come = new ArrayList<>();
		helper.onEachTick(() -> WhiteHoles.prepare(level.getServer(), mouth));
		// The place may still be waking up: the sheep only shows itself then.
		Wait.until(helper, "the sheep on the other side", 4_000, () -> {
			there.getAllEntities().forEach(entity -> {
				if (come.isEmpty() && entity instanceof LivingEntity living && living.getName().getString().equals(name)) {
					come.add(living);
				}
			});
			return !come.isEmpty();
		}, () -> {
			// A player without a computer never falls, and would hold the sheep in the air.
			((Mob) come.getFirst()).removeLeash();
			Wait.until(helper, "the landing", 4_000, () -> !come.getFirst().isAlive() || come.getFirst().onGround(), () -> {
				LivingEntity arrived = come.getFirst();
				String how = arrived.getHealth() + " left at " + arrived.position() + " on " + there.getBlockState(arrived.getOnPos()) + ", hurt by " + arrived.getLastDamageSource() + ", it came out at " + Aphelia.exit(mouth.slot());
				// Such a fall would kill it four times over. Once, it lost two points on the way, and nobody knows yet of what: next time, this line tells.
				if (arrived.getHealth() < arrived.getMaxHealth()) {
					Protostar.LOGGER.warn("The sheep has landed, but not unhurt: {}", how);
				}
				helper.assertTrue(arrived.isAlive(), "the sheep fell on the ground: " + how);
				arrived.discard();
				level.getServer().getPlayerList().remove(player);
				level.getServer().getPlayerList().remove(friend);
				helper.succeed();
			});
		});
	}
}
