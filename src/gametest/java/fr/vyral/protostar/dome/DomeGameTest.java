package fr.vyral.protostar.dome;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.command.DomeCommand;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarArena;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarStage;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The dome: it unfolds by itself, one can walk everywhere in it, it holds a star better, and it takes everything back when it goes. */
public class DomeGameTest {
	private static final int TICKET = 8;

	private static void check(GameTestHelper helper, boolean fine, String what) {
		helper.assertTrue(fine, what);
	}

	/** A whole ring, and all the land that a dome covers. */
	static StarArena open(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(arena.anchor()), TICKET);
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				level.getChunk(SectionPos.blockToSectionCoord(arena.anchor().getX()) + x, SectionPos.blockToSectionCoord(arena.anchor().getZ()) + z);
			}
		}
		sweep(arena);
		arena.ring().fillUp();
		return arena;
	}

	/** The world of the tests is kept from one run to the next. */
	private static void sweep(StarArena arena) {
		ServerLevel level = arena.level();
		BlockPos core = arena.anchor().above();
		DomeIndex.remove(level, arena.anchor());
		DomeBlueprint.PLAN.cells().stream().filter(cell -> cell.part() != DomeBlueprint.ANCHOR).forEach(cell -> level.setBlock(core.offset(cell.offset()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
		for (int side = 0; side < DomeShape.SIDES; side++) {
			for (BlockPos place : DomeWalk.places(side)) {
				if (!level.getBlockState(arena.anchor().offset(place)).isAir()) {
					level.setBlock(arena.anchor().offset(place), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
		}
	}

	static void close(StarArena arena) {
		sweep(arena);
		arena.level().getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(arena.anchor()), TICKET);
		arena.close();
	}

	private static int walkways(StarArena arena) {
		int found = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			found += (int) DomeWalk.places(side).stream().filter(place -> arena.level().getBlockState(arena.anchor().offset(place)).is(ModBlocks.WALKWAY)).count();
		}
		return found;
	}

	private static int allWalkways() {
		int all = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			all += DomeWalk.places(side).size();
		}
		return all;
	}

	/** Everything unfolds, never through what stands there already, and never in one jolt. Then it all goes away. */
	@GameTest(maxTicks = 900)
	public void theDomeUnfoldsAndTakesItsWalkwaysBack(GameTestHelper helper) {
		StarArena arena = open(helper);
		ServerLevel level = arena.level();
		BlockPos wall = arena.anchor().offset(DomeWalk.places(2).getFirst());
		level.setBlock(wall, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		check(helper, DomeBlueprint.PLAN.cells().size() == 1 + 1 + 8 * 16, "few blocks are placed by hand: " + DomeBlueprint.PLAN.cells().size());
		helper.startSequence().thenWaitUntil(() -> {
			helper.assertValueEqual(allWalkways() - 1, walkways(arena), "walkways");
			helper.assertValueEqual(DomeShape.SIDES, dome.ready(level.getGameTime()), "cannons in place");
		}).thenExecute(() -> {
			check(helper, level.getBlockState(wall).is(Blocks.OAK_PLANKS), "a block that stood there stays");
			check(helper, dome.lit() && dome.grip() == 1, "the whole dome holds");
			DomeView view = DomeIndex.of(level).at(arena.anchor());
			check(helper, view != null && view.lit() && !view.asleep() && view.rib(5, level.getGameTime()) == 1, "everybody can see it");
			// One rib less: its part of the walkways goes with it, and the socket gives back what it held.
			BlockPos socket = dome.getBlockPos().offset(DomeBlueprint.socket(3));
			level.destroyBlock(socket, true);
		}).thenExecuteAfter(1, () -> {
			BlockPos socket = dome.getBlockPos().offset(DomeBlueprint.socket(3));
			List<net.minecraft.world.entity.item.ItemEntity> dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(socket).inflate(6, 20, 6));
			for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {ModBlocks.DOME_SOCKET.asItem(), ModItems.DOME_RIB, ModItems.DOME_CANNON}) {
				helper.assertValueEqual(1, dropped.stream().filter(drop -> drop.getItem().is(item)).mapToInt(drop -> drop.getItem().getCount()).sum(), "dropped " + item);
			}
			dropped.forEach(net.minecraft.world.entity.Entity::discard);
		}).thenExecuteAfter(200, () -> {
			helper.assertValueEqual(allWalkways() - 1 - DomeWalk.places(3).size(), walkways(arena), "walkways without the third rib");
			level.destroyBlock(dome.getBlockPos(), false);
		}).thenWaitUntil(() -> {
			helper.assertValueEqual(0, walkways(arena), "walkways without a console");
			helper.assertValueEqual(0, DomeIndex.of(level).leftovers(arena.anchor()), "leftovers");
		}).thenExecute(() -> {
			check(helper, DomeIndex.of(level).at(arena.anchor()) == null, "nobody sees it any more");
			check(helper, level.getBlockState(wall).is(Blocks.OAK_PLANKS), "what is not a walkway is not taken back");
			level.setBlock(wall, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			close(arena);
		}).thenSucceed();
	}

	/** Its console laying the walkways, then at rest: the median of many ticks, whatever the rest of the computer does. */
	@GameTest(maxTicks = 200)
	public void aDomeCostsLittle(GameTestHelper helper) {
		StarArena arena = open(helper);
		ServerLevel level = arena.level();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		helper.startSequence().thenExecuteAfter(4, () -> {
			dome.ripen(level);
			double laying = median(dome, level, 61);
			for (int tick = 0; tick < 400; tick++) {
				dome.serverTick(level);
			}
			double resting = median(dome, level, 61);
			Protostar.LOGGER.info("Benchmark: a dome costs {} ms per tick while it lays its {} walkways, {} ms afterwards", Math.round(laying * 1_000) / 1_000.0, allWalkways(), Math.round(resting * 1_000) / 1_000.0);
			check(helper, laying < 4, "a tick of work: " + laying + " ms");
			check(helper, resting < 0.4, "a tick at rest: " + resting + " ms");
			close(arena);
		}).thenSucceed();
	}

	private static double median(DomeCoreBlockEntity dome, ServerLevel level, int ticks) {
		double[] times = new double[ticks];
		for (int tick = 0; tick < ticks; tick++) {
			long start = System.nanoTime();
			dome.serverTick(level);
			times[tick] = (System.nanoTime() - start) / 1.0E6;
		}
		java.util.Arrays.sort(times);
		return times[ticks / 2];
	}

	/** From the ground to the highest ring by the stairs, and to every cannon, with the feet of a player and never a jump. */
	@GameTest
	public void onePlayerCanWalkEverywhere(GameTestHelper helper) {
		record Foot(int x, int z, int height) {
		}
		double cut = 0.25;
		ArrayDeque<Foot> open = new ArrayDeque<>();
		Set<Foot> known = new HashSet<>();
		// All around, on the ground.
		for (int step = 0; step < 720; step++) {
			Vec3 at = DomeShape.at(Math.toRadians(step / 2.0), 52.9, 0);
			Foot foot = new Foot((int) Math.floor(at.x / cut), (int) Math.floor(at.z / cut), 0);
			if (known.add(foot)) {
				open.add(foot);
			}
		}
		double highest = 0;
		Set<Integer> cannons = new HashSet<>();
		Set<Long> places = new HashSet<>();
		while (!open.isEmpty()) {
			Foot foot = open.poll();
			for (int[] way : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				double x = (foot.x + way[0] + 0.5) * cut;
				double z = (foot.z + way[1] + 0.5) * cut;
				for (double floor : DomeWalk.floorsAt(x, z)) {
					double here = foot.height / 1_000.0;
					Foot next = new Foot(foot.x + way[0], foot.z + way[1], (int) Math.round(floor * 1_000));
					if (Math.abs(floor - here) <= 0.6 && known.add(next)) {
						open.add(next);
						highest = Math.max(highest, floor);
						places.add(BlockPos.asLong((int) Math.floor(x + 0.5), (int) Math.floor(floor - 0.1), (int) Math.floor(z + 0.5)));
						if (Math.abs(floor - DomeShape.RINGS[DomeShape.MAIN][0] - DomeWalk.PLATE) < 0.01) {
							double angle = DomeShape.angleOf(x, z);
							int side = DomeShape.side(angle);
							if (DomeShape.between(angle, DomeShape.angle(side)) < 0.02 && Math.hypot(x, z) < DomeWalk.FOOT_NEAR) {
								cannons.add(side);
							}
						}
					}
				}
			}
		}
		check(helper, highest > DomeShape.RINGS[2][0], "the stairs lead to the highest ring, not to " + highest);
		helper.assertValueEqual(DomeShape.SIDES, cannons.size(), "cannons that one can walk to");
		for (long place : places) {
			check(helper, DomeWalk.isPlace(BlockPos.of(place)), "a floor without a block at " + BlockPos.of(place));
		}
		// The shapes really hold the feet at the height that is drawn, and nobody falls between two of them.
		int looked = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			for (BlockPos place : DomeWalk.places(side)) {
				VoxelShape shape = DomeWalk.shape(place);
				check(helper, shape != null && !shape.isEmpty() && shape.min(net.minecraft.core.Direction.Axis.Y) >= 0, "an empty shape at " + place);
				double away = Math.hypot(place.getX(), place.getZ());
				check(helper, away > 41 && away < 57, "a walkway out of its ring at " + place);
				looked++;
			}
		}
		check(helper, looked > 1_500 && looked < 7_000, "a reasonable number of blocks: " + looked);
		helper.succeed();
	}

	/** Nothing of the dome stands where the biggest giant, the disc of a hole or a base must fit, and the opening of the crown stays free. */
	@GameTest
	public void theDomeLeavesRoomForWhatItHolds(GameTestHelper helper) {
		Vec3 giant = new Vec3(0, StarBalance.height(StarStage.BLUE_GIANT, StarBalance.MOST_MASS) + 0.5, 0);
		double radius = StarBalance.radius(StarStage.BLUE_GIANT, StarBalance.MOST_MASS);
		for (double height = 0; height < 102; height += 0.5) {
			double inner = DomeShape.shell(height) - DomeShape.RIB_IN;
			check(helper, inner * inner + (height - giant.y) * (height - giant.y) > Math.pow(radius + 1, 2), "a rib touches the giant at " + height);
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			for (BlockPos place : DomeWalk.places(side)) {
				check(helper, Vec3.atCenterOf(place).subtract(0.5, 0, 0.5).distanceTo(giant) > radius + 1, "a walkway in the giant at " + place);
			}
			double barrel = DomeShape.barrel(DomeShape.cannon(side), giant, radius);
			Vec3 mouth = DomeShape.cannon(side).add(giant.subtract(DomeShape.cannon(side)).normalize().scale(barrel));
			check(helper, mouth.distanceTo(giant) > radius + 3, "a cannon touches the giant");
		}
		check(helper, DomeShape.shell(DomeShape.CROWN_HEIGHT - 3) > DomeShape.CROWN, "the ribs stop around the opening");
		check(helper, DomeShape.FEET.stream().allMatch(foot -> Math.hypot(foot.getX(), foot.getZ()) > 55), "the feet stand far from the base");
		helper.succeed();
	}

	/** What a dome is worth around a normal star: calm twice as fast, and a power cut that nobody feels. */
	@GameTest(maxTicks = 200)
	public void theDomeHoldsAStarBetter(GameTestHelper helper) {
		StarArena arena = open(helper);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity anchor = arena.core();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		helper.startSequence().thenWaitUntil(() -> helper.assertFalse(anchor.asleep() || dome.asleep(), "still asleep")).thenExecute(() -> {
			dome.ripen(level);
			anchor.bear(level).set(60, 7_500, 0.5);
			anchor.star().become(StarStage.YELLOW_DWARF);
			anchor.star().set(60, 7_500, 0.5);
			// Not a drop of energy in the anchor, and no cable.
			anchor.energy().setAmount(0);
		}).thenExecuteAfter(60, () -> {
			double gained = anchor.star().stability() - 0.5;
			double alone = 50 * StarBalance.stabilityChange(StarStage.YELLOW_DWARF, 0.5, 1, 0, false);
			check(helper, gained > 1.7 * alone, "it calms down twice as fast: " + gained + " against " + alone);
			check(helper, dome.energy().amount() < dome.energy().capacity(), "the reserve paid for it");
			helper.assertValueEqual(MachineStatus.DOME_HOLDS, dome.status(), "status");
			dome.energy().setAmount(0);
		}).thenExecuteAfter(12, () -> {
			helper.assertValueEqual(MachineStatus.DOME_DARK, dome.status(), "status without energy");
			check(helper, dome.grip() == 0, "a dark dome holds nothing");
			double before = anchor.star().stability();
			level.getServer();
			check(helper, before < 1, "it still lives");
			anchor.extinguish(level);
			close(arena);
		}).thenSucceed();
		check(helper, StarBalance.gripped(-0.1, 1) == -0.05 && StarBalance.gripped(0.1, 1) == 0.2 && StarBalance.gripped(-0.1, 0) == -0.1, "without a dome, nothing changes");
	}

	/** The shutters close one after the other, open by themselves without energy, and everything is still true after a reload. */
	@GameTest(maxTicks = 400)
	public void theShuttersObeyTheConsole(GameTestHelper helper) {
		StarArena arena = open(helper);
		ServerLevel level = arena.level();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		helper.startSequence().thenExecuteAfter(4, () -> {
			check(helper, !dome.move(level, true), "a dome that unfolds keeps its shutters open");
			dome.ripen(level);
		}).thenExecuteAfter(4, () -> check(helper, dome.move(level, true) && dome.closing(), "they close")).thenExecuteAfter(DomeShape.SHUTTING / 2, () -> {
			DomeView view = DomeIndex.of(level).at(arena.anchor());
			float first = view.shut(0, level.getGameTime());
			float last = view.shut(7, level.getGameTime());
			check(helper, first == 1 && last < 1, "one after the other: " + first + " then " + last);
		}).thenExecuteAfter(DomeShape.SHUTTING / 2 + 4, () -> {
			helper.assertValueEqual(1F, DomeIndex.of(level).at(arena.anchor()).closed(level.getGameTime()), "closed");
			CompoundTag saved = dome.saveWithFullMetadata(level.registryAccess());
			DomeCoreBlockEntity again = new DomeCoreBlockEntity(dome.getBlockPos(), dome.getBlockState());
			again.setLevel(level);
			again.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
			check(helper, again.closing() && again.ready(level.getGameTime()) == DomeShape.SIDES && again.energy().amount() == dome.energy().amount(), "the same dome after a reload");
			dome.energy().setAmount(0);
		}).thenExecuteAfter(DomeShape.SHUTTING + 6, () -> {
			check(helper, !dome.closing(), "without energy they open");
			helper.assertValueEqual(0F, DomeIndex.of(level).at(arena.anchor()).closed(level.getGameTime()), "open");
			close(arena);
		}).thenSucceed();
	}

	/** A console only stands on an anchor, and a cannon only on a rib. */
	@GameTest
	public void theOrderOfTheWorkIsClear(GameTestHelper helper) {
		BlockPos place = new BlockPos(2, 2, 2);
		helper.setBlock(place, Blocks.STONE);
		BlockState console = ModBlocks.DOME_CORE.defaultBlockState();
		check(helper, !console.canSurvive(helper.getLevel(), helper.absolutePos(place.above())), "not on a stone");
		helper.setBlock(place, ModBlocks.DOME_SOCKET);
		var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ModItems.DOME_CANNON, 2));
		helper.useBlock(place, player);
		check(helper, !helper.getBlockState(place).getValue(DomeSocketBlock.CANNON) && player.getMainHandItem().getCount() == 2, "no cannon without a rib");
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ModItems.DOME_RIB, 2));
		helper.useBlock(place, player);
		check(helper, helper.getBlockState(place).getValue(DomeSocketBlock.RIB) && player.getMainHandItem().getCount() == 1, "a rib is taken");
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ModItems.DOME_CANNON, 2));
		helper.useBlock(place, player);
		check(helper, helper.getBlockState(place).getValue(DomeSocketBlock.CANNON) && player.getMainHandItem().getCount() == 1, "then a cannon");
		helper.succeed();
	}
}
