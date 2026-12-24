package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.Wait;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The land of Aphélie: a road that anybody can walk, a void that gives everything back, and pieces that never fall on what somebody made. */
public class AphelionGameTest {
	/** Of blocks that can be jumped over without tools: a run, and no fall that hurts much. */
	private static final int JUMP = 3;

	/** Whether somebody can stand there, and with what under the feet. */
	private static final class Ground {
		private final AphelionShape shape;
		private final Map<Long, AphelionShape.Column> known = new HashMap<>();

		private Ground(AphelionShape shape) {
			this.shape = shape;
		}

		private AphelionShape.Column at(int x, int z) {
			return known.computeIfAbsent((long) x << 32 | z & 0xFFFFFFFFL, key -> {
				AphelionShape.Column column = new AphelionShape.Column();
				shape.column(x, z, column);
				return column;
			});
		}

		private boolean isSolid(int x, int y, int z) {
			AphelionShape.Column column = at(x, z);
			for (int piece = 0; piece < column.count; piece++) {
				if (y >= column.low[piece] && y <= column.high[piece]) {
					return true;
				}
			}
			return false;
		}

		private boolean canStand(int x, int y, int z) {
			return isSolid(x, y - 1, z) && !isSolid(x, y, z) && !isSolid(x, y + 1, z);
		}
	}

	/** Ten worlds, on foot, from the middle of the Wound to the Rift: one block up, three down, gaps of three. */
	@GameTest
	public void theRoadCanBeWalkedInEveryWorld(GameTestHelper helper) {
		for (int seed = 0; seed < 10; seed++) {
			AphelionShape shape = new AphelionShape(seed * 7_919 + 13);
			Ground ground = new Ground(shape);
			int top = ground.at(0, 0).top();
			Deque<BlockPos> next = new ArrayDeque<>();
			Map<BlockPos, BlockPos> seen = new HashMap<>();
			BlockPos start = new BlockPos(0, top + 1, 0);
			next.add(start);
			seen.put(start, start);
			BlockPos furthest = start;
			boolean arrived = false;
			while (!next.isEmpty() && !arrived && seen.size() < 600_000) {
				BlockPos here = next.poll();
				double left = Math.hypot(here.getX() - shape.riftX(), here.getZ() - shape.riftZ());
				if (left < Math.hypot(furthest.getX() - shape.riftX(), furthest.getZ() - shape.riftZ())) {
					furthest = here;
				}
				arrived = left < 3;
				for (int side = 0; side < 4; side++) {
					int wayX = (side - 1) % 2;
					int wayZ = (side - 2) % 2;
					// Only the side of the Rift matters: the rest of the Wound is wide.
					if ((here.getX() + wayX) * shape.riftX() + (here.getZ() + wayZ) * shape.riftZ() < -20_000) {
						continue;
					}
					for (int far = 1; far <= JUMP + 1; far++) {
						int x = here.getX() + wayX * far;
						int z = here.getZ() + wayZ * far;
						boolean blocked = ground.isSolid(x, here.getY() + 1, z) || far > 1 && ground.isSolid(x, here.getY() + 2, z);
						BlockPos landing = null;
						for (int up = 1; up >= -3 && landing == null; up--) {
							if (ground.canStand(x, here.getY() + up, z) && !(up == 1 && ground.isSolid(here.getX(), here.getY() + 2, here.getZ()))) {
								landing = new BlockPos(x, here.getY() + up, z);
							}
						}
						if (landing != null && seen.putIfAbsent(landing, here) == null) {
							// The Rift first: this search is not made to see everything.
							if (Math.hypot(x - shape.riftX(), z - shape.riftZ()) < left) {
								next.addFirst(landing);
							} else {
								next.addLast(landing);
							}
						}
						if (blocked || landing != null) {
							break;
						}
					}
				}
			}
			helper.assertTrue(arrived, "world " + seed + ": nobody gets further than " + furthest.toShortString() + ", the Rift is at " + (int) shape.riftX() + ", " + (int) shape.riftZ() + ", " + seen.size() + " places seen");
		}
		helper.succeed();
	}

	/** Making a chunk of it must not cost more than half as much again as one of the overworld. Both are told, for the console. */
	@GameTest(maxTicks = 100)
	public void makingThisLandIsCheap(GameTestHelper helper) {
		ServerLevel aphelion = Aphelion.level(helper.getLevel().getServer());
		AphelionShape shape = Aphelion.shape(aphelion);
		AphelionShape.Column column = new AphelionShape.Column();
		// The first time, the machine is still learning.
		long worst = 0;
		long all = 0;
		int[][] places = {{0, 0}, {13, 2}, {20, 20}, {-40, 12}, {60, -60}, {120, 5}, {-33, -90}, {5, 70}};
		for (int round = 0; round < 12; round++) {
			all = 0;
			worst = 0;
			for (int[] place : places) {
				long start = System.nanoTime();
				for (int index = 0; index < 256; index++) {
					shape.column(place[0] * 16 + (index & 15), place[1] * 16 + (index >> 4), column);
				}
				long took = System.nanoTime() - start;
				all += took;
				worst = Math.max(worst, took);
			}
		}
		Protostar.LOGGER.info("Benchmark: the shape of a chunk of Aphélie takes {} ms, {} ms for the worst of them", all / 1_000_000.0 / places.length, worst / 1_000_000.0);
		// A chunk of the overworld takes 15 to 40 ms on one core, on the machine where this was written.
		helper.assertTrue(all / places.length < 12_000_000, "the shape of a chunk takes " + all / 1_000_000.0 / places.length + " ms");
		helper.succeed();
	}

	/** A player, a cow and an item fall off the edge of the Wound: they all come back on firm ground, and only the player is hurt. */
	@GameTest(maxTicks = 2_400)
	public void theVoidGivesEverythingBack(GameTestHelper helper) {
		ServerLevel level = Aphelion.level(helper.getLevel().getServer());
		AphelionShape shape = Aphelion.shape(level);
		// A place with nothing at all, not too far from the Wound.
		AphelionShape.Column column = new AphelionShape.Column();
		BlockPos hole = null;
		for (int step = 0; step < 720 && hole == null; step++) {
			double turn = step * Math.PI / 60;
			int x = (int) (Math.cos(turn) * (236 + step / 12));
			int z = (int) (Math.sin(turn) * (236 + step / 12));
			boolean empty = true;
			for (int each = 0; each < 49 && empty; each++) {
				shape.column(x + (each % 7 - 3) * 2, z + (each / 7 - 3) * 2, column);
				empty = column.count == 0;
			}
			hole = empty ? new BlockPos(x, 60, z) : null;
		}
		helper.assertTrue(hole != null, "there must be some void around the Wound");
		BlockPos deep = hole;
		ChunkPos chunk = ChunkPos.containing(hole);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 6);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		Entity[] others = new Entity[2];
		Wait.until(helper, "the edge to wake up", 1_600, () -> level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null && level.areEntitiesLoaded(chunk.pack()), () -> {
			player.teleportTo(level, deep.getX() + 0.5, -140, deep.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
			player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
			player.hasChangedDimension();
			player.setInvulnerableTime(0);
			others[0] = EntityTypes.COW.spawn(level, deep.atY(-120), EntitySpawnReason.COMMAND);
			others[1] = new ItemEntity(level, deep.getX() + 0.5, -110, deep.getZ() + 0.5, new ItemStack(Items.NETHER_STAR), 0, 0, 0);
			level.addFreshEntity(others[1]);
		});
		Wait.until(helper, "all of them back in the sky", 2_000, () -> others[0] != null && player.getY() > 0 && others[0].getY() > 0 && others[1].getY() > 0, () -> {
			for (Entity entity : new Entity[] {player, others[0], others[1]}) {
				helper.assertTrue(entity.isAlive() && entity.getY() < 390, "what falls must come back: " + entity);
				shape.column(entity.getBlockX(), entity.getBlockZ(), column);
				helper.assertTrue(column.count > 0, "there must be ground under " + entity);
			}
			helper.assertTrue(player.getHealth() == 12 && ((net.minecraft.world.entity.LivingEntity) others[0]).getHealth() == 10, "only the player is hurt: " + player.getHealth());
			others[0].discard();
			others[1].discard();
			level.getServer().getPlayerList().remove(player);
			level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 6);
			helper.succeed();
		});
	}

	/** It falls on bare land, and nowhere near a plank, a chest or a mountain that was given back. */
	@GameTest(maxTicks = 2_400)
	public void debrisOnlyFallsOnBareLand(GameTestHelper helper) {
		ServerLevel level = Aphelion.level(helper.getLevel().getServer());
		// Every run has its own place: the last one left a crater, which counts as somebody's.
		AphelionShape shape = Aphelion.shape(level);
		AphelionShape.Column column = new AphelionShape.Column();
		net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create();
		int x = 0;
		int z = 0;
		for (int attempt = 0; attempt < 20_000; attempt++) {
			x = random.nextInt(8_000) - 4_000;
			z = random.nextInt(8_000) - 4_000;
			shape.column(x, z, column);
			// Never close to the road nor to the Rift, where something always stands: this test is about bare land.
			double rift = Math.hypot(shape.riftX(), shape.riftZ());
			double along = (x * shape.riftX() + z * shape.riftZ()) / rift;
			double beside = Math.abs(x * shape.riftZ() - z * shape.riftX()) / rift;
			if (column.count > 0 && column.kind[0] == AphelionShape.Kind.SLAB && column.top() < 200 && Math.hypot(x, z) > 600 && (beside > 400 || along < -400 || along > rift + 700)) {
				break;
			}
		}
		BlockPos place = new BlockPos(x, column.top(), z);
		ChunkPos chunk = ChunkPos.containing(place);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 3);
		Wait.until(helper, "the slab to wake up", 2_000, () -> {
			for (int each = 0; each < 25; each++) {
				if (level.getChunkSource().getChunkNow(chunk.x() + each % 5 - 2, chunk.z() + each / 5 - 2) == null) {
					return false;
				}
			}
			return true;
		}, () -> {
			helper.assertTrue(place.equals(DebrisRain.target(level, place.getX(), place.getZ(), 5)), "bare land is a target");
			BlockPos far = place.offset(DebrisRain.CLEAR + 4, 3, 0);
			level.setBlock(far, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
			helper.assertTrue(DebrisRain.target(level, place.getX(), place.getZ(), 5) == null, "one plank is enough to be left alone");
			level.setBlock(far, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			helper.assertTrue(DebrisRain.target(level, place.getX(), place.getZ(), 5) != null, "and the plank is gone");
			level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 3);
			helper.succeed();
		});
	}

	/** What the generator made is what the numbers say: the rain, the void and the Rift all count on it. */
	@GameTest(maxTicks = 1_200)
	public void theLandIsWhatItsNumbersSay(GameTestHelper helper) {
		ServerLevel level = Aphelion.level(helper.getLevel().getServer());
		AphelionShape shape = Aphelion.shape(level);
		BlockPos rift = Rift.foot(level);
		ChunkPos chunk = ChunkPos.containing(rift);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 1);
		Wait.until(helper, "the foot of the Rift", 1_000, () -> level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null, () -> {
			AphelionShape.Column column = new AphelionShape.Column();
			for (BlockPos pos : BlockPos.betweenClosed(chunk.getMinBlockX(), 40, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 200, chunk.getMaxBlockZ())) {
				shape.column(pos.getX(), pos.getZ(), column);
				helper.assertTrue(level.getBlockState(pos) == AphelionGenerator.natural(column, pos.getX(), pos.getY(), pos.getZ()), "at " + pos.toShortString() + " there is " + level.getBlockState(pos));
			}
			helper.assertTrue(level.getBlockState(rift).isAir() && (level.getBlockState(rift.below()).is(ModBlocks.ASH) || level.getBlockState(rift.below()).is(ModBlocks.PALE_STONE)), "somebody must be able to stand at the foot of the Rift");
			helper.assertTrue(level.getBiome(Aphelion.MIDDLE).is(Protostar.id("wound")), "the biome of the middle should be the Wound, not " + level.getBiome(Aphelion.MIDDLE));
			level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 1);
			helper.succeed();
		});
	}
}
