package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.CoilFurnaceBlockEntity;
import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** The mod as players use it: a whole factory, and interfaces mistreated in every way. */
public class FactoryGameTest {
	/** Chest, hopper, mill, furnace, chest: ten raw irons become twenty ingots without touching anything. */
	@GameTest(maxTicks = 2400)
	public void automaticFactoryDoublesOres(GameTestHelper helper) {
		BlockPos mill = new BlockPos(2, 2, 2);
		BlockPos furnace = new BlockPos(3, 2, 2);
		helper.setBlock(mill.above(2), Blocks.CHEST);
		helper.setBlock(mill.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		helper.setBlock(mill, ModBlocks.ROLLER_MILL);
		helper.setBlock(furnace, ModBlocks.COIL_FURNACE);
		helper.setBlock(furnace.below(), Blocks.CHEST);
		helper.setBlock(1, 2, 3, ModBlocks.FIREBOX_GENERATOR);
		helper.setBlock(2, 2, 3, ModBlocks.ENERGY_CABLE);
		helper.setBlock(3, 2, 3, ModBlocks.ENERGY_CABLE);
		helper.getBlockEntity(mill.above(2), ChestBlockEntity.class).setItem(0, new ItemStack(Items.RAW_IRON, 10));
		helper.getBlockEntity(new BlockPos(1, 2, 3), FireboxGeneratorBlockEntity.class).setItem(0, new ItemStack(Items.COAL, 8));
		RollerMillBlockEntity millEntity = helper.getBlockEntity(mill, RollerMillBlockEntity.class);
		CoilFurnaceBlockEntity furnaceEntity = helper.getBlockEntity(furnace, CoilFurnaceBlockEntity.class);
		// Seen from the front, which looks north, east is on the left.
		millEntity.setFaces(FaceLayout.OPEN.with(RelativeSide.LEFT, FaceMode.OUTPUT));
		furnaceEntity.setFaces(FaceLayout.OPEN.with(RelativeSide.BOTTOM, FaceMode.OUTPUT).with(RelativeSide.RIGHT, FaceMode.INPUT));
		helper.succeedWhen(() -> {
			int ingots = helper.getBlockEntity(furnace.below(), ChestBlockEntity.class).countItem(Items.IRON_INGOT);
			helper.assertValueEqual(20, ingots, "ingots in the last chest");
		});
	}

	private static int total(Player player, MachineBlockEntity machine, Item item) {
		int carried = player.containerMenu.getCarried().is(item) ? player.containerMenu.getCarried().getCount() : 0;
		return player.getInventory().countItem(item) + machine.countItem(item) + machine.modules().countItem(item) + carried;
	}

	/** Thousands of random clicks of every kind must neither create nor destroy an item. */
	@GameTest(maxTicks = 20)
	public void randomClicksKeepTheCount(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 1, 2);
		helper.setBlock(pos, ModBlocks.COIL_FURNACE);
		CoilFurnaceBlockEntity furnace = helper.getBlockEntity(pos, CoilFurnaceBlockEntity.class);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 1, 1)));
		Item module = ModItems.MODULES.get(UpgradeType.SPEED);
		player.getInventory().setItem(0, new ItemStack(ModItems.IRON_DUST, 64));
		player.getInventory().setItem(1, new ItemStack(ModItems.IRON_DUST, 37));
		player.getInventory().setItem(2, new ItemStack(module, 9));
		player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
		furnace.setItem(4, new ItemStack(Items.IRON_INGOT, 23));
		MachineMenu menu = new MachineMenu(1, player.getInventory(), furnace);
		player.containerMenu = menu;
		RandomSource random = RandomSource.createThreadLocalInstance(7);
		ContainerInput[] kinds = {ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.SWAP, ContainerInput.PICKUP_ALL};
		for (int click = 0; click < 6000; click++) {
			ContainerInput kind = kinds[random.nextInt(kinds.length)];
			menu.clicked(random.nextInt(menu.slots.size()), kind == ContainerInput.SWAP ? random.nextInt(9) : random.nextInt(2), kind, player);
			if (total(player, furnace, ModItems.IRON_DUST) != 101 || total(player, furnace, module) != 9 || total(player, furnace, Items.DIAMOND) != 5 || total(player, furnace, Items.IRON_INGOT) != 23) {
				helper.fail("click " + click + " (" + kind + ") changed the count: " + total(player, furnace, ModItems.IRON_DUST) + " dust, " + total(player, furnace, module)
						+ " modules, " + total(player, furnace, Items.DIAMOND) + " diamonds, " + total(player, furnace, Items.IRON_INGOT) + " ingots");
			}
		}
		for (int lane = 0; lane < 3; lane++) {
			helper.assertFalse(furnace.getItem(lane).is(Items.DIAMOND), "a diamond got into an input slot");
			helper.assertFalse(furnace.getItem(lane + 3).is(ModItems.IRON_DUST), "dust got into an output slot");
		}
		helper.succeed();
	}

	@GameTest(maxTicks = 20)
	public void forgedButtonsAreIgnored(GameTestHelper helper) {
		BlockPos pos = new BlockPos(2, 1, 2);
		helper.setBlock(pos, ModBlocks.BATTERY);
		MachineBlockEntity battery = helper.getBlockEntity(pos, MachineBlockEntity.class);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		MachineMenu menu = new MachineMenu(1, player.getInventory(), battery);
		for (int button : new int[] {-1, 13, 99, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
			helper.assertFalse(menu.clickMenuButton(player, button), "button " + button + " should be refused");
		}
		helper.assertValueEqual(FaceLayout.OPEN, battery.faces(), "sides after forged buttons");
		// A battery has no "energy" mode: cycling must only go through the modes it supports.
		for (int press = 0; press < 12; press++) {
			menu.clickMenuButton(player, MachineMenu.buttonFor(RelativeSide.BACK, press % 3 == 0));
			helper.assertTrue(battery.kind().faceModes().contains(battery.faces().get(RelativeSide.BACK)), "unsupported mode " + battery.faces().get(RelativeSide.BACK));
		}
		player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(60, 1, 60)));
		helper.assertFalse(menu.stillValid(player), "the interface should close when the player is far away");
		helper.succeed();
	}
}
