package fr.vyral.protostar.rail;

import fr.vyral.protostar.registry.ModBlocks;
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

/** The search for destinations: fair when there is too much to look at, and silent when there is nothing to do. */
public class RailSearchGameTest {
	private static final int LENGTH = 20;

	/** A straight line of rails in the sky, whose four sides can each hold a barrel. */
	private static final class Line {
		private final ServerLevel level;
		private final BlockPos start;

		private Line(GameTestHelper helper, int height) {
			level = helper.getLevel();
			start = helper.absolutePos(BlockPos.ZERO).above(height);
			for (int x = 0; x < LENGTH; x++) {
				level.setBlock(start.offset(x, 0, 0), ModBlocks.MAGNETIC_RAIL.defaultBlockState(), Block.UPDATE_ALL);
			}
		}

		private Container barrel(int x, Direction side) {
			BlockPos pos = start.offset(x, 0, 0).relative(side);
			level.setBlock(pos, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
			return (Container) level.getBlockEntity(pos);
		}

		private Container source(int x, Direction side) {
			Container barrel = barrel(x, side);
			RailBlock.tune(level, start.offset(x, 0, 0), side);
			return barrel;
		}

		private RailNetwork network() {
			RailNetworks.of(level).adoptOrphans();
			return RailNetworks.of(level).networkAt(start);
		}

		private void remove() {
			for (BlockPos pos : BlockPos.betweenClosed(start.offset(-2, -2, -2), start.offset(LENGTH + 2, 2, 2))) {
				if (level.getBlockEntity(pos) instanceof Container container) {
					container.clearContent();
				}
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
			}
		}
	}

	private static void fill(Container barrel, Item item) {
		for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
			barrel.setItem(slot, new ItemStack(item, 64));
		}
	}

	/** Twenty-seven different things that nobody wants. */
	private static void junk(Container barrel) {
		List<Item> kinds = BuiltInRegistries.ITEM.stream().filter(item -> item.getDefaultMaxStackSize() == 64 && item != Items.AIR && item != Items.DIAMOND && item != Items.COBBLESTONE).limit(barrel.getContainerSize()).toList();
		for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
			barrel.setItem(slot, new ItemStack(kinds.get(slot), 64));
		}
	}

	/**
	 * Six barrels of junk, sixty full barrels, and two useful barrels, one at each end. Their diamonds must reach the
	 * sorter in good time, and never the ordinary barrel, however busy the network is.
	 */
	@GameTest(maxTicks = 100)
	public void junkDoesNotHoldUpTheRest(GameTestHelper helper) {
		Line line = new Line(helper, 90);
		Container[] useful = {line.source(0, Direction.WEST), line.source(LENGTH - 1, Direction.EAST)};
		for (Container barrel : useful) {
			barrel.setItem(0, new ItemStack(Items.DIAMOND, 32));
		}
		for (int index = 0; index < 6; index++) {
			junk(line.source(3 * index + 2, Direction.UP));
		}
		int full = 0;
		Container ordinary = null;
		for (int x = 0; x < LENGTH; x++) {
			for (Direction side : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.SOUTH}) {
				Container barrel = line.barrel(x, side);
				fill(barrel, Items.COBBLESTONE);
				if (x == LENGTH / 2 && side == Direction.NORTH) {
					// Room for diamonds only.
					ordinary = barrel;
					ordinary.setItem(0, new ItemStack(Items.DIAMOND));
				} else {
					full++;
				}
			}
		}
		// The sorter hangs above the middle of the line, with a barrel of its own.
		BlockPos above = line.start.offset(9, 1, 0);
		line.level.setBlock(above, ModBlocks.RESONANCE_SORTER.defaultBlockState(), Block.UPDATE_ALL);
		((SorterBlockEntity) line.level.getBlockEntity(above)).setSample(0, new ItemStack(Items.DIAMOND));
		line.level.setBlock(above.above(), Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
		Container sorted = (Container) line.level.getBlockEntity(above.above());
		RailNetwork network = line.network();
		int ticks = 0;
		while (ticks < 1000 && sorted.countItem(Items.DIAMOND) < 64) {
			network.tick();
			ticks++;
		}
		int arrived = sorted.countItem(Items.DIAMOND);
		int strayed = ordinary.countItem(Items.DIAMOND) - 1;
		line.level.setBlock(above.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
		line.remove();
		fr.vyral.protostar.Protostar.LOGGER.info("Search: 64 diamonds sorted past {} full barrels in {} ticks", full, ticks);
		helper.assertValueEqual(64, arrived, "diamonds sorted after " + ticks + " ticks");
		helper.assertValueEqual(0, strayed, "diamonds in the ordinary barrel");
		helper.assertTrue(ticks < 250, "the delivery took " + ticks + " ticks");
		helper.succeed();
	}

	/** Nothing to deliver: after one complete look, the network waits before the next one. */
	@GameTest(maxTicks = 100)
	public void anIdleNetworkStopsSearching(GameTestHelper helper) {
		Line line = new Line(helper, 100);
		junk(line.source(5, Direction.UP));
		for (int x = 0; x < LENGTH; x++) {
			for (Direction side : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.SOUTH}) {
				fill(line.barrel(x, side), Items.COBBLESTONE);
			}
		}
		RailNetwork network = line.network();
		for (int tick = 0; tick < 40; tick++) {
			network.tick();
		}
		long before = network.searches();
		for (int tick = 0; tick < 240; tick++) {
			network.tick();
		}
		long searches = (network.searches() - before) / 240;
		line.remove();
		fr.vyral.protostar.Protostar.LOGGER.info("Search: {} looks per tick when nothing is wanted", searches);
		helper.assertTrue(searches < 100, "looks per tick on an idle network: " + searches);
		helper.succeed();
	}

	/** A redstone clock beside a rail changes nothing to the ways: they must not be searched again. */
	@GameTest(maxTicks = 100)
	public void aClockBesideARailCostsNothing(GameTestHelper helper) {
		Line line = new Line(helper, 110);
		Container from = line.source(0, Direction.WEST);
		Container to = line.barrel(LENGTH - 1, Direction.EAST);
		from.setItem(0, new ItemStack(Items.DIAMOND, 64));
		RailNetwork network = line.network();
		BlockPos clock = line.start.offset(7, 1, 0);
		int pulled = 0;
		for (int tick = 0; tick < 40; tick++) {
			line.level.setBlock(clock, (tick % 2 == 0 ? Blocks.REDSTONE_BLOCK : Blocks.STONE).defaultBlockState(), Block.UPDATE_ALL);
			// The chest itself is next to a block that changes too.
			RailNetworks.of(line.level).neighbourChanged(line.start);
			network.tick();
			pulled = 64 - from.countItem(Items.DIAMOND);
		}
		long explorations = network.explorations();
		for (int tick = 0; tick < 200; tick++) {
			network.tick();
		}
		int arrived = to.countItem(Items.DIAMOND);
		// A real change must still be seen: the line is cut, then repaired by another way.
		from.setItem(0, new ItemStack(Items.DIAMOND, 8));
		line.level.setBlock(line.start.offset(10, 0, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		for (int x = 9; x <= 11; x++) {
			line.level.setBlock(line.start.offset(x, 0, 1), ModBlocks.MAGNETIC_RAIL.defaultBlockState(), Block.UPDATE_ALL);
		}
		network = line.network();
		for (int tick = 0; tick < 200; tick++) {
			network.tick();
		}
		int rerouted = to.countItem(Items.DIAMOND) - arrived;
		// Closing a link by hand changes the ways without any rail appearing.
		from.setItem(0, new ItemStack(Items.DIAMOND, 8));
		RailBlock.tune(line.level, line.start.offset(10, 0, 1), Direction.EAST);
		for (int tick = 0; tick < 200; tick++) {
			network.tick();
		}
		int kept = from.countItem(Items.DIAMOND);
		line.remove();
		helper.assertValueEqual(64, arrived, "diamonds delivered beside the clock");
		helper.assertTrue(explorations <= 1, "explorations with a clock beside the line: " + explorations);
		helper.assertTrue(pulled <= 48, "a clock must not make the chest empty itself faster: " + pulled + " items in 40 ticks");
		helper.assertValueEqual(8, rerouted, "diamonds delivered by the new way");
		helper.assertValueEqual(8, kept, "diamonds that cannot leave once the way is closed");
		helper.succeed();
	}
}
