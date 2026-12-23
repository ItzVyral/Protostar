package fr.vyral.protostar.hole;

import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Aphélie: a place for every world, a land that is painted once, mountains with room for the biggest meal, and everything that comes back. */
public class ApheliaGameTest {
	@GameTest
	public void everyWorldHasAPlace(GameTestHelper helper) {
		WorldBorder border = new WorldBorder();
		BlockPos spawn = new BlockPos(120, 64, -40);
		for (double size : new double[] {59_999_968, 24_000, 3_000, 800, 64}) {
			border.setSize(size);
			for (int step = 0; step < 40; step++) {
				BlockPos place = ApheliaPlace.inside(border, BlockPos.ZERO, step * 0.37, 10_000);
				helper.assertTrue(border.isWithinBounds(place), "in a world of " + size + ", the place is outside: " + place);
				double away = Math.hypot(place.getX(), place.getZ());
				helper.assertTrue(size < 30_000 || Math.abs(away - 10_000) < 3, "in a big world it should be 10,000 blocks away, not " + away);
			}
		}
		border.setSize(59_999_968);
		double away = Math.sqrt(ApheliaPlace.inside(border, spawn, 1, 10_000).distSqr(spawn.atY(0)));
		helper.assertTrue(Math.abs(away - 10_000) < 3, "counted from the spawn, not from the middle of the world: " + away);
		ServerLevel level = helper.getLevel();
		BlockPos chosen = ApheliaPlace.choose(level);
		helper.assertTrue(chosen.equals(ApheliaPlace.choose(level)), "the same world should always give the same place");
		helper.succeed();
	}

	/** The biggest hole eats 690,000 blocks: one side of the ring takes them, and there is always more room behind. */
	@GameTest
	public void theMountainsHoldTheBiggestMeal(GameTestHelper helper) {
		BlockPos middle = new BlockPos(1_234, 70, -9_876);
		for (int slot : new int[] {0, 3, 7}) {
			long room = 0;
			Set<ChunkPos> seen = new HashSet<>();
			for (ChunkPos chunk : Ramparts.chunks(middle, slot, 0)) {
				helper.assertTrue(seen.add(chunk), "a chunk comes twice");
				for (int column = 0; column < 256; column++) {
					int x = chunk.getMinBlockX() + (column & 15);
					int z = chunk.getMinBlockZ() + (column >> 4);
					int height = Ramparts.height(middle, slot, 0, x, z);
					helper.assertTrue(height == 0 || Math.hypot(x - middle.getX(), z - middle.getZ()) > Aphelia.RADIUS, "the plain must stay free");
					room += height;
				}
			}
			helper.assertTrue(room * 3 > 690_000 * 2, "one side of the ring only holds " + room + " blocks at first");
			helper.assertTrue(Ramparts.chunks(middle, slot, 3).stream().noneMatch(seen::contains) || Ramparts.chunks(middle, slot, 3).size() > seen.size(), "after three storeys, it goes further out");
			fr.vyral.protostar.Protostar.LOGGER.info("The side {} of the ring holds {} blocks in its first round, in {} chunks", slot, room, seen.size());
		}
		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void theLandIsPaintedOnceAndOnlyWhereNobodyLived(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos far = new BlockPos(-9_000, 0, 9_000);
		ChunkPos home = ChunkPos.containing(far);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, home, 2);
		helper.runAfterDelay(5, () -> {
			LevelChunk chunk = level.getChunk(home.x(), home.z());
			LevelChunk lived = level.getChunk(home.x() + 1, home.z());
			BlockPos middle = far.atY(level.getHeight(Heightmap.Types.WORLD_SURFACE, far.getX(), far.getZ()));
			lived.setInhabitedTime(10_000);
			long start = System.nanoTime();
			boolean painted = ApheliaLand.isPainted(chunk) || ApheliaLand.paint(level, middle, chunk);
			fr.vyral.protostar.Protostar.LOGGER.info("Benchmark: a chunk of Aphélie painted in {} ms", (System.nanoTime() - start) / 1_000_000.0);
			helper.assertTrue(painted && !ApheliaLand.paint(level, middle, chunk), "it should be painted, and only once");
			helper.assertTrue(!ApheliaLand.paint(level, middle, lived), "nobody paints over somebody's land");
			int pale = 0;
			for (int column = 0; column < 256; column++) {
				int x = home.getMinBlockX() + (column & 15);
				int z = home.getMinBlockZ() + (column >> 4);
				BlockState top = level.getBlockState(new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z));
				pale += top.is(ModBlocks.ASH) || top.is(Blocks.TUFF) || top.is(Blocks.CALCITE) ? 1 : 0;
			}
			helper.assertTrue(pale == 256, "only " + pale + " columns are pale");
			helper.assertTrue(level.getBiome(middle).is(fr.vyral.protostar.Protostar.id("aphelion")), "the biome should be ours, not " + level.getBiome(middle));
			level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, home, 2);
			helper.succeed();
		});
	}

	/** The whole way: a piece of a base goes in, and comes out far away, without anybody to load anything. The ticks of a test fly, making new land does not. */
	@GameTest(maxTicks = 40_000)
	public void whatGoesInComesOutInAphelie(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		HoleArena arena = new HoleArena(level);
		// The world of the tests is kept from one run to the next: each run has its own Aphélie.
		BlockPos middle = new BlockPos(-20_000 - 640 * net.minecraft.util.RandomSource.create().nextInt(4_000), ApheliaPlace.choose(level).getY(), 9_000);
		Aphelia aphelia = Aphelia.of(level.getServer());
		aphelia.settleAt(middle);
		int[] state = {0};
		java.util.UUID[] hole = new java.util.UUID[1];
		String[] verdict = new String[1];
		int[] blocks = {-1};
		int ground = 900;
		helper.succeedWhen(() -> {
			if (state[0] == 0) {
				helper.assertTrue(arena.ready(), "the arena is not awake yet");
				arena.wipe();
				for (int index = 0; index < ground; index++) {
					arena.set(arena.middle.offset(index % 25 - 12, -1 - index / 625, index / 25 % 25 - 12), (index % 2 == 0 ? Blocks.PRISMARINE : Blocks.PURPUR_BLOCK).defaultBlockState());
				}
				arena.set(arena.middle, Blocks.BARREL.defaultBlockState());
				((Container) level.getBlockEntity(arena.middle)).setItem(5, new ItemStack(Items.DIAMOND, 21));
				EntityTypes.MOOSHROOM.spawn(level, arena.middle.offset(4, 0, 0), EntitySpawnReason.COMMAND);
				for (int item = 0; item < 30; item++) {
					ItemStack stack = new ItemStack(Items.ECHO_SHARD, 2);
					stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("shard " + item));
					level.addFreshEntity(new ItemEntity(level, arena.middle.getX() - 4 + item * 0.2, arena.middle.getY() + 0.2, arena.middle.getZ() + 4.5, stack, 0, 0, 0));
				}
				long eaten = WhiteHoles.swallow(level, arena.middle.offset(-13, -3, -13), arena.middle.offset(13, 5, 13));
				helper.assertTrue(eaten == ground + 32, "everything should be in the ledger, not " + eaten);
				helper.assertTrue(arena.inventory().isEmpty(), "nothing should be left behind: " + arena.inventory());
				hole[0] = aphelia.mouths().getLast().hole();
				state[0] = 1;
			}
			Ledger ledger = Ledgers.of(hole[0]);
			helper.assertTrue(verdict[0] == null, verdict[0] == null ? "" : verdict[0]);
			if (ledger.plainWaiting() == 0 && blocks[0] < 0) {
				blocks[0] = 0;
				for (ChunkPos chunk : Ramparts.chunks(middle, aphelia.mouth(hole[0]).slot(), 0).subList(0, aphelia.mouth(hole[0]).cursor() + 1)) {
					LevelChunk there = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
					for (BlockPos pos : there == null ? List.<BlockPos>of() : BlockPos.betweenClosed(chunk.getMinBlockX(), middle.getY() - 10, chunk.getMinBlockZ(), chunk.getMaxBlockX(), middle.getY() + 60, chunk.getMaxBlockZ())) {
						BlockState found = there.getBlockState(pos);
						blocks[0] += found.is(Blocks.PRISMARINE) || found.is(Blocks.PURPUR_BLOCK) ? 1 : 0;
					}
				}
			}
			helper.assertTrue(ledger.waiting() == 0, "still in the ledger: " + ledger.waiting());
			// The land that it built, and what fell around the foot of the mouth.
			net.minecraft.world.phys.Vec3 exit = Aphelia.exit(middle, aphelia.mouth(hole[0]).slot());
			int shards = 0;
			int diamonds = 0;
			int crates = 0;
			for (ChunkPos chunk : concerned(middle, exit, aphelia.mouth(hole[0]).slot())) {
				LevelChunk there = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
				if (there == null) {
					continue;
				}
				for (var entity : there.getBlockEntities().values()) {
					if (entity instanceof Container container) {
						crates++;
						for (int slot = 0; slot < container.getContainerSize(); slot++) {
							shards += container.getItem(slot).is(Items.ECHO_SHARD) ? container.getItem(slot).getCount() : 0;
							diamonds += container.getItem(slot).is(Items.DIAMOND) ? container.getItem(slot).getCount() : 0;
						}
					}
				}
			}
			List<Entity> cows = level.getEntities((Entity) null, new AABB(exit, exit).inflate(90), entity -> entity.is(EntityTypes.MOOSHROOM));
			if (cows.size() != 1 || diamonds != 21 || shards != 60 || crates != 3 || blocks[0] != ground) {
				// Judged once, when the last thing has just left the ledger: this land falls asleep soon afterwards.
				verdict[0] = "one mooshroom, 21 diamonds, 60 shards in 3 barrels and " + ground + " blocks should be there, not " + cows + ", " + diamonds + ", " + shards + " in " + crates + " and " + blocks[0];
			}
			helper.assertTrue(verdict[0] == null, verdict[0] == null ? "" : verdict[0]);
			cows.forEach(Entity::discard);
			arena.close();
		});
	}

	private static List<ChunkPos> concerned(BlockPos middle, net.minecraft.world.phys.Vec3 exit, int slot) {
		List<ChunkPos> chunks = new ArrayList<>(Ramparts.chunks(middle, slot, 0).subList(0, 8));
		ChunkPos under = ChunkPos.containing(BlockPos.containing(exit));
		for (int x = -5; x <= 5; x++) {
			for (int z = -5; z <= 5; z++) {
				ChunkPos chunk = new ChunkPos(under.x() + x, under.z() + z);
				if (!chunks.contains(chunk)) {
					chunks.add(chunk);
				}
			}
		}
		return chunks;
	}
}
