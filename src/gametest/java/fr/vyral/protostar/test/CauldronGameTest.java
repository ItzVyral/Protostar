package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** A cauldron has no block entity: the networks cannot know when it unloads or changes, so they ignore it. */
public class CauldronGameTest {
	@GameTest(maxTicks = 40)
	public void pipesLeaveCauldronsAlone(GameTestHelper helper) {
		BlockPos pipe = new BlockPos(2, 1, 1);
		BlockPos cauldron = new BlockPos(3, 1, 1);
		helper.setBlock(pipe, ModBlocks.FLUID_PIPE);
		helper.setBlock(1, 1, 1, ModBlocks.FLUID_TANK);
		FluidTankBlockEntity tank = helper.getBlockEntity(new BlockPos(1, 1, 1), FluidTankBlockEntity.class);
		tank.tanks().getFirst().produce(FluidVariant.of(Fluids.WATER), FluidConstants.BUCKET);
		helper.setBlock(cauldron, Blocks.CAULDRON);
		BlockState state = helper.getBlockState(pipe);
		long connected = java.util.Arrays.stream(Direction.values()).filter(side -> state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))).count();
		// The tank was placed against the pipe, which is one arm: the cauldron must not add another.
		helper.assertTrue(connected == 1, "the pipe should not reach towards the cauldron");
		helper.runAfterDelay(5, () -> {
			helper.getLevel().setBlock(helper.absolutePos(cauldron), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			helper.runAfterDelay(10, () -> {
				helper.assertValueEqual(FluidConstants.BUCKET, tank.tanks().getFirst().amount, "water of the tank");
				helper.succeed();
			});
		});
	}
}
