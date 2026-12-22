package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;

/** An empty tank may welcome any fluid, so it must not take one before the others have found their place. */
public class TankFillingGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;
	private static final FluidVariant HYDROGEN = FluidVariant.of(ModFluids.HYDROGEN);

	private static FluidTankBlockEntity tank(GameTestHelper helper, int x, int y, int z) {
		helper.setBlock(x, y, z, ModBlocks.FLUID_TANK);
		return helper.getBlockEntity(new BlockPos(x, y, z), FluidTankBlockEntity.class);
	}

	private static void pipes(GameTestHelper helper, int fromX, int toX) {
		for (int x = fromX; x <= toX; x++) {
			helper.setBlock(x, 1, 1, ModBlocks.FLUID_PIPE);
		}
	}

	private static long amount(FluidTankBlockEntity tank) {
		return tank.tanks().getFirst().amount;
	}

	@GameTest(maxTicks = 300)
	public void twoGasesFillTwoEmptyTanks(GameTestHelper helper) {
		fillsBothTanks(helper, FaceLayout.OPEN);
	}

	/** Such a tank gives nothing back, yet it must not be mistaken for a machine that asks for a gas. */
	@GameTest(maxTicks = 300)
	public void twoGasesFillTwoTanksSetToInput(GameTestHelper helper) {
		FaceLayout input = FaceLayout.OPEN;
		for (RelativeSide side : RelativeSide.values()) {
			input = input.with(side, FaceMode.INPUT);
		}
		fillsBothTanks(helper, input);
	}

	private static void fillsBothTanks(GameTestHelper helper, FaceLayout faces) {
		helper.setBlock(1, 1, 1, ModBlocks.ELECTROLYZER);
		pipes(helper, 2, 4);
		FluidTankBlockEntity first = tank(helper, 5, 1, 1);
		FluidTankBlockEntity second = tank(helper, 3, 1, 2);
		first.setFaces(faces);
		second.setFaces(faces);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(1, 1, 1), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(FluidVariant.of(Fluids.WATER), BUCKET / 2);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(BUCKET * 3 / 2, amount(first) + amount(second), "gas in the tanks");
			helper.assertValueEqual(BUCKET / 2, Math.min(amount(first), amount(second)), "each gas in its own tank");
		});
	}

	@GameTest(maxTicks = 60)
	public void aTankNeverPoursIntoAnEmptyOne(GameTestHelper helper) {
		FluidTankBlockEntity partly = tank(helper, 1, 1, 1);
		pipes(helper, 2, 3);
		FluidTankBlockEntity empty = tank(helper, 4, 1, 1);
		FluidTankBlockEntity full = tank(helper, 2, 1, 2);
		partly.tanks().getFirst().produce(HYDROGEN, 3 * BUCKET);
		full.tanks().getFirst().produce(HYDROGEN, full.tanks().getFirst().room());
		long inFull = amount(full);
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(0L, amount(empty), "gas moved into the empty tank");
			helper.assertValueEqual(inFull + 3 * BUCKET, amount(partly) + amount(full), "gas in the two others");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void anEmptyTankTakesTheOverflow(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.ELECTROLYZER);
		pipes(helper, 2, 4);
		FluidTankBlockEntity full = tank(helper, 5, 1, 1);
		FluidTankBlockEntity empty = tank(helper, 3, 1, 2);
		full.tanks().getFirst().produce(HYDROGEN, full.tanks().getFirst().room());
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(1, 1, 1), ElectrolyzerBlockEntity.class);
		machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).produce(HYDROGEN, BUCKET);
		helper.succeedWhen(() -> helper.assertValueEqual(BUCKET, amount(empty), "hydrogen in the empty tank"));
	}
}
