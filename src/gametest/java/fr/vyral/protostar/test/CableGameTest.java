package fr.vyral.protostar.test;

import fr.vyral.protostar.cable.CableBlock;
import fr.vyral.protostar.cable.CableNetwork;
import fr.vyral.protostar.cable.CableNetworks;
import fr.vyral.protostar.cable.Flow;
import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;

/** Energy only ever moves: whatever is cut, joined or saturated, the total stays the same. */
public class CableGameTest {
	private static void cables(GameTestHelper helper, int fromX, int toX, int z) {
		for (int x = fromX; x <= toX; x++) {
			helper.setBlock(x, 1, z, ModBlocks.ENERGY_CABLE);
		}
	}

	private static CableNetwork network(GameTestHelper helper, int x, int y, int z) {
		return CableNetworks.of(helper.getLevel()).networkAt(helper.absolutePos(new BlockPos(x, y, z)));
	}

	@GameTest(maxTicks = 60)
	public void cablesCarryEnergyWithoutLoss(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.FIREBOX_GENERATOR);
		cables(helper, 2, 5, 1);
		helper.setBlock(6, 1, 1, ModBlocks.ROLLER_MILL);
		FireboxGeneratorBlockEntity generator = helper.getBlockEntity(new BlockPos(1, 1, 1), FireboxGeneratorBlockEntity.class);
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(6, 1, 1), RollerMillBlockEntity.class);
		generator.energy().setAmount(3000);
		helper.onEachTick(() -> helper.assertValueEqual(3000L, generator.energy().amount() + mill.energy().amount(), "total energy"));
		helper.runAfterDelay(50, () -> {
			helper.assertValueEqual(3000L, mill.energy().amount(), "energy of the mill");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void cuttingACableStopsTheFlow(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		cables(helper, 2, 5, 1);
		helper.setBlock(6, 1, 1, ModBlocks.ROLLER_MILL);
		BatteryBlockEntity battery = helper.getBlockEntity(new BlockPos(1, 1, 1), BatteryBlockEntity.class);
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(6, 1, 1), RollerMillBlockEntity.class);
		battery.energy().setAmount(50_000);
		helper.onEachTick(() -> helper.assertValueEqual(50_000L, battery.energy().amount() + mill.energy().amount(), "total energy"));
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(mill.energy().amount() > 0, "energy should have reached the mill");
			helper.setBlock(3, 1, 1, Blocks.AIR);
			long atCut = mill.energy().amount();
			helper.runAfterDelay(20, () -> {
				helper.assertValueEqual(atCut, mill.energy().amount(), "energy of the mill after the cut");
				helper.assertTrue(network(helper, 2, 1, 1) != network(helper, 4, 1, 1), "the network should be split in two");
				cables(helper, 3, 3, 1);
				helper.runAfterDelay(10, () -> {
					helper.assertTrue(mill.energy().amount() > atCut, "energy should flow again after the repair");
					helper.assertTrue(network(helper, 2, 1, 1) == network(helper, 4, 1, 1), "the network should be whole again");
					helper.succeed();
				});
			});
		});
	}

	@GameTest(maxTicks = 60)
	public void machinesShareFairly(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		cables(helper, 2, 5, 1);
		for (int x = 3; x <= 5; x++) {
			helper.setBlock(x, 1, 2, ModBlocks.ROLLER_MILL);
		}
		// Mills touch each other but do not give energy: only the cables feed them.
		helper.getBlockEntity(new BlockPos(1, 1, 1), BatteryBlockEntity.class).energy().setAmount(6000);
		helper.runAfterDelay(50, () -> {
			long first = helper.getBlockEntity(new BlockPos(3, 1, 2), RollerMillBlockEntity.class).energy().amount();
			for (int x = 3; x <= 5; x++) {
				long amount = helper.getBlockEntity(new BlockPos(x, 1, 2), RollerMillBlockEntity.class).energy().amount();
				helper.assertTrue(Math.abs(amount - first) <= 60, "mills should be fed alike: " + first + " and " + amount);
			}
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 40)
	public void throughputIsLimitedAndLoopsAreSafe(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		// A ring of cables: energy must not be counted twice.
		cables(helper, 2, 5, 1);
		cables(helper, 2, 5, 3);
		helper.setBlock(2, 1, 2, ModBlocks.ENERGY_CABLE);
		helper.setBlock(5, 1, 2, ModBlocks.ENERGY_CABLE);
		helper.setBlock(6, 1, 1, ModBlocks.ROLLER_MILL);
		helper.setBlock(6, 1, 3, ModBlocks.COIL_FURNACE);
		BatteryBlockEntity battery = helper.getBlockEntity(new BlockPos(1, 1, 1), BatteryBlockEntity.class);
		battery.energy().setAmount(100_000);
		long[] last = {100_000};
		helper.onEachTick(() -> {
			long moved = last[0] - battery.energy().amount();
			last[0] = battery.energy().amount();
			helper.assertTrue(moved <= CableNetwork.THROUGHPUT, "one tick moved " + moved);
		});
		helper.runAfterDelay(35, helper::succeed);
	}

	@GameTest(maxTicks = 60)
	public void spareEnergyGoesToTheBattery(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.FIREBOX_GENERATOR);
		cables(helper, 2, 4, 1);
		helper.setBlock(5, 1, 1, ModBlocks.BATTERY);
		FireboxGeneratorBlockEntity generator = helper.getBlockEntity(new BlockPos(1, 1, 1), FireboxGeneratorBlockEntity.class);
		BatteryBlockEntity battery = helper.getBlockEntity(new BlockPos(5, 1, 1), BatteryBlockEntity.class);
		generator.energy().setAmount(2000);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(2000L, battery.energy().amount(), "energy of the battery");
			helper.assertValueEqual(0L, generator.energy().amount(), "energy of the generator");
		});
	}

	@GameTest(maxTicks = 60)
	public void closingASideUnplugsTheCable(GameTestHelper helper) {
		helper.setBlock(2, 1, 1, ModBlocks.ENERGY_CABLE);
		helper.setBlock(3, 1, 1, ModBlocks.ROLLER_MILL);
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(3, 1, 1), RollerMillBlockEntity.class);
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(helper.getBlockState(new BlockPos(2, 1, 1)).getValue(CableBlock.EAST), "the cable should reach the mill");
			// The mill faces north, so its west side is on the right of someone in front of it.
			mill.setFaces(mill.faces().with(RelativeSide.RIGHT, FaceMode.CLOSED));
			helper.assertFalse(helper.getBlockState(new BlockPos(2, 1, 1)).getValue(CableBlock.EAST), "the cable should let go of a closed side");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void lightSpreadsWhileEnergyFlows(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		cables(helper, 2, 5, 1);
		helper.setBlock(6, 1, 1, ModBlocks.BATTERY);
		BatteryBlockEntity source = helper.getBlockEntity(new BlockPos(1, 1, 1), BatteryBlockEntity.class);
		BatteryBlockEntity target = helper.getBlockEntity(new BlockPos(6, 1, 1), BatteryBlockEntity.class);
		source.setFaces(source.faces().with(RelativeSide.LEFT, FaceMode.OUTPUT).with(RelativeSide.RIGHT, FaceMode.OUTPUT));
		target.setFaces(target.faces().with(RelativeSide.LEFT, FaceMode.INPUT).with(RelativeSide.RIGHT, FaceMode.INPUT));
		source.energy().setAmount(100_000);
		helper.succeedWhen(() -> {
			for (int x = 2; x <= 5; x++) {
				Flow flow = helper.getBlockState(new BlockPos(x, 1, 1)).getValue(CableBlock.FLOW);
				helper.assertTrue(flow == Flow.HIGH || flow == Flow.SATURATED, "cable " + x + " should shine, it is " + flow);
			}
		});
	}

	@GameTest(maxTicks = 30)
	public void otherModsCanPushIntoACable(GameTestHelper helper) {
		cables(helper, 2, 4, 1);
		helper.setBlock(5, 1, 1, ModBlocks.ROLLER_MILL);
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(5, 1, 1), RollerMillBlockEntity.class);
		helper.runAfterDelay(5, () -> {
			EnergyStorage entrance = EnergyStorage.SIDED.find(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 1)), Direction.WEST);
			try (Transaction transaction = Transaction.openOuter()) {
				helper.assertValueEqual(CableNetwork.THROUGHPUT, entrance.insert(10_000, transaction), "energy taken in one tick");
			}
			helper.assertValueEqual(0L, mill.energy().amount(), "energy after a cancelled push");
			try (Transaction transaction = Transaction.openOuter()) {
				helper.assertValueEqual(CableNetwork.THROUGHPUT, entrance.insert(10_000, transaction), "energy taken after the cancelled push");
				transaction.commit();
			}
			helper.assertValueEqual(CableNetwork.THROUGHPUT, mill.energy().amount(), "energy of the mill");
			helper.succeed();
		});
	}

	/** What happens when the chunk of the machine loads after the chunk of the cable: no neighbour update is sent. */
	@GameTest(maxTicks = 40)
	public void machineLoadedAfterItsCableIsFound(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		cables(helper, 2, 4, 1);
		helper.setBlock(5, 1, 1, ModBlocks.ROLLER_MILL);
		helper.getBlockEntity(new BlockPos(1, 1, 1), BatteryBlockEntity.class).energy().setAmount(50_000);
		BlockPos millPos = helper.absolutePos(new BlockPos(5, 1, 1));
		helper.runAfterDelay(5, () -> {
			helper.getLevel().removeBlockEntity(millPos);
			helper.runAfterDelay(5, () -> {
				RollerMillBlockEntity late = new RollerMillBlockEntity(millPos, helper.getLevel().getBlockState(millPos));
				helper.getLevel().setBlockEntity(late);
				helper.runAfterDelay(5, () -> {
					helper.assertTrue(late.energy().amount() > 0, "the machine that came later should be fed");
					helper.succeed();
				});
			});
		});
	}
}
