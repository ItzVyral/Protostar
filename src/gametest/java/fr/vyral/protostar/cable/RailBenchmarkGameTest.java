package fr.vyral.protostar.cable;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.rail.ItemFamily;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailNetwork;
import fr.vyral.protostar.rail.RailNetworks;
import fr.vyral.protostar.rail.SorterBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.Rounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * A very busy rail network: 1000 rails, 100 chests sending without a pause and 100 receiving, with and without sorters.
 * The factory of the other benchmark takes about 1 ms, and everything must fit in 5.
 */
public class RailBenchmarkGameTest {
	private static final int LENGTH = 100;
	private static final int ROWS = 10;
	private static final int WARM_UP = 600;
	private static final int MEASURED = 200;
	/** The whole factory has 5 ms: the machines, cables and pipes of the other benchmark take less than 1. */
	private static final double BUDGET_MS = 3.5;

	@GameTest(maxTicks = 100)
	public void aBusyRailNetworkStaysWithinBudget(GameTestHelper helper) {
		measure(helper, 150, 0);
	}

	/** The same, with a sorter for each family of the mod, none of which wants what passes, and a redstone clock beside the rails. */
	@GameTest(maxTicks = 100)
	public void sortersAndAClockStayWithinBudget(GameTestHelper helper) {
		measure(helper, 170, 60);
	}

	private static void measure(GameTestHelper helper, int height, int sorters) {
		ServerLevel level = helper.getLevel();
		BlockPos corner = helper.absolutePos(BlockPos.ZERO).above(height);
		List<Container> sources = new ArrayList<>();
		List<Container> targets = new ArrayList<>();
		for (int row = 0; row < ROWS; row++) {
			for (int x = 0; x < LENGTH; x++) {
				level.setBlock(corner.offset(x, 0, row), ModBlocks.MAGNETIC_RAIL.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		for (int index = 0; index < 100; index++) {
			BlockPos source = corner.offset(index, 1, 2);
			BlockPos target = corner.offset(99 - index, -1, 7);
			level.setBlock(source, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(target, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
			RailBlock.tune(level, source.below(), Direction.UP);
			sources.add((Container) level.getBlockEntity(source));
			targets.add((Container) level.getBlockEntity(target));
		}
		List<Item> kinds = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR && ItemFamily.of(item) != ItemFamily.RAW_MATERIALS).toList();
		for (int index = 0; index < sorters; index++) {
			BlockPos sorter = corner.offset(index, 1, 5);
			level.setBlock(sorter, ModBlocks.RESONANCE_SORTER.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(sorter.above(), Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
			((SorterBlockEntity) level.getBlockEntity(sorter)).setFamilies(true);
			Container barrel = (Container) level.getBlockEntity(sorter.above());
			for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
				barrel.setItem(slot, new ItemStack(kinds.get((index * 27 + slot) % kinds.size())));
			}
		}
		RailNetworks.of(level).adoptOrphans();
		RailNetwork network = RailNetworks.of(level).networkAt(corner);
		helper.assertValueEqual(LENGTH * ROWS + sorters, network.members().size(), "rails in the network");

		long[] spent = new long[MEASURED];
		long worst = 0;
		for (int tick = 0; tick < WARM_UP + MEASURED; tick++) {
			for (int index = 0; index < 100; index++) {
				if (tick % 8 == 0) {
					sources.get(index).setItem(tick / 8 % 27, new ItemStack(index % 2 == 0 ? Items.RAW_IRON : Items.RAW_GOLD, 64));
				}
				if (tick % 64 == index % 64) {
					targets.get(index).clearContent();
				}
			}
			if (sorters > 0 && tick % 2 == 0) {
				RailNetworks.of(level).neighbourChanged(corner.offset(tick % LENGTH, 0, 0));
			}
			long begin = System.nanoTime();
			network.tick();
			long time = System.nanoTime() - begin;
			if (tick >= WARM_UP) {
				spent[tick - WARM_UP] = time;
				worst = Math.max(worst, time);
			}
		}
		double average = Rounds.median(spent);
		int busy = network.busyRails();
		Protostar.LOGGER.info("Benchmark: {} rails and {} sorters, {} of them busy, {} ms per tick, {} ms at worst", LENGTH * ROWS, sorters, busy, String.format("%.3f", average), String.format("%.3f", worst / 1e6));

		for (int index = 0; index < 100; index++) {
			sources.get(index).clearContent();
			targets.get(index).clearContent();
		}
		for (BlockPos pos : BlockPos.betweenClosed(corner.offset(0, -1, 0), corner.offset(LENGTH, 2, ROWS))) {
			if (level.getBlockEntity(pos) instanceof Container barrel) {
				barrel.clearContent();
			}
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
		}
		helper.assertTrue(busy > 200, "the network should be busy, only " + busy + " rails carry something");
		helper.assertTrue(average < BUDGET_MS, "one tick took " + average + " ms");
		helper.succeed();
	}
}
