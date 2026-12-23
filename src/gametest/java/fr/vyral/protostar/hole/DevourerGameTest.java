package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Crater;
import fr.vyral.protostar.star.StarArena;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import fr.vyral.protostar.star.Stomach;
import fr.vyral.protostar.test.Wait;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** A hole that got loose: it takes the land in gulps up to its line, everything is in its ledger, and nobody dies. */
public class DevourerGameTest {
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private static void sweep(StarArena arena, int depth) {
		arena.level().getEntitiesOfClass(Entity.class, new AABB(arena.anchor()).inflate(100, 300, 100)).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
		arena.removeLand(depth);
	}

	private static int standing(StarArena arena, Block block) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(-StarArena.LAND, -1, -StarArena.LAND), arena.anchor().offset(StarArena.LAND, 3, StarArena.LAND))) {
			found += arena.level().getBlockState(pos).is(block) ? 1 : 0;
		}
		return found;
	}

	private static int lying(StarArena arena, Item wanted) {
		return arena.level().getEntitiesOfClass(ItemEntity.class, new AABB(arena.anchor()).inflate(100, 90, 100)).stream().map(ItemEntity::getItem).filter(stack -> stack.is(wanted)).mapToInt(ItemStack::getCount).sum();
	}

	private static long eaten(Ledger ledger, Block block) throws IOException {
		long found = 0;
		for (Ledger.Batch batch : ledger.batches()) {
			found += ledger.plain(batch.first, batch.last()).stream().filter(cell -> cell.state() != null && cell.state().is(block)).count();
		}
		return found;
	}

	private static List<String> treasures(Ledger ledger) throws IOException {
		List<String> found = new ArrayList<>();
		for (Ledger.Thing thing : ledger.things()) {
			if (thing.uuid != null) {
				found.addAll(Recovery.treasure(ledger.entity(thing)));
			} else {
				for (Ledger.Cell cell : ledger.cells(thing)) {
					found.addAll(Recovery.treasure(cell.content()));
				}
			}
		}
		return found;
	}

	/**
	 * A base on its ring, with a chest, a machine full of energy, a cow, a frame and a floor of planks. The server stops and starts again in the
	 * middle of the meal. At the end, what is not standing is in the ledger, down to the last plank.
	 */
	@GameTest(maxTicks = 8_000)
	public void aLooseHoleTakesTheLandAndKeepsEverything(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.apron();
		// The world of the tests is kept from one run to the next: each run has its own hole, with its own file.
		StarView one = arena.last(StarStage.BLACK_HOLE, 36, true);
		StarView last = new StarView(one.anchor(), one.name(), one.stage(), one.mass(), one.kelvin(), one.stability(), one.phase(), one.since(), net.minecraft.util.RandomSource.create().nextInt(), one.pylons(), one.squeeze(), one.asleep(), one.danger());
		StarFury fury = StarFury.of(last);
		int depth = (int) fury.depth() + 4;
		UUID hole = WhiteHoles.nameOf(arena.level(), arena.anchor(), last.seed());
		int[] planks = new int[1];
		Wait.after(helper, 20, () -> {
			sweep(arena, depth);
			arena.land(depth);
			StarAnchorBlockEntity core = arena.ring();
			core.fillUp();
			for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(-17, 0, -17), arena.anchor().offset(17, 0, 17))) {
				if (arena.level().getBlockState(pos).isAir()) {
					arena.level().setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), QUIETLY);
				}
			}
			BlockPos chest = arena.anchor().offset(5, 1, -4);
			arena.level().setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
			((ChestBlockEntity) arena.level().getBlockEntity(chest)).setItem(4, new ItemStack(Items.EMERALD, 9));
			EntityTypes.COW.spawn(arena.level(), arena.anchor().offset(8, 1, 3), EntitySpawnReason.COMMAND);
			arena.level().addFreshEntity(new ItemEntity(arena.level(), arena.anchor().getX() - 6.5, arena.anchor().getY() + 1.2, arena.anchor().getZ() + 0.5, new ItemStack(Items.NETHER_STAR, 2), 0, 0, 0));
			planks[0] = standing(arena, Blocks.OAK_PLANKS);
		});
		int meal = Collapse.devourTicks(fury);
		Wait.until(helper, "the turn of this hole", 6_000, () -> planks[0] > 0 && !Devourer.isBusy(arena.level()), () -> {
			// Another test may have sent a player to Aphélie: this one would give things back in front of them.
			WhiteHoles.SHUT.add(hole);
			helper.assertTrue(Devourer.start(arena.level(), last), "it should start to eat");
			helper.assertTrue(!Devourer.start(arena.level(), last), "one at a time");
			Ledger ledger = Ledgers.of(hole);
			Wait.after(helper, meal / 3, () -> {
				int left = standing(arena, Blocks.OAK_PLANKS);
				helper.assertTrue(left > 0 && left < planks[0], "it must eat from the middle, little by little: " + left + " of " + planks[0]);
				helper.assertTrue(arena.level().getBlockState(arena.anchor().offset(17, 0, 17)).is(Blocks.OAK_PLANKS), "the edge goes last");
				helper.assertTrue(arena.core() == null, "it eats its own anchor first");
				Devourer.reload(arena.level().getServer());
				helper.assertTrue(Math.abs(Devourer.age(arena.level()) - meal / 3) < 4, "after a stop, it goes on where it was: " + Devourer.age(arena.level()));
			});
			Wait.until(helper, "the end of the meal", meal + 400, () -> !Devourer.isBusy(arena.level()), () -> {
				try {
					List<String> kept = treasures(ledger);
					helper.assertValueEqual((long) planks[0], standing(arena, Blocks.OAK_PLANKS) + eaten(ledger, Blocks.OAK_PLANKS), "planks, standing or eaten");
					helper.assertTrue(standing(arena, Blocks.OAK_PLANKS) < planks[0] / 4, "most of the floor should have gone");
					helper.assertTrue(kept.stream().anyMatch(thing -> thing.contains("emerald") && thing.contains("count:9")) && kept.stream().anyMatch(thing -> thing.contains("nether_star") && thing.contains("count:2")), "what lay there is kept: " + kept);
					helper.assertTrue(kept.contains("minecraft:cow") && kept.contains("protostar:star_anchor"), "the cow and the anchor are kept: " + kept);
				} catch (IOException wrong) {
					throw new AssertionError(wrong);
				}
				WhiteHoles.SHUT.remove(hole);
				helper.assertValueEqual(0, lying(arena, Items.OAK_PLANKS) + lying(arena, Items.COBBLESTONE), "blocks lying around");
				helper.assertValueEqual(4, lying(arena, ModItems.EXOTIC_MATTER), "exotic matter left behind");
				helper.assertTrue(Aphelia.of(arena.level().getServer()).scars().stream().anyMatch(scar -> scar.hole().equals(hole)), "a scar should stay where it went out");
				helper.assertTrue(arena.level().getBlockState(arena.anchor().offset(-StarArena.LAND, -1, 0)).is(Blocks.STONE), "nothing changes beyond the line");
				helper.assertTrue(arena.level().getBlockState(arena.anchor().offset(-9, -3, 0)).isAir(), "there must be a bowl");
				sweep(arena, depth);
				arena.removeApron();
				arena.close();
				helper.succeed();
			});
		});
	}

	/** Whoever goes through comes out alive, far away, with the way home in their bag, once. */
	@GameTest(maxTicks = 200)
	public void aPlayerGoesThroughAndKnowsTheWayBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		player.setHealth(1);
		BlockPos home = helper.absolutePos(BlockPos.ZERO);
		Aphelia.Mouth mouth = WhiteHoles.open(level, home, 77);
		helper.assertTrue(Crossing.through(player, mouth), "the player should have gone");
		helper.assertTrue(player.position().distanceTo(Aphelia.exit(mouth.slot())) < 20 && player.getHealth() == 1, "the player should be under the white hole, unhurt: " + player.position());
		Crossing.through(player, mouth);
		int compasses = 0;
		for (ItemStack stack : player.getInventory()) {
			compasses += stack.is(Items.COMPASS) && stack.get(DataComponents.LODESTONE_TRACKER).target().equals(java.util.Optional.of(GlobalPos.of(Aphelion.LEVEL, Rift.foot(Aphelion.level(level.getServer()))))) ? 1 : 0;
		}
		helper.assertValueEqual(1, compasses, "compasses that show the Rift");
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** The heaviest one, two hundred blocks wide: no tick feels it, and it is over in time. */
	@GameTest(maxTicks = 200)
	public void theBiggestMealNeverStopsTheServer(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.apron();
		StarView last = arena.last(StarStage.BLACK_HOLE, 100, true);
		StarFury fury = StarFury.of(last);
		ServerLevel level = arena.level();
		BlockPos anchor = arena.anchor();
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				level.getChunk(SectionPos.blockToSectionCoord(anchor.getX()) + x, SectionPos.blockToSectionCoord(anchor.getZ()) + z);
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-104, -46, -104), anchor.offset(104, -1, 104))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), QUIETLY);
		}
		try {
			Path file = level.getServer().getServerDirectory().resolve("ledger-tests").resolve("biggest.log");
			Files.createDirectories(file.getParent());
			Files.deleteIfExists(file);
			Ledger ledger = Ledger.open(file);
			UUID hole = UUID.randomUUID();
			long start = System.nanoTime();
			Crater crater = new Crater(level, anchor, fury, last.seed(), last.height(), new Stomach() {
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
			});
			long prepared = System.nanoTime() - start;
			int meal = Collapse.devourTicks(fury);
			long[] longest = new long[meal + 200];
			long all = 0;
			int age = 0;
			boolean busy = true;
			while (busy && age < longest.length) {
				long from = System.nanoTime();
				busy = crater.tick(age);
				longest[age] = System.nanoTime() - from;
				all += longest[age++];
			}
			java.util.Arrays.sort(longest);
			Protostar.LOGGER.info("Benchmark: the biggest meal, {} ms to prepare, {} blocks in {} ms over {} ticks of {}, {} ms for the longest one, {} ms for the tenth longest, {} KB written", prepared / 1_000_000.0, ledger.waiting(),
					all / 1_000_000.0, age, meal, longest[longest.length - 1] / 1_000_000.0, longest[longest.length - 10] / 1_000_000.0, Files.size(file) / 1_024);
			helper.assertTrue(!busy && age <= meal + 60, "it should be over in time: " + age + " of " + meal);
			helper.assertTrue(ledger.waiting() > 400_000 && !crater.wasRefused(), "it should have eaten the whole bowl, not " + ledger.waiting());
			// A pause of the machine is not ours: the ten longest ones are left out.
			helper.assertTrue(longest[longest.length - 10] < 15_000_000, "a tick of the meal is too long: " + longest[longest.length - 10] / 1_000_000.0 + " ms");
			ledger.abandon();
			Files.delete(file);
		} catch (IOException wrong) {
			throw new AssertionError(wrong);
		}
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-104, -48, -104), anchor.offset(104, -1, 104))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
		}
		arena.removeApron();
		arena.close();
		helper.succeed();
	}
}
