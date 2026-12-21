package fr.vyral.protostar.cable;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The budget of the mod: 200 machines and 2000 cables, all busy, in less than 5 ms per tick. */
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
			}
		}
		for (int index = 0; index < MACHINES; index++) {
			BlockPos pos = corner.offset(index * 2 % SIDE, 1, index * 2 / SIDE * 4);
			Block block = switch (index % 10) {
				case 0, 1, 2 -> ModBlocks.FIREBOX_GENERATOR;
				case 3 -> ModBlocks.BATTERY;
				case 4, 5, 6 -> ModBlocks.COIL_FURNACE;
				default -> ModBlocks.ROLLER_MILL;
			};
			level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
			machines.add((MachineBlockEntity) level.getBlockEntity(pos));
		}
		CableNetworks networks = CableNetworks.of(level);

		long start = System.nanoTime();
		networks.adoptOrphans();
		double building = (System.nanoTime() - start) / 1e6;
		// Only this network is ticked by hand: the other tests run in the same world.
		CableNetwork network = networks.networkAt(corner);
		helper.assertValueEqual(SIDE * SIDE, network.cables().size(), "cables in the network");

		for (int tick = 0; tick < WARM_UP; tick++) {
			keepBusy(machines);
			tick(level, network, machines);
		}
		long machineTime = 0;
		long cableTime = 0;
		for (int tick = 0; tick < MEASURED; tick++) {
			keepBusy(machines);
			long begin = System.nanoTime();
			machines.forEach(machine -> machine.serverTick(level));
			long middle = System.nanoTime();
			network.tick();
			machineTime += middle - begin;
			cableTime += System.nanoTime() - middle;
		}
		double machineMs = machineTime / 1e6 / MEASURED;
		double cableMs = cableTime / 1e6 / MEASURED;
		Protostar.LOGGER.info("Benchmark: {} machines {} ms, {} cables {} ms per tick, network built in {} ms",
				MACHINES, String.format("%.3f", machineMs), SIDE * SIDE, String.format("%.3f", cableMs), String.format("%.1f", building));

		for (MachineBlockEntity machine : machines) {
			level.setBlock(machine.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		for (int x = 0; x < SIDE; x++) {
			for (int z = 0; z < SIDE; z++) {
				level.setBlock(corner.offset(x, 0, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		helper.assertTrue(machineMs + cableMs < BUDGET_MS, "one tick took " + (machineMs + cableMs) + " ms");
		helper.succeed();
	}

	private static void tick(ServerLevel level, CableNetwork network, List<MachineBlockEntity> machines) {
		machines.forEach(machine -> machine.serverTick(level));
		network.tick();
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
				case BATTERY -> {
				}
			}
		}
	}

	private static void refill(MachineBlockEntity machine, int slot, net.minecraft.world.item.Item item) {
		if (machine.getItem(slot).getCount() < 32) {
			machine.setItem(slot, new ItemStack(item, 64));
		}
	}
}
