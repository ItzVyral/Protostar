package fr.vyral.protostar.machine;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.cable.CableNetworks;
import fr.vyral.protostar.gadget.GloveBridge;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.pipe.PipeNetworks;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.Rounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;

/** Tanks and batteries that join: whatever happens, not one drop and not one unit of energy is lost or made. */
public class BankGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;
	private static final FluidVariant WATER = FluidVariant.of(Fluids.WATER);
	private static final FluidVariant HYDROGEN = FluidVariant.of(ModFluids.HYDROGEN);
	private static final FluidVariant OXYGEN = FluidVariant.of(ModFluids.OXYGEN);

	private static FluidTankBlockEntity tank(GameTestHelper helper, int x, int y, int z, FluidVariant fluid, long amount) {
		helper.setBlock(x, y, z, ModBlocks.FLUID_TANK);
		FluidTankBlockEntity tank = helper.getBlockEntity(new BlockPos(x, y, z), FluidTankBlockEntity.class);
		if (amount > 0) {
			tank.tanks().getFirst().produce(fluid, amount);
		}
		return tank;
	}

	private static BatteryBlockEntity battery(GameTestHelper helper, int x, int y, int z, long energy) {
		helper.setBlock(x, y, z, ModBlocks.BATTERY);
		BatteryBlockEntity battery = helper.getBlockEntity(new BlockPos(x, y, z), BatteryBlockEntity.class);
		battery.energy().setAmount(energy);
		return battery;
	}

	private static long own(MachineBlockEntity machine) {
		return machine.kind() == MachineKind.BATTERY ? machine.energy().amount() : machine.tanks().getFirst().amount;
	}

	private static long total(List<? extends MachineBlockEntity> machines) {
		return machines.stream().mapToLong(BankGameTest::own).sum();
	}

	/** The side of one that looks at the other, as the world counts: a test may be turned. */
	private static Direction towards(MachineBlockEntity one, MachineBlockEntity other) {
		return Direction.getApproximateNearest(Vec3.atLowerCornerOf(other.getBlockPos().subtract(one.getBlockPos())));
	}

	// ---- Joining

	/** Liquids lie at the bottom, gases and energy spread everywhere, and the total never moves. */
	@GameTest(maxTicks = 60)
	public void sharesFollowNature(GameTestHelper helper) {
		List<MachineBlockEntity> water = new ArrayList<>();
		List<MachineBlockEntity> gas = new ArrayList<>();
		List<MachineBlockEntity> light = new ArrayList<>();
		for (int y = 1; y <= 2; y++) {
			for (int x = 0; x < 2; x++) {
				water.add(tank(helper, x, y, 0, WATER, x == 0 && y == 2 ? 10 * BUCKET + 7 : 0));
				gas.add(tank(helper, x, y, 3, HYDROGEN, x == 1 && y == 1 ? 10 * BUCKET + 7 : 0));
				light.add(battery(helper, x, y, 6, x == 1 && y == 2 ? 100_003 : 0));
			}
		}
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual(10 * BUCKET + 7, total(water), "water");
			helper.assertTrue(own(water.get(0)) + own(water.get(1)) == 10 * BUCKET + 7 && Math.abs(own(water.get(0)) - own(water.get(1))) <= 1, "the water should lie in both tanks below");
			helper.assertValueEqual(10 * BUCKET + 7, total(gas), "gas");
			helper.assertValueEqual(100_003L, total(light), "energy");
			for (List<MachineBlockEntity> bank : List.of(gas, light)) {
				long most = bank.stream().mapToLong(BankGameTest::own).max().orElseThrow();
				long least = bank.stream().mapToLong(BankGameTest::own).min().orElseThrow();
				helper.assertTrue(most - least <= 1, "shares from " + least + " to " + most);
			}
			helper.assertValueEqual(4, water.getFirst().view().dial(FluidTankBlockEntity.DIAL_COUNT), "tanks in the group");
			helper.assertValueEqual(64 * BUCKET, water.getFirst().view().tanks().getFirst().capacity(), "capacity on the screen");
			helper.assertValueEqual(800_000L, light.getFirst().view().capacity(), "capacity of the batteries on the screen");
			helper.assertTrue(BankBlock.isJoined(water.getFirst().getBlockState(), Direction.UP), "the frame should open upwards");
			helper.assertFalse(BankBlock.isJoined(water.getFirst().getBlockState(), Direction.DOWN), "nobody is below");
			helper.succeed();
		});
	}

	/** Two contents never join, and an empty tank between them goes with one of them only. */
	@GameTest(maxTicks = 60)
	public void contentsNeverMix(GameTestHelper helper) {
		FluidTankBlockEntity hydrogen = tank(helper, 1, 1, 1, HYDROGEN, 4 * BUCKET);
		FluidTankBlockEntity empty = tank(helper, 2, 1, 1, HYDROGEN, 0);
		FluidTankBlockEntity oxygen = tank(helper, 3, 1, 1, OXYGEN, 5 * BUCKET);
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual(4 * BUCKET, total(hydrogen.sharing()), "hydrogen");
			helper.assertValueEqual(5 * BUCKET, total(oxygen.sharing()), "oxygen");
			helper.assertTrue(empty.sharing().size() == 2 && !hydrogen.sharing().contains(oxygen), "the empty one should join exactly one of them");
			try (Transaction transaction = Transaction.openOuter()) {
				helper.assertValueEqual(0L, hydrogen.fluidsFrom(Direction.UP).insert(OXYGEN, BUCKET, transaction), "oxygen accepted by hydrogen");
				transaction.commit();
			}
			helper.succeed();
		});
	}

	/** A tank that runs dry next to another content keeps its place: a factory must not fill it with something else. Also after a restart. */
	@GameTest(maxTicks = 60)
	public void runningDryChangesNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		FluidTankBlockEntity water = tank(helper, 1, 1, 1, WATER, 3 * BUCKET);
		FluidTankBlockEntity hydrogen = tank(helper, 2, 1, 1, HYDROGEN, 4 * BUCKET);
		helper.runAfterDelay(8, () -> {
			water.tanks().getFirst().consume(Long.MAX_VALUE);
			helper.assertTrue(water.saveWithoutMetadata(level.registryAccess()).contains("settled"), "it should remember its place");
			Banks.left(level, water);
			Banks.left(level, hydrogen);
			Banks.appeared(level, hydrogen);
			Banks.appeared(level, water);
		});
		helper.runAfterDelay(16, () -> {
			helper.assertValueEqual(1, water.sharing().size(), "the dry tank is alone");
			helper.assertValueEqual(4 * BUCKET, own(hydrogen), "hydrogen");
			water.tanks().getFirst().produce(HYDROGEN, BUCKET);
		});
		helper.runAfterDelay(26, () -> {
			helper.assertValueEqual(2, water.sharing().size(), "with the same content they join");
			helper.assertValueEqual(5 * BUCKET, own(water) + own(hydrogen), "hydrogen of both");
			helper.succeed();
		});
	}

	// ---- What comes and goes

	/** Whatever block is touched, the whole group answers. What is cancelled never happened. */
	@GameTest(maxTicks = 60)
	public void anyBlockSpeaksForAll(GameTestHelper helper) {
		FluidTankBlockEntity first = tank(helper, 1, 1, 1, HYDROGEN, 15 * BUCKET);
		FluidTankBlockEntity last = tank(helper, 2, 1, 1, HYDROGEN, 0);
		BatteryBlockEntity left = battery(helper, 1, 1, 4, 200_000);
		BatteryBlockEntity right = battery(helper, 2, 1, 4, 0);
		helper.runAfterDelay(8, () -> {
			long[] before = {own(first), own(last), own(left), own(right)};
			try (Transaction transaction = Transaction.openOuter()) {
				helper.assertValueEqual(17 * BUCKET, last.fluidsFrom(Direction.UP).insert(HYDROGEN, 100 * BUCKET, transaction), "what still fits in both");
				helper.assertValueEqual(32 * BUCKET, first.fluidsFrom(Direction.UP).extract(HYDROGEN, 100 * BUCKET, transaction), "what both give");
				helper.assertValueEqual(320L, right.energyFrom(Direction.UP).extract(5_000, transaction), "energy given at once");
			}
			helper.assertTrue(Arrays.equals(before, new long[] {own(first), own(last), own(left), own(right)}), "a cancelled transfer left something behind");
			ItemStack jetpack = new ItemStack(ModItems.JETPACK);
			long fuel = 0;
			for (MachineBlockEntity source : last.sharing()) {
				fuel += JetpackItem.refuel(jetpack, source.tanks().getFirst());
			}
			helper.assertValueEqual(8 * BUCKET, fuel, "fuel taken from both tanks");
			helper.assertValueEqual(7 * BUCKET, own(first) + own(last), "hydrogen left");
			helper.succeed();
		});
	}

	/** A network that touches a group in four places serves it once, and reaches all of it. */
	@GameTest(maxTicks = 300)
	public void aNetworkCountsAGroupOnce(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		List<MachineBlockEntity> tanks = new ArrayList<>();
		List<MachineBlockEntity> batteries = new ArrayList<>();
		for (int x = 1; x <= 4; x++) {
			tanks.add(tank(helper, x, 1, 1, HYDROGEN, 0));
			helper.setBlock(x, 1, 2, ModBlocks.FLUID_PIPE);
			batteries.add(battery(helper, x, 1, 5, 0));
			helper.setBlock(x, 1, 6, ModBlocks.ENERGY_CABLE);
		}
		// Alone at the end of the pipes and of the cables, and only allowed to give.
		FluidTankBlockEntity source = tank(helper, 5, 1, 2, HYDROGEN, 16 * BUCKET);
		source.setFaces(allOutput());
		BatteryBlockEntity giver = battery(helper, 5, 1, 6, 200_000);
		giver.setFaces(allOutput());
		helper.onEachTick(() -> {
			helper.assertValueEqual(16 * BUCKET, total(tanks) + own(source), "hydrogen everywhere");
			helper.assertValueEqual(200_000L, total(batteries) + own(giver), "energy everywhere");
		});
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(2, PipeNetworks.of(level).networkAt(helper.absolutePos(new BlockPos(1, 1, 2))).touched().size(), "tanks seen by the pipes");
			helper.assertValueEqual(2, CableNetworks.of(level).networkAt(helper.absolutePos(new BlockPos(1, 1, 6))).touched().size(), "batteries seen by the cables");
		});
		helper.runAfterDelay(240, () -> {
			helper.assertTrue(total(tanks) > 0 && Math.abs(own(tanks.getFirst()) - own(tanks.getLast())) <= BUCKET, "shares of " + own(tanks.getFirst()) + " and " + own(tanks.getLast()));
			helper.assertTrue(own(batteries.getLast()) > 5_000 && own(batteries.getFirst()) > 5_000, "the ends only hold " + own(batteries.getFirst()) + " and " + own(batteries.getLast()));
			helper.succeed();
		});
	}

	private static FaceLayout allOutput() {
		FaceLayout layout = FaceLayout.OPEN;
		for (RelativeSide side : RelativeSide.values()) {
			layout = layout.with(side, FaceMode.OUTPUT);
		}
		return layout;
	}

	// ---- Leaving

	/** Broken, carried away or asleep: a block leaves with its own share, and the others keep theirs. */
	@GameTest(maxTicks = 160)
	public void eachOneLeavesWithItsShare(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		List<MachineBlockEntity> tanks = new ArrayList<>();
		for (int x = 1; x <= 5; x++) {
			helper.setBlock(x, 0, 3, Blocks.STONE);
			tanks.add(tank(helper, x, 1, 3, HYDROGEN, x == 3 ? 16 * BUCKET - 3 : 0));
		}
		long all = 16 * BUCKET - 3;
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		LiftedBlockEntity[] lifted = new LiftedBlockEntity[1];
		helper.runAfterDelay(8, () -> {
			// Asleep: it is no longer there, and nothing moves from it.
			MachineBlockEntity sleeper = tanks.get(4);
			long share = own(sleeper);
			helper.assertTrue(share > 3 * BUCKET, "the last one should have its part");
			Banks.left(level, sleeper);
			try (Transaction transaction = Transaction.openOuter()) {
				tanks.getFirst().fluidsFrom(Direction.UP).extract(HYDROGEN, 100 * BUCKET, transaction);
				helper.assertValueEqual(share, own(sleeper), "share of the one that sleeps");
			}
			Banks.appeared(level, sleeper);
		});
		helper.runAfterDelay(16, () -> {
			helper.assertValueEqual(5, tanks.getFirst().sharing().size(), "all together again");
			helper.assertValueEqual(all, total(tanks), "hydrogen after a nap");
			// Broken in the middle: two groups, and an item.
			level.destroyBlock(helper.absolutePos(new BlockPos(3, 1, 3)), true);
		});
		helper.runAfterDelay(24, () -> {
			helper.assertValueEqual(2, tanks.getFirst().sharing().size(), "the first group");
			helper.assertValueEqual(all, total(List.of(tanks.get(0), tanks.get(1), tanks.get(3), tanks.get(4))) + dropped(helper), "hydrogen after a block was broken");
			lifted[0] = GloveBridge.lift(player, helper.absolutePos(new BlockPos(5, 1, 3)));
			helper.assertTrue(lifted[0] != null, "the glove should take it");
			for (Direction side : Direction.values()) {
				helper.assertFalse(BankBlock.isJoined(lifted[0].state(), side), "it should look whole in the air");
			}
			GloveBridge.letGo(lifted[0]);
		});
		helper.runAfterDelay(110, () -> {
			level.getServer().getPlayerList().remove(player);
			long standing = 0;
			for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(7, 4, 7))) {
				if (level.getBlockEntity(helper.absolutePos(pos)) instanceof FluidTankBlockEntity tank) {
					standing += own(tank);
				}
			}
			helper.assertTrue(lifted[0].isRemoved(), "it has not landed");
			helper.assertValueEqual(all, standing + dropped(helper), "hydrogen after a flight");
			helper.succeed();
		});
	}

	private static long dropped(GameTestHelper helper) {
		return helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).filter(stack -> stack.has(ModComponents.MACHINE_MEMORY))
				.mapToLong(stack -> stack.get(ModComponents.MACHINE_MEMORY).tanks().stream().mapToLong(MachineTank.Content::amount).sum() * stack.getCount()).sum();
	}

	@GameTest(maxTicks = 60)
	public void anExplosionLosesNothing(GameTestHelper helper) {
		List<MachineBlockEntity> batteries = new ArrayList<>();
		for (int x = 2; x <= 4; x++) {
			for (int y = 1; y <= 2; y++) {
				batteries.add(battery(helper, x, y, 3, x * 10_000 + y));
			}
		}
		long all = total(batteries);
		helper.runAfterDelay(8, () -> {
			Vec3 middle = Vec3.atCenterOf(helper.absolutePos(new BlockPos(3, 2, 4)));
			helper.getLevel().explode(null, middle.x, middle.y, middle.z, 6, Level.ExplosionInteraction.TNT);
			long left = batteries.stream().filter(battery -> !battery.isRemoved()).mapToLong(BankGameTest::own).sum();
			long items = helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).mapToLong(stack -> stack.getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L) * stack.getCount()).sum();
			helper.assertTrue(items > 0, "the explosion broke nothing");
			helper.assertValueEqual(all, left + items, "energy after the explosion");
			helper.succeed();
		});
	}

	/** Without its module, a full tank keeps what is too much, wherever the group puts it. */
	@GameTest(maxTicks = 60)
	public void aModuleTakenAwayLosesNothing(GameTestHelper helper) {
		FluidTankBlockEntity first = tank(helper, 1, 1, 1, WATER, 0);
		FluidTankBlockEntity second = tank(helper, 2, 1, 1, WATER, 0);
		first.modules().setItem(0, new ItemStack(ModItems.MODULES.get(UpgradeType.CAPACITY)));
		first.tanks().getFirst().produce(WATER, 32 * BUCKET);
		second.tanks().getFirst().produce(WATER, 16 * BUCKET);
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual(48 * BUCKET, first.view().tanks().getFirst().capacity(), "capacity with the module");
			first.modules().setItem(0, ItemStack.EMPTY);
		});
		helper.runAfterDelay(16, () -> {
			helper.assertValueEqual(48 * BUCKET, own(first) + own(second), "water without the module");
			helper.assertValueEqual(own(first), own(second), "shares");
			helper.succeed();
		});
	}

	// ---- The wrench

	@GameTest(maxTicks = 60)
	public void theWrenchPartsAndJoins(GameTestHelper helper) {
		BatteryBlockEntity left = battery(helper, 2, 1, 2, 1_000);
		BatteryBlockEntity right = battery(helper, 3, 1, 2, 3_001);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TUNING_WRENCH));
		BlockPos pos = left.getBlockPos();
		Direction neighbour = towards(left, right);
		Direction front = neighbour.getClockWise();
		Vec3 edge = Vec3.atCenterOf(pos).add(neighbour.getUnitVec3().scale(0.4)).add(front.getUnitVec3().scale(0.37));
		Runnable click = () -> player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(edge, front, pos, false)));
		helper.runAfterDelay(8, () -> {
			helper.assertValueEqual(2, left.sharing().size(), "joined at first");
			click.run();
		});
		helper.runAfterDelay(16, () -> {
			helper.assertValueEqual(1, left.sharing().size(), "apart after a click");
			helper.assertFalse(BankBlock.isJoined(left.getBlockState(), neighbour), "the frame should be back");
			click.run();
		});
		helper.runAfterDelay(24, () -> {
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.assertValueEqual(2, left.sharing().size(), "joined again");
			helper.assertValueEqual(4_001L, own(left) + own(right), "energy");
			helper.succeed();
		});
	}

	// ---- Big ones

	/** 512 at most, built in a moment, and hundreds of them cost next to nothing. */
	@GameTest(maxTicks = 200)
	public void bigGroupsStayCheap(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos corner = helper.absolutePos(BlockPos.ZERO).above(100);
		List<MachineBlockEntity> tanks = cube(level, corner, ModBlocks.FLUID_TANK);
		List<MachineBlockEntity> batteries = cube(level, corner.above(12), ModBlocks.BATTERY);
		tanks.getFirst().tanks().getFirst().produce(WATER, 16 * BUCKET);
		batteries.getFirst().energy().setAmount(150_001);
		helper.runAfterDelay(4, () -> level.setBlock(corner.offset(8, 0, 0), ModBlocks.FLUID_TANK.defaultBlockState(), Block.UPDATE_ALL));
		helper.runAfterDelay(10, () -> {
			MachineBlockEntity extra = (MachineBlockEntity) level.getBlockEntity(corner.offset(8, 0, 0));
			helper.assertValueEqual(Bank.MOST, batteries.getFirst().sharing().size(), "batteries in the group");
			helper.assertValueEqual(Bank.MOST, tanks.getFirst().sharing().size(), "tanks in the group");
			helper.assertValueEqual(1, extra.sharing().size(), "the one too many");
			helper.assertValueEqual(1, extra.view().dial(FluidTankBlockEntity.DIAL_LIMITED), "it should say why it is alone");
			helper.assertValueEqual(16 * BUCKET, total(tanks), "water");
			double[] building = new double[7];
			for (int time = 0; time < building.length; time++) {
				batteries.getFirst().meetAgain();
				long start = System.nanoTime();
				Banks.adoptNow(level);
				building[time] = (System.nanoTime() - start) / 1e6;
			}
			Arrays.sort(building);
			List<MachineBlockEntity> all = new ArrayList<>(tanks);
			all.addAll(batteries);
			long[] ticking = new long[150];
			for (int tick = 0; tick < 300; tick++) {
				// Something comes in at each tick, as in a real factory.
				batteries.get(tick).energy().produce(40);
				tanks.get(tick).tanks().getFirst().produce(WATER, 810);
				long start = System.nanoTime();
				all.forEach(machine -> machine.serverTick(level));
				if (tick % 4 == 0) {
					Banks.levelNow(level);
				}
				if (tick >= 150) {
					ticking[tick - 150] = System.nanoTime() - start;
				}
			}
			double tickMs = Rounds.median(ticking);
			double builtMs = building[building.length / 2];
			Protostar.LOGGER.info("Benchmark: 1024 joined tanks and batteries {} ms per tick, a group of 512 built in {} ms", String.format("%.3f", tickMs), String.format("%.2f", builtMs));
			helper.assertValueEqual(150_001L + 300 * 40, total(batteries), "energy");
			for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(8, 20, 8))) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			helper.assertTrue(builtMs < 5, "building took " + builtMs + " ms");
			helper.assertTrue(tickMs < 0.3, "one tick took " + tickMs + " ms");
			helper.succeed();
		});
	}

	private static List<MachineBlockEntity> cube(ServerLevel level, BlockPos corner, Block block) {
		List<MachineBlockEntity> machines = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(7, 7, 7))) {
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
			machines.add((MachineBlockEntity) level.getBlockEntity(pos));
		}
		return machines;
	}
}
