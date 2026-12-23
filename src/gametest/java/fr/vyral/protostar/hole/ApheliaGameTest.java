package fr.vyral.protostar.hole;

import com.mojang.serialization.Lifecycle;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.AphelionShape;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.Wait;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The ways in and out of Aphélie, and everything that comes out of its white holes. The land itself is in {@code AphelionGameTest}. */
public class ApheliaGameTest {
	/** The game asks for a backup, or for a confirmation, before it opens a world that is not "stable". */
	@GameTest
	public void theNewWorldComesWithoutAnyWarning(GameTestHelper helper) {
		helper.assertTrue(Aphelion.level(helper.getLevel().getServer()) != null, "Aphélie is missing from this world");
		// The flat Nether of the tests is not stable by itself: only ours is looked at here, and a whole world in ApheliaClientGameTest.
		Lifecycle ours = helper.getLevel().getServer().registryAccess().lookupOrThrow(Registries.LEVEL_STEM).registrationInfo(ResourceKey.create(Registries.LEVEL_STEM, Aphelion.LEVEL.identifier())).orElseThrow().lifecycle();
		helper.assertTrue(ours == Lifecycle.stable(), "the game would call this world experimental: " + ours);
		helper.succeed();
	}

	/** The biggest hole eats 690,000 blocks: one side of the ring takes most of them, and there is always more room above. */
	@GameTest
	public void theMountainsHoldTheBiggestMeal(GameTestHelper helper) {
		AphelionShape shape = new AphelionShape(12_345);
		for (int slot : new int[] {0, 3, 7}) {
			long room = 0;
			Set<ChunkPos> seen = new HashSet<>();
			for (ChunkPos chunk : Ramparts.chunks(slot, 0)) {
				helper.assertTrue(seen.add(chunk), "a chunk comes twice");
				for (int column = 0; column < 256; column++) {
					int x = chunk.getMinBlockX() + (column & 15);
					int z = chunk.getMinBlockZ() + (column >> 4);
					int height = Ramparts.height(shape, slot, 0, x, z);
					helper.assertTrue(height == 0 || Math.hypot(x, z) > Aphelia.RADIUS, "the plain must stay free");
					room += height;
				}
			}
			Protostar.LOGGER.info("The side {} of the ring holds {} blocks in its first round, in {} chunks", slot, room, seen.size());
			helper.assertTrue(room * 3 > 690_000, "one side of the ring only holds " + room + " blocks at first");
		}
		for (int out = Aphelia.RADIUS; out < 200; out++) {
			int x = (int) Math.round(shape.riftX() / AphelionShape.RIFT_AWAY * out);
			int z = (int) Math.round(shape.riftZ() / AphelionShape.RIFT_AWAY * out);
			for (int slot = 0; slot < 18; slot++) {
				helper.assertTrue(Ramparts.height(shape, slot, 0, x, z) == 0, "the way to the Rift must stay open at " + out);
			}
		}
		helper.succeed();
	}

	/**
	 * The whole way: a piece of a base goes in, and comes out in the other world, without anybody to load anything there. That world falls asleep
	 * after fifteen seconds without players: the white hole must keep it awake. The ticks of a test fly, making new land does not.
	 */
	@GameTest(maxTicks = 60_000)
	public void whatGoesInComesOutInAphelie(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerLevel aphelion = Aphelion.level(level.getServer());
		HoleArena arena = new HoleArena(level);
		Aphelia aphelia = Aphelia.of(level.getServer());
		int[] state = {0};
		UUID[] hole = new UUID[1];
		String[] verdict = new String[1];
		// What the white hole has already put on the ground, seen before that ground falls asleep.
		int[] found = new int[3];
		int ground = 900;
		String shard = "shard " + RandomSource.create().nextInt();
		helper.succeedWhen(() -> {
			if (state[0] == 0) {
				helper.assertTrue(arena.ready(), "the arena is not awake yet");
				arena.wipe();
				for (int index = 0; index < ground; index++) {
					arena.set(arena.middle.offset(index % 25 - 12, -1 - index / 625, index / 25 % 25 - 12), (index % 2 == 0 ? Blocks.PRISMARINE : Blocks.PURPUR_BLOCK).defaultBlockState());
				}
				arena.set(arena.middle, Blocks.BARREL.defaultBlockState());
				((Container) level.getBlockEntity(arena.middle)).setItem(5, new ItemStack(Items.DIAMOND, 21));
				EntityTypes.MOOSHROOM.spawn(level, arena.middle.offset(4, 0, 0), EntitySpawnReason.COMMAND).setCustomName(Component.literal(shard));
				for (int item = 0; item < 30; item++) {
					ItemStack stack = new ItemStack(Items.ECHO_SHARD, 2);
					stack.set(DataComponents.CUSTOM_NAME, Component.literal(shard + " " + item));
					level.addFreshEntity(new ItemEntity(level, arena.middle.getX() - 4 + item * 0.2, arena.middle.getY() + 0.2, arena.middle.getZ() + 4.5, stack, 0, 0, 0));
				}
				Set<UUID> known = new HashSet<>(aphelia.mouths().stream().map(Aphelia.Mouth::hole).toList());
				long eaten = WhiteHoles.swallow(level, arena.middle.offset(-13, -3, -13), arena.middle.offset(13, 5, 13));
				helper.assertTrue(eaten == ground + 32, "everything should be in the ledger, not " + eaten);
				helper.assertTrue(arena.inventory().isEmpty(), "nothing should be left behind: " + arena.inventory());
				hole[0] = aphelia.mouths().stream().map(Aphelia.Mouth::hole).filter(one -> !known.contains(one)).findFirst().orElseThrow();
				state[0] = 1;
			}
			Ledger ledger = Ledgers.of(hole[0]);
			helper.assertTrue(verdict[0] == null, verdict[0] == null ? "" : verdict[0]);
			for (Ledger.Flight flight : ledger.flights()) {
				boolean settled = ledger.thing(flight.from) == null ? ledger.isSettled(flight.from) : ledger.thing(flight.from).settled;
				if (!settled) {
					verdict[0] = "the number " + flight.from + " came out before the place it left was saved";
				}
			}
			helper.assertTrue(ledger.waiting() == 0, "still in the ledger: " + ledger.waiting());
			// The land that it built, and what fell around the foot of the mouth.
			java.util.Arrays.fill(found, 0);
			Vec3 exit = Aphelia.exit(aphelia.mouth(hole[0]).slot());
			int range = 14;
			for (int x = -range; x <= range; x++) {
				for (int z = -range; z <= range; z++) {
					LevelChunk there = aphelion.getChunkSource().getChunkNow(x, z);
					if (there == null) {
						continue;
					}
					for (var entity : there.getBlockEntities().values()) {
						if (entity instanceof Container container) {
							for (int slot = 0; slot < container.getContainerSize(); slot++) {
								ItemStack stack = container.getItem(slot);
								found[0] += stack.is(Items.ECHO_SHARD) && stack.getHoverName().getString().startsWith(shard) ? stack.getCount() : 0;
								found[1] += stack.is(Items.DIAMOND) ? stack.getCount() : 0;
							}
						}
					}
					for (BlockPos pos : BlockPos.betweenClosed(x * 16, 40, z * 16, x * 16 + 15, 200, z * 16 + 15)) {
						BlockState block = there.getBlockState(pos);
						found[2] += block.is(Blocks.PRISMARINE) || block.is(Blocks.PURPUR_BLOCK) ? 1 : 0;
					}
				}
			}
			List<Entity> cows = aphelion.getEntities((Entity) null, new AABB(exit, exit).inflate(90), entity -> entity.is(EntityTypes.MOOSHROOM) && entity.getName().getString().equals(shard));
			// The world of the tests is kept: the runs before this one have left their blocks there too.
			if (cows.size() != 1 || found[1] < 21 || found[0] != 60 || found[2] < ground) {
				verdict[0] = "one mooshroom, 21 diamonds, 60 shards and " + ground + " blocks should be there, not " + cows + ", " + found[1] + ", " + found[0] + " and " + found[2];
			}
			helper.assertTrue(verdict[0] == null, verdict[0] == null ? "" : verdict[0]);
			cows.forEach(Entity::discard);
			aphelia.close(aphelia.mouth(hole[0]));
			arena.close();
		});
	}

	/** In by a scar, out by the Rift, back near the scar. A thread sews it, but not while something still waits on the other side. */
	@GameTest(maxTicks = 1_200)
	public void aScarLeadsThereAndTheRiftLeadsBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerLevel aphelion = Aphelion.level(level.getServer());
		Aphelia aphelia = Aphelia.of(level.getServer());
		BlockPos foot = new BlockPos(-2_000, 0, 7_000);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(foot), 3);
		level.getChunk(foot.getX() >> 4, foot.getZ() >> 4);
		BlockPos place = foot.atY(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, foot.getX(), foot.getZ()));
		UUID hole = UUID.randomUUID();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(place.getX() + 8.5, place.getY(), place.getZ() + 0.5);
		Scars.cut(level, hole, place);
		Ledger ledger = WhiteHoles.ledger(level, hole);
		WhiteHoles.SHUT.add(hole);
		helper.assertTrue(ledger != null && ledger.eatPlain(ChunkPos.containing(place), List.of(new Ledger.Cell(place, Blocks.STONE.defaultBlockState(), null))) > 0, "the ledger should take a stone");
		Wait.after(helper, 80, () -> player.snapTo(place.getX() + 0.5, place.getY(), place.getZ() + 0.5));
		Wait.until(helper, "the crossing", 400, () -> player.level() == aphelion, () -> {
			helper.assertTrue(player.position().distanceTo(Aphelia.exit(0)) < 160 && aphelion.noCollision(player), "the player should float over the Wound, not at " + player.position());
			helper.assertTrue(GlobalPos.of(level.dimension(), place).equals(player.getAttached(Crossing.CAME_BY)), "they should remember where they came from");
			boolean compass = player.getInventory().contains(stack -> stack.is(Items.COMPASS) && stack.get(DataComponents.LODESTONE_TRACKER).target().equals(java.util.Optional.of(GlobalPos.of(Aphelion.LEVEL, Rift.foot(aphelion)))));
			helper.assertTrue(compass, "the compass should show the Rift");
			player.snapTo(Vec3.atBottomCenterOf(Rift.foot(aphelion)));
		});
		Wait.until(helper, "the way back", 800, () -> player.level() == level && player.getAttached(Crossing.CAME_BY) == null, () -> {
			double away = player.position().distanceTo(Vec3.atBottomCenterOf(place));
			helper.assertTrue(away > 4 && away < 40 && level.noCollision(player) && !level.getBlockState(player.blockPosition().below()).isAir(), "the player should stand near the scar, not at " + player.position());
			// It is a little further than the arm: come closer, and look at it.
			player.snapTo(place.getX() + 3.5, place.getY(), place.getZ() + 0.5, 90, 0);
			Component refused = Scars.sew(player);
			helper.assertTrue(refused != null && aphelia.scars().stream().anyMatch(scar -> scar.hole().equals(hole)), "a stone still waits there: " + refused);
			long[] row = ledger.plainRow(0, 1);
			ledger.cancel(row[0], row[1]);
			Scars.sew(player);
			helper.assertTrue(aphelia.scars().stream().noneMatch(scar -> scar.hole().equals(hole)), "nothing holds it open any more");
			helper.assertTrue(Scars.sew(player) == null, "there is nothing left to sew");
			WhiteHoles.SHUT.remove(hole);
			Ledgers.retire(hole);
			level.getServer().getPlayerList().remove(player);
			level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(foot), 3);
			helper.succeed();
		});
	}
}
