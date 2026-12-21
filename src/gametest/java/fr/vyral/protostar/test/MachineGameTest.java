package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.machine.CoilFurnaceBlockEntity;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import team.reborn.energy.api.EnergyStorage;

/** What must never happen: an item or some energy appearing or vanishing. */
public class MachineGameTest {
	private static final BlockPos POS = new BlockPos(2, 1, 2);

	private static <T extends MachineBlockEntity> T place(GameTestHelper helper, BlockPos pos, Block block, Class<T> type) {
		helper.setBlock(pos, block);
		return helper.getBlockEntity(pos, type);
	}

	private static int count(MachineBlockEntity machine, Item item) {
		return machine.countItem(item);
	}

	// ---- Roller mill

	@GameTest(maxTicks = 700)
	public void millTurnsOneRawOreIntoTwoDusts(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		mill.energy().setAmount(mill.energy().capacity());
		mill.setItem(0, new ItemStack(Items.RAW_IRON, 3));
		helper.succeedWhen(() -> {
			int raw = count(mill, Items.RAW_IRON);
			int dust = count(mill, ModItems.IRON_DUST);
			helper.assertValueEqual(6, raw * 2 + dust, "raw iron and dust, at every moment");
			helper.assertValueEqual(6, dust, "dust");
		});
	}

	@GameTest(maxTicks = 80)
	public void millWithoutEnergyKeepsItsInput(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		mill.setItem(0, new ItemStack(Items.RAW_GOLD, 5));
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(5, count(mill, Items.RAW_GOLD), "raw gold");
			helper.assertValueEqual(MachineStatus.NO_ENERGY, mill.status(), "status");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 400)
	public void millStopsWhenItsOutputsAreFull(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		mill.energy().setAmount(mill.energy().capacity());
		mill.setItem(0, new ItemStack(Items.RAW_IRON, 4));
		mill.setItem(1, new ItemStack(ModItems.IRON_DUST, 63));
		mill.setItem(2, new ItemStack(ModItems.GOLD_DUST, 1));
		helper.runAfterDelay(300, () -> {
			helper.assertValueEqual(4, count(mill, Items.RAW_IRON), "raw iron");
			helper.assertValueEqual(63, count(mill, ModItems.IRON_DUST), "iron dust");
			helper.assertValueEqual(MachineStatus.OUTPUT_FULL, mill.status(), "status");
			helper.assertValueEqual(mill.energy().capacity(), mill.energy().amount(), "energy, none should be wasted");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void millRefusesWhatItCannotCrush(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		helper.assertFalse(mill.canPlaceItem(0, new ItemStack(Items.DIAMOND)), "a diamond should be refused");
		helper.assertTrue(mill.canPlaceItem(0, new ItemStack(Items.RAW_IRON)), "raw iron should be accepted");
		helper.assertFalse(mill.canPlaceItem(1, new ItemStack(ModItems.IRON_DUST)), "nothing goes into an output slot");
		helper.succeed();
	}

	// ---- Coil furnace

	@GameTest(maxTicks = 900)
	public void furnaceSharesAStackBetweenItsLanes(GameTestHelper helper) {
		CoilFurnaceBlockEntity furnace = place(helper, POS, ModBlocks.COIL_FURNACE, CoilFurnaceBlockEntity.class);
		furnace.energy().setAmount(furnace.energy().capacity());
		furnace.setItem(0, new ItemStack(ModItems.IRON_DUST, 6));
		helper.succeedWhen(() -> {
			furnace.energy().setAmount(furnace.energy().capacity());
			helper.assertValueEqual(6, count(furnace, ModItems.IRON_DUST) + count(furnace, Items.IRON_INGOT), "dust and ingots, at every moment");
			helper.assertValueEqual(6, count(furnace, Items.IRON_INGOT), "ingots");
			for (int lane = 3; lane < 6; lane++) {
				helper.assertFalse(furnace.getItem(lane).isEmpty(), "every lane should have worked");
			}
		});
	}

	// ---- Generator

	@GameTest(maxTicks = 60)
	public void generatorWarmsUpAndMakesEnergy(GameTestHelper helper) {
		FireboxGeneratorBlockEntity generator = place(helper, POS, ModBlocks.FIREBOX_GENERATOR, FireboxGeneratorBlockEntity.class);
		generator.setItem(0, new ItemStack(Items.COAL, 2));
		helper.runAfterDelay(40, () -> {
			long energy = generator.energy().amount();
			helper.assertTrue(energy >= 390 && energy <= 520, "40 ticks of a cold firebox should give about 400 E, got " + energy);
			helper.assertValueEqual(1, count(generator, Items.COAL), "coal left");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void fullGeneratorBurnsNothing(GameTestHelper helper) {
		FireboxGeneratorBlockEntity generator = place(helper, POS, ModBlocks.FIREBOX_GENERATOR, FireboxGeneratorBlockEntity.class);
		generator.energy().setAmount(generator.energy().capacity());
		generator.setItem(0, new ItemStack(Items.COAL, 2));
		helper.runAfterDelay(40, () -> {
			helper.assertValueEqual(2, count(generator, Items.COAL), "coal left");
			helper.assertValueEqual(MachineStatus.ENERGY_FULL, generator.status(), "status");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 20)
	public void lavaLeavesItsBucket(GameTestHelper helper) {
		FireboxGeneratorBlockEntity generator = place(helper, POS, ModBlocks.FIREBOX_GENERATOR, FireboxGeneratorBlockEntity.class);
		generator.setItem(0, new ItemStack(Items.LAVA_BUCKET));
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(1, count(generator, Items.BUCKET), "empty bucket");
			var storage = ItemStorage.SIDED.find(helper.getLevel(), helper.absolutePos(POS), Direction.DOWN);
			try (Transaction transaction = Transaction.openOuter()) {
				helper.assertValueEqual(1L, storage.extract(ItemVariant.of(Items.BUCKET), 1, transaction), "bucket taken by a hopper");
			}
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 40)
	public void generatorFeedsTheMachineNextToIt(GameTestHelper helper) {
		FireboxGeneratorBlockEntity generator = place(helper, POS, ModBlocks.FIREBOX_GENERATOR, FireboxGeneratorBlockEntity.class);
		RollerMillBlockEntity mill = place(helper, POS.east(), ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		generator.energy().setAmount(1000);
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(1000L, generator.energy().amount() + mill.energy().amount(), "total energy");
			helper.assertValueEqual(1000L, mill.energy().amount(), "energy of the mill");
			helper.succeed();
		});
	}

	// ---- Breaking and saving

	private static void fill(MachineBlockEntity machine) {
		machine.energy().setAmount(4321);
		if (machine.getContainerSize() > 0) {
			machine.setItem(0, new ItemStack(machine.kind() == MachineKind.FIREBOX_GENERATOR ? Items.COAL : Items.RAW_IRON, 7));
		}
		if (machine.getContainerSize() > 1) {
			machine.setItem(machine.getContainerSize() - 1, new ItemStack(Items.IRON_INGOT, 5));
		}
		machine.modules().setItem(0, new ItemStack(ModItems.MODULES.get(UpgradeType.CAPACITY)));
		machine.setFaces(machine.faces().with(RelativeSide.LEFT, FaceMode.CLOSED).with(RelativeSide.TOP, FaceMode.INPUT));
	}

	private static void assertSame(GameTestHelper helper, MachineBlockEntity expected, MachineBlockEntity actual) {
		String name = expected.kind().id();
		helper.assertValueEqual(expected.energy().amount(), actual.energy().amount(), name + " energy");
		helper.assertValueEqual(expected.energy().capacity(), actual.energy().capacity(), name + " capacity, given by its module");
		helper.assertValueEqual(expected.faces(), actual.faces(), name + " sides");
		for (int slot = 0; slot < expected.getContainerSize(); slot++) {
			helper.assertTrue(ItemStack.matches(expected.getItem(slot), actual.getItem(slot)), name + " slot " + slot + ": " + actual.getItem(slot));
		}
		helper.assertTrue(ItemStack.matches(expected.modules().getItem(0), actual.modules().getItem(0)), name + " module");
	}

	@GameTest
	public void savingKeepsEverything(GameTestHelper helper) {
		for (Block block : new Block[] {ModBlocks.FIREBOX_GENERATOR, ModBlocks.ROLLER_MILL, ModBlocks.COIL_FURNACE, ModBlocks.BATTERY}) {
			MachineBlockEntity machine = place(helper, POS, block, MachineBlockEntity.class);
			fill(machine);
			CompoundTag saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess());
			BlockEntity loaded = BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(), saved, helper.getLevel().registryAccess());
			assertSame(helper, machine, (MachineBlockEntity) loaded);
			helper.setBlock(POS, Blocks.AIR);
		}
		helper.succeed();
	}

	@GameTest(maxTicks = 40)
	public void breakingKeepsEverythingInOneItem(GameTestHelper helper) {
		Block[] blocks = {ModBlocks.FIREBOX_GENERATOR, ModBlocks.ROLLER_MILL, ModBlocks.COIL_FURNACE, ModBlocks.BATTERY};
		for (Block block : blocks) {
			MachineBlockEntity machine = place(helper, POS, block, MachineBlockEntity.class);
			fill(machine);
			helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
			var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(POS)).inflate(2));
			helper.assertValueEqual(1, drops.size(), "one single drop for " + machine.kind().id());
			ItemStack stack = drops.getFirst().getItem();
			helper.assertTrue(stack.is(block.asItem()), "the drop should be the machine");
			MachineBlockEntity placed = place(helper, POS.south(), block, MachineBlockEntity.class);
			placed.applyComponentsFromItemStack(stack);
			assertSame(helper, machine, placed);
			drops.forEach(ItemEntity::discard);
			helper.setBlock(POS.south(), Blocks.AIR);
		}
		helper.succeed();
	}

	@GameTest
	public void newMachinesStackTogether(GameTestHelper helper) {
		MachineBlockEntity machine = place(helper, POS, ModBlocks.ROLLER_MILL, MachineBlockEntity.class);
		ItemStack stack = new ItemStack(ModBlocks.ROLLER_MILL);
		stack.applyComponents(machine.collectComponents());
		helper.assertTrue(ItemStack.isSameItemSameComponents(stack, new ItemStack(ModBlocks.ROLLER_MILL)), "an unused machine should drop a plain item, got " + stack.getComponentsPatch());
		helper.succeed();
	}

	// ---- Modules and sides

	@GameTest
	public void removingACapacityModuleLosesNoEnergy(GameTestHelper helper) {
		BatteryBlockEntity battery = place(helper, POS, ModBlocks.BATTERY, BatteryBlockEntity.class);
		long base = battery.energy().capacity();
		battery.modules().setItem(0, new ItemStack(ModItems.MODULES.get(UpgradeType.CAPACITY)));
		helper.assertValueEqual(base * 2, battery.energy().capacity(), "capacity with a module");
		battery.energy().setAmount(base * 2);
		battery.modules().setItem(0, ItemStack.EMPTY);
		helper.assertValueEqual(base * 2, battery.energy().amount(), "energy after removing the module");
		EnergyStorage side = battery.energyFrom(Direction.UP);
		try (Transaction transaction = Transaction.openOuter()) {
			helper.assertValueEqual(0L, side.insert(100, transaction), "nothing more should enter");
			helper.assertTrue(side.extract(100, transaction) == 100, "but energy should still leave");
		}
		helper.succeed();
	}

	@GameTest
	public void sidesDecideWhatGoesThrough(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		mill.setItem(1, new ItemStack(ModItems.IRON_DUST, 8));
		for (FaceMode mode : mill.kind().faceModes()) {
			mill.setFaces(mill.faces().with(RelativeSide.TOP, mode));
			helper.assertValueEqual(mode.energy(), mill.energyFrom(Direction.UP) != null, mode + " lets energy through");
			helper.assertValueEqual(mode.insertsItems(), mill.canPlaceItemThroughFace(0, new ItemStack(Items.RAW_IRON), Direction.UP), mode + " lets ore in");
			helper.assertValueEqual(mode.extractsItems(), mill.canTakeItemThroughFace(1, mill.getItem(1), Direction.UP), mode + " lets dust out");
			helper.assertFalse(mill.canTakeItemThroughFace(0, new ItemStack(Items.RAW_IRON), Direction.UP), "ore must not be pulled back out");
		}
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void outputSideFillsAChest(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		helper.setBlock(POS.above(), Blocks.CHEST);
		mill.setItem(1, new ItemStack(ModItems.IRON_DUST, 40));
		mill.setFaces(mill.faces().with(RelativeSide.TOP, FaceMode.OUTPUT));
		helper.runAfterDelay(40, () -> {
			ChestBlockEntity chest = helper.getBlockEntity(POS.above(), ChestBlockEntity.class);
			helper.assertValueEqual(40, chest.countItem(ModItems.IRON_DUST), "dust in the chest");
			helper.assertValueEqual(0, count(mill, ModItems.IRON_DUST), "dust left in the mill");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void workInProgressSurvivesBreaking(GameTestHelper helper) {
		RollerMillBlockEntity mill = place(helper, POS, ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
		mill.energy().setAmount(mill.energy().capacity());
		mill.setItem(0, new ItemStack(Items.RAW_IRON, 5));
		helper.runAfterDelay(60, () -> {
			float speed = mill.view().intensity();
			float progress = mill.view().progress()[0];
			helper.assertTrue(progress > 0.02F && speed > 0.1F, "the mill should be working, progress " + progress);
			ItemStack stack = new ItemStack(ModBlocks.ROLLER_MILL);
			stack.applyComponents(mill.collectComponents());
			RollerMillBlockEntity placed = place(helper, POS.south(), ModBlocks.ROLLER_MILL, RollerMillBlockEntity.class);
			placed.applyComponentsFromItemStack(stack);
			placed.serverTick(helper.getLevel());
			helper.assertTrue(placed.view().progress()[0] >= progress, "progress fell from " + progress + " to " + placed.view().progress()[0]);
			helper.assertTrue(placed.view().intensity() >= speed, "speed fell from " + speed + " to " + placed.view().intensity());
			helper.succeed();
		});
	}
}
