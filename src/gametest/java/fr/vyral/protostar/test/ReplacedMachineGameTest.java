package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.MachineMemory;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.PipeBlock;

/** A machine placed again brings its settings back after the pipes around have already looked at it. */
public class ReplacedMachineGameTest {
	@GameTest(maxTicks = 40)
	public void closedSidesLeaveNoPipeArm(GameTestHelper helper) {
		BlockPos pipe = new BlockPos(1, 1, 1);
		BlockPos machine = new BlockPos(2, 1, 1);
		helper.setBlock(pipe, ModBlocks.FLUID_PIPE);
		helper.setBlock(machine, ModBlocks.FLUID_TANK);
		helper.assertTrue(helper.getBlockState(pipe).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "an open tank should be reached");
		FaceLayout closed = FaceLayout.OPEN;
		for (RelativeSide side : RelativeSide.values()) {
			closed = closed.with(side, FaceMode.CLOSED);
		}
		ItemStack stack = new ItemStack(ModBlocks.FLUID_TANK);
		stack.set(ModComponents.MACHINE_MEMORY, new MachineMemory(closed, ItemContainerContents.EMPTY, List.of(), List.of()));
		helper.getBlockEntity(machine, FluidTankBlockEntity.class).applyComponentsFromItemStack(stack);
		helper.assertFalse(helper.getBlockState(pipe).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(Direction.EAST)), "no arm towards a closed side");
		helper.succeed();
	}
}
