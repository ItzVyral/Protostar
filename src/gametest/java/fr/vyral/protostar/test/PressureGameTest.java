package fr.vyral.protostar.test;

import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.machine.CentrifugeBlockEntity;
import fr.vyral.protostar.machine.CoilFurnaceBlockEntity;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

/** The centrifuge, the jetpack, and the whole chain of the Pressure tier. */
public class PressureGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;
	private static final FluidVariant OXYGEN = FluidVariant.of(ModFluids.OXYGEN);

	private static CentrifugeBlockEntity centrifuge(GameTestHelper helper, BlockPos pos, int first, int second) {
		helper.setBlock(pos, ModBlocks.CENTRIFUGE);
		CentrifugeBlockEntity machine = helper.getBlockEntity(pos, CentrifugeBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().getFirst().produce(OXYGEN, 4 * BUCKET);
		machine.setItem(0, first == 0 ? ItemStack.EMPTY : new ItemStack(Items.RAW_IRON, first));
		machine.setItem(1, second == 0 ? ItemStack.EMPTY : new ItemStack(Items.RAW_IRON, second));
		return machine;
	}

	@GameTest(maxTicks = 700)
	public void centrifugeTriplesOres(GameTestHelper helper) {
		CentrifugeBlockEntity machine = centrifuge(helper, new BlockPos(2, 1, 2), 3, 3);
		helper.succeedWhen(() -> {
			int raw = machine.countItem(Items.RAW_IRON);
			int dust = machine.countItem(ModItems.IRON_DUST);
			helper.assertValueEqual(18, raw * 3 + dust, "raw iron and dust, at every moment");
			helper.assertValueEqual(18, dust, "dust");
			helper.assertValueEqual(4 * BUCKET - 6 * BUCKET / 10, machine.tanks().getFirst().amount, "oxygen left");
		});
	}

	@GameTest(maxTicks = 400)
	public void balancedCentrifugeIsMuchFaster(GameTestHelper helper) {
		CentrifugeBlockEntity balanced = centrifuge(helper, new BlockPos(1, 1, 1), 32, 32);
		CentrifugeBlockEntity shaking = centrifuge(helper, new BlockPos(4, 1, 4), 64, 0);
		helper.runAfterDelay(380, () -> {
			int fast = balanced.countItem(ModItems.IRON_DUST);
			int slow = shaking.countItem(ModItems.IRON_DUST);
			helper.assertTrue(fast >= slow * 3 && fast > 0, "balanced made " + fast + ", shaking made " + slow);
			helper.assertValueEqual(MachineStatus.UNBALANCED, shaking.status(), "status of the shaking one");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void withoutOxygenNothingIsUsed(GameTestHelper helper) {
		CentrifugeBlockEntity machine = centrifuge(helper, new BlockPos(2, 1, 2), 4, 4);
		machine.tanks().getFirst().consume(Long.MAX_VALUE);
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(8, machine.countItem(Items.RAW_IRON), "raw iron");
			helper.assertValueEqual(MachineStatus.WAITING_OXYGEN, machine.status(), "status");
			helper.succeed();
		});
	}

	@GameTest
	public void automationServesTheLighterArm(GameTestHelper helper) {
		CentrifugeBlockEntity machine = centrifuge(helper, new BlockPos(2, 1, 2), 3, 1);
		ItemStack ore = new ItemStack(Items.RAW_IRON);
		helper.assertFalse(machine.canPlaceItemThroughFace(0, ore, Direction.UP), "the heavier arm should wait");
		helper.assertTrue(machine.canPlaceItemThroughFace(1, ore, Direction.UP), "the lighter arm should be served");
		helper.succeed();
	}

	/** Water in, and at the other end: three ingots for one ore. */
	@GameTest(maxTicks = 1600)
	public void waterAndOreBecomeThreeIngots(GameTestHelper helper) {
		BlockPos splitter = new BlockPos(1, 1, 1);
		BlockPos spinner = new BlockPos(4, 1, 1);
		BlockPos oven = new BlockPos(4, 1, 4);
		helper.setBlock(splitter, ModBlocks.ELECTROLYZER);
		helper.setBlock(2, 1, 1, ModBlocks.FLUID_PIPE);
		helper.setBlock(3, 1, 1, ModBlocks.FLUID_PIPE);
		helper.setBlock(spinner, ModBlocks.CENTRIFUGE);
		helper.setBlock(oven, ModBlocks.COIL_FURNACE);
		ElectrolyzerBlockEntity electrolyzer = helper.getBlockEntity(splitter, ElectrolyzerBlockEntity.class);
		CentrifugeBlockEntity centrifuge = helper.getBlockEntity(spinner, CentrifugeBlockEntity.class);
		CoilFurnaceBlockEntity furnace = helper.getBlockEntity(oven, CoilFurnaceBlockEntity.class);
		for (MachineBlockEntity machine : new MachineBlockEntity[] {electrolyzer, centrifuge, furnace}) {
			machine.energy().setAmount(machine.energy().capacity());
		}
		electrolyzer.tanks().get(ElectrolyzerBlockEntity.WATER).produce(FluidVariant.of(Fluids.WATER), BUCKET);
		centrifuge.setItem(0, new ItemStack(Items.RAW_GOLD));
		centrifuge.setItem(1, new ItemStack(Items.RAW_GOLD));
		helper.succeedWhen(() -> {
			for (int slot = 2; slot < 4; slot++) {
				if (centrifuge.getItem(slot).getCount() == 3) {
					furnace.setItem(slot - 2, centrifuge.removeItem(slot, 3));
				}
			}
			helper.assertValueEqual(6, furnace.countItem(Items.GOLD_INGOT), "ingots from two ores");
		});
	}

	@GameTest
	public void jetpackTakesExactlyWhatTheTankLoses(GameTestHelper helper) {
		helper.setBlock(2, 1, 2, ModBlocks.FLUID_TANK);
		FluidTankBlockEntity tank = helper.getBlockEntity(new BlockPos(2, 1, 2), FluidTankBlockEntity.class);
		ItemStack jetpack = new ItemStack(ModItems.JETPACK);
		tank.tanks().getFirst().produce(FluidVariant.of(Fluids.WATER), BUCKET);
		helper.assertValueEqual(0L, JetpackItem.refuel(jetpack, tank.tanks().getFirst()), "a jetpack must refuse water");
		tank.tanks().getFirst().consume(BUCKET);
		tank.tanks().getFirst().produce(FluidVariant.of(ModFluids.HYDROGEN), 11 * BUCKET);
		JetpackItem.refuel(jetpack, tank.tanks().getFirst());
		helper.assertValueEqual(8 * BUCKET, JetpackItem.state(jetpack).fuel(), "fuel, limited by its bottles");
		helper.assertValueEqual(3 * BUCKET, tank.tanks().getFirst().amount, "hydrogen left in the tank");
		jetpack.set(ModComponents.JETPACK, new JetpackState(100, true, false).withFuel(-50));
		helper.assertValueEqual(0L, JetpackItem.state(jetpack).fuel(), "fuel never goes below zero");
		helper.succeed();
	}
}
