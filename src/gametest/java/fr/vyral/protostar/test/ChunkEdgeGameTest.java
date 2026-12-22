package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The edge of the loaded area. A chunk three chunks away from a loaded one stays in memory, but the game does not
 * save what changes there any more: whatever is taken from it would come back with the next loading.
 */
public class ChunkEdgeGameTest {
	/** Far from the other tests, each line of chunks for itself. */
	private static final int AWAY = 4000;

	/** Four chunks in a row. The first one can keep the last one in memory without really loading it. */
	record Row(ServerLevel level, int chunkX, int chunkZ, int y) {
		static Row create(GameTestHelper helper, int index) {
			BlockPos origin = helper.absolutePos(BlockPos.ZERO);
			Row row = new Row(helper.getLevel(), SectionPos.blockToSectionCoord(origin.getX() + AWAY), SectionPos.blockToSectionCoord(origin.getZ() + AWAY + index * 160), 80);
			row.near(true);
			row.far(true);
			return row;
		}

		void near(boolean loaded) {
			level.setChunkForced(chunkX, chunkZ, loaded);
		}

		void far(boolean loaded) {
			level.setChunkForced(chunkX + 3, chunkZ, loaded);
		}

		/** Counted from the border: -1 is the last block that stays loaded, 0 the first one that falls asleep. */
		BlockPos at(int x) {
			return new BlockPos(SectionPos.sectionToBlockCoord(chunkX + 3) + x, y, SectionPos.sectionToBlockCoord(chunkZ) + 8);
		}

		void place(int x, Block block) {
			level.setBlock(at(x), block.defaultBlockState(), Block.UPDATE_ALL);
		}

		MachineBlockEntity machine(int x) {
			return (MachineBlockEntity) level.getBlockEntity(at(x));
		}
	}

	@GameTest(maxTicks = 400)
	public void cablesLeaveSleepingChunksAlone(GameTestHelper helper) {
		Row row = Row.create(helper, 0);
		row.place(2, ModBlocks.FIREBOX_GENERATOR);
		for (int x = -2; x <= 1; x++) {
			row.place(x, ModBlocks.ENERGY_CABLE);
		}
		MachineBlockEntity generator = row.machine(2);
		generator.energy().setAmount(90_000);
		// A network at work keeps its chunks awake: only an idle one lets them fall asleep.
		helper.runAfterDelay(5, () -> row.far(false));
		helper.runAfterDelay(30, () -> {
			helper.assertFalse(row.level.isLoaded(row.at(0)), "the last chunk should be asleep");
			helper.assertFalse(generator.isRemoved(), "the last chunk should still be in memory");
			row.level.getChunkSource().save(true);
			row.place(-3, ModBlocks.BATTERY);
		});
		helper.runAfterDelay(50, () -> {
			helper.assertValueEqual(90_000L, generator.energy().amount(), "energy of the sleeping generator");
			row.far(true);
		});
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(row.machine(2) == generator, "the chunk should have woken up without being read again");
			helper.assertTrue(row.machine(-3).energy().amount() > 0, "the cables should work again");
			helper.assertValueEqual(90_000L, generator.energy().amount() + row.machine(-3).energy().amount(), "total energy");
			// Stops the flow, so that both chunks can leave.
			row.place(-2, Blocks.AIR);
			row.far(false);
			row.near(false);
		});
		helper.runAfterDelay(220, () -> {
			helper.assertTrue(generator.isRemoved(), "both chunks should be gone");
			row.near(true);
			row.far(true);
			helper.assertTrue(row.machine(2) != generator, "the machines should have been read again");
			helper.assertValueEqual(90_000L, row.machine(2).energy().amount() + row.machine(-3).energy().amount(), "total energy once read again");
			row.far(false);
			row.near(false);
			helper.succeed();
		});
	}
}
