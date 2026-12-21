package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.HosePumpBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/** Fluids follow the same rule as energy: they only ever move. */
public class FluidGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;
	private static final FluidVariant WATER = FluidVariant.of(Fluids.WATER);

	private static FluidTankBlockEntity tank(GameTestHelper helper, int x, int y, int z) {
		helper.setBlock(x, y, z, ModBlocks.FLUID_TANK);
		return helper.getBlockEntity(new BlockPos(x, y, z), FluidTankBlockEntity.class);
	}

	private static void pipes(GameTestHelper helper, int fromX, int toX, int z) {
		for (int x = fromX; x <= toX; x++) {
			helper.setBlock(x, 1, z, ModBlocks.FLUID_PIPE);
		}
	}

	private static long amount(FluidTankBlockEntity tank) {
		return tank.tanks().getFirst().amount;
	}

	@GameTest(maxTicks = 80)
	public void pipesCarryWaterWithoutLoss(GameTestHelper helper) {
		FluidTankBlockEntity from = tank(helper, 1, 1, 1);
		pipes(helper, 2, 5, 1);
		helper.setBlock(6, 1, 1, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(6, 1, 1), ElectrolyzerBlockEntity.class);
		from.tanks().getFirst().produce(WATER, 6 * BUCKET);
		helper.onEachTick(() -> helper.assertValueEqual(6 * BUCKET, amount(from) + machine.tanks().getFirst().amount, "total water"));
		helper.runAfterDelay(20, () -> helper.setBlock(3, 1, 1, Blocks.AIR));
		helper.runAfterDelay(30, () -> helper.setBlock(3, 1, 1, ModBlocks.FLUID_PIPE));
		helper.runAfterDelay(70, () -> {
			helper.assertValueEqual(4 * BUCKET, machine.tanks().getFirst().amount, "water of the machine, filled to the top");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void waterBecomesTwiceAsMuchHydrogen(GameTestHelper helper) {
		helper.setBlock(2, 1, 2, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(2, 1, 2), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(WATER, BUCKET / 2);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "water left");
			helper.assertValueEqual(BUCKET, machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount, "hydrogen");
			helper.assertValueEqual(BUCKET / 2, machine.tanks().get(ElectrolyzerBlockEntity.OXYGEN).amount, "oxygen");
		});
	}

	@GameTest(maxTicks = 80)
	public void fullOfHydrogenItSparesTheWater(GameTestHelper helper) {
		helper.setBlock(2, 1, 2, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(2, 1, 2), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(WATER, BUCKET);
		machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), 8 * BUCKET);
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(BUCKET, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "water left");
			helper.assertValueEqual(MachineStatus.OUTPUT_FULL, machine.status(), "status");
			helper.succeed();
		});
	}

	/** Both gases leave through the same pipes, and each finds its own tank. */
	@GameTest(maxTicks = 300)
	public void twoGasesShareOnePipe(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.ELECTROLYZER);
		pipes(helper, 2, 4, 1);
		FluidTankBlockEntity first = tank(helper, 5, 1, 1);
		FluidTankBlockEntity second = tank(helper, 3, 1, 2);
		first.tanks().getFirst().produce(FluidVariant.of(ModFluids.HYDROGEN), 81);
		second.tanks().getFirst().produce(FluidVariant.of(ModFluids.OXYGEN), 81);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(1, 1, 1), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(WATER, BUCKET / 2);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(BUCKET + 81, amount(first), "hydrogen in its tank");
			helper.assertValueEqual(BUCKET / 2 + 81, amount(second), "oxygen in its tank");
		});
	}

	@GameTest(maxTicks = 300)
	public void pumpNeverDrainsRenewingWater(GameTestHelper helper) {
		for (int x = 1; x <= 3; x++) {
			for (int z = 1; z <= 3; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
				helper.setBlock(x, 1, z, x == 2 && z == 2 || x == 2 || z == 2 ? Blocks.WATER : Blocks.STONE);
			}
		}
		for (int i = 0; i <= 4; i++) {
			helper.setBlock(0, 1, i, Blocks.STONE);
			helper.setBlock(4, 1, i, Blocks.STONE);
			helper.setBlock(i, 1, 0, Blocks.STONE);
			helper.setBlock(i, 1, 4, Blocks.STONE);
		}
		helper.setBlock(2, 5, 2, ModBlocks.HOSE_PUMP);
		HosePumpBlockEntity pump = helper.getBlockEntity(new BlockPos(2, 5, 2), HosePumpBlockEntity.class);
		pump.energy().setAmount(pump.energy().capacity());
		helper.succeedWhen(() -> {
			helper.assertValueEqual(2 * BUCKET, pump.tanks().getFirst().amount, "water pumped");
			helper.assertBlockPresent(Blocks.WATER, 2, 1, 2);
		});
	}

	/** Three blocks of lava give exactly three buckets, and leave nothing behind. */
	@GameTest(maxTicks = 400)
	public void pumpTakesLavaBlockByBlock(GameTestHelper helper) {
		for (int x = 0; x <= 4; x++) {
			for (int z = 1; z <= 3; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
				helper.setBlock(x, 1, z, z == 2 && x >= 1 && x <= 3 ? Blocks.LAVA : Blocks.STONE);
			}
		}
		helper.setBlock(1, 4, 2, ModBlocks.HOSE_PUMP);
		HosePumpBlockEntity pump = helper.getBlockEntity(new BlockPos(1, 4, 2), HosePumpBlockEntity.class);
		pump.energy().setAmount(pump.energy().capacity());
		helper.succeedWhen(() -> {
			helper.assertValueEqual(3 * BUCKET, pump.tanks().getFirst().amount, "lava pumped");
			helper.assertBlockPresent(Blocks.AIR, 3, 1, 2);
			helper.assertBlockPresent(Blocks.AIR, 1, 1, 2);
		});
	}

	@GameTest(maxTicks = 40)
	public void brokenTankKeepsItsFluid(GameTestHelper helper) {
		FluidTankBlockEntity full = tank(helper, 2, 1, 2);
		full.tanks().getFirst().produce(FluidVariant.of(ModFluids.HYDROGEN), 5 * BUCKET + 123);
		ItemStack stack = new ItemStack(ModBlocks.FLUID_TANK);
		stack.applyComponents(full.collectComponents());
		FluidTankBlockEntity placed = tank(helper, 4, 1, 2);
		placed.applyComponentsFromItemStack(stack);
		helper.assertValueEqual(5 * BUCKET + 123, amount(placed), "hydrogen after placing the tank again");
		helper.assertValueEqual(FluidVariant.of(ModFluids.HYDROGEN), placed.tanks().getFirst().variant, "fluid");
		helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(2, 1, 2))).inflate(3)).isEmpty(), "nothing should be on the ground");
		helper.succeed();
	}
}
