package fr.vyral.protostar.cable;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineTank;
import fr.vyral.protostar.pipe.PipeNetwork;
import fr.vyral.protostar.pipe.PipeNetworks;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.Rounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

/** The budget of the mod: 200 machines, 2000 cables and 2000 pipes, all busy, in less than 5 ms per tick. */
public class FactoryBenchmarkGameTest {
	private static final int SIDE = 45;
	private static final int MACHINES = 200;
	private static final int WARM_UP = 150;
	private static final int MEASURED = 150;
	private static final double BUDGET_MS = 5;

	@GameTest(maxTicks = 100)
	public void bigFactoryStaysWithinBudget(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos corner = helper.absolutePos(BlockPos.ZERO).above(120);
		List<MachineBlockEntity> machines = new ArrayList<>();
		for (int x = 0; x < SIDE; x++) {
			for (int z = 0; z < SIDE; z++) {
				level.setBlock(corner.offset(x, 0, z), ModBlocks.ENERGY_CABLE.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(corner.offset(x, 2, z), ModBlocks.FLUID_PIPE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		for (int index = 0; index < MACHINES; index++) {
			BlockPos pos = corner.offset(index * 2 % SIDE, 1, index * 2 / SIDE * 4);
			Block block = switch (index % 10) {
				case 0, 1, 2 -> ModBlocks.FIREBOX_GENERATOR;
				case 3 -> ModBlocks.BATTERY;
				case 4, 5 -> ModBlocks.COIL_FURNACE;
				case 6 -> ModBlocks.ELECTROLYZER;
				case 7 -> ModBlocks.FLUID_TANK;
				default -> ModBlocks.ROLLER_MILL;
			};
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
			machines.add((MachineBlockEntity) level.getBlockEntity(pos));
			// One tank in two feeds the electrolyzers, the others receive their gases.
			if (index % 20 == 7) {
				machines.getLast().tanks().getFirst().produce(FluidVariant.of(Fluids.WATER), FluidConstants.BUCKET);
			}
		}
		var networks = CableNetworks.of(level);
		var pipeNetworks = PipeNetworks.of(level);

		long start = System.nanoTime();
		networks.adoptOrphans();
		pipeNetworks.adoptOrphans();
		double building = (System.nanoTime() - start) / 1e6;
		// Only these two networks are ticked by hand: the other tests run in the same world.
		CableNetwork network = networks.networkAt(corner);
		PipeNetwork pipes = pipeNetworks.networkAt(corner.above(2));
		helper.assertValueEqual(SIDE * SIDE, network.members().size(), "cables in the network");
		helper.assertValueEqual(SIDE * SIDE, pipes.members().size(), "pipes in the network");

		for (int tick = 0; tick < WARM_UP; tick++) {
			keepBusy(machines);
			tick(level, network, pipes, machines);
		}
		long[] machineTime = new long[MEASURED];
		long[] cableTime = new long[MEASURED];
		long[] pipeTime = new long[MEASURED];
		for (int tick = 0; tick < MEASURED; tick++) {
			keepBusy(machines);
			long begin = System.nanoTime();
			machines.forEach(machine -> machine.serverTick(level));
			long middle = System.nanoTime();
			network.tick();
			machineTime[tick] = middle - begin;
			long cabled = System.nanoTime();
			pipes.tick();
			cableTime[tick] = cabled - middle;
			pipeTime[tick] = System.nanoTime() - cabled;
		}
		helper.assertTrue(machines.stream().anyMatch(machine -> machine.kind() == MachineKind.FLUID_TANK && !machine.tanks().getFirst().isResourceBlank()
				&& !machine.tanks().getFirst().variant.isOf(Fluids.WATER)), "gases should have reached the tanks");
		double machineMs = Rounds.median(machineTime);
		double cableMs = Rounds.median(cableTime);
		double pipeMs = Rounds.median(pipeTime);
		Protostar.LOGGER.info("Benchmark: {} machines {} ms, {} cables {} ms, {} pipes {} ms per tick, networks built in {} ms",
				MACHINES, String.format("%.3f", machineMs), SIDE * SIDE, String.format("%.3f", cableMs), SIDE * SIDE, String.format("%.3f", pipeMs), String.format("%.1f", building));

		for (MachineBlockEntity machine : machines) {
			level.setBlock(machine.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		for (int x = 0; x < SIDE; x++) {
			for (int z = 0; z < SIDE; z++) {
				level.setBlock(corner.offset(x, 0, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(corner.offset(x, 2, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		double total = machineMs + cableMs + pipeMs;
		helper.assertTrue(total < BUDGET_MS, "one tick took " + total + " ms");
		helper.succeed();
	}

	private static void tick(ServerLevel level, CableNetwork network, PipeNetwork pipes, List<MachineBlockEntity> machines) {
		machines.forEach(machine -> machine.serverTick(level));
		network.tick();
		pipes.tick();
	}

	private static void keepBusy(List<MachineBlockEntity> machines) {
		for (MachineBlockEntity machine : machines) {
			switch (machine.kind()) {
				case FIREBOX_GENERATOR -> refill(machine, 0, Items.COAL);
				case ROLLER_MILL -> {
					refill(machine, 0, Items.RAW_IRON);
					machine.setItem(1, ItemStack.EMPTY);
				}
				case COIL_FURNACE -> {
					for (int lane = 0; lane < 3; lane++) {
						refill(machine, lane, Items.RAW_GOLD);
						machine.setItem(lane + 3, ItemStack.EMPTY);
					}
				}
				case ELECTROLYZER -> {
					// Its water comes from the tanks through the pipes, and its gases leave the same way.
				}
				case FLUID_TANK -> keepFlowing(machine);
				case BATTERY -> {
				}
			}
		}
	}

	/** A tank of water is kept full, and a tank of gas is drained before it overflows. */
	private static void keepFlowing(MachineBlockEntity machine) {
		MachineTank tank = machine.tanks().getFirst();
		if (tank.variant.isOf(Fluids.WATER)) {
			tank.produce(FluidVariant.of(Fluids.WATER), tank.room());
		} else if (tank.ratio() > 0.5F) {
			tank.consume(tank.amount / 2);
		}
	}

	private static void refill(MachineBlockEntity machine, int slot, net.minecraft.world.item.Item item) {
		if (machine.getItem(slot).getCount() < 32) {
			machine.setItem(slot, new ItemStack(item, 64));
		}
	}
}
