package fr.vyral.protostar.gadget;

import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StellarBridge;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;

/** The stellar armour: its modules go in and come out whole, the jetpack flies the same under it, and the sail obeys the server. */
public class SuitGameTest {
	private static ItemStack chestplate(long energy, SuitModule... modules) {
		ItemStack chest = new ItemStack(ModItems.STELLAR_CHESTPLATE);
		if (energy > 0) {
			chest.set(EnergyStorage.ENERGY_COMPONENT, energy);
		}
		for (SuitModule module : modules) {
			SuitModules.add(chest, new ItemStack(ModItems.SUIT_MODULES.get(module)));
		}
		return chest;
	}

	@GameTest
	public void modulesComeOutAsTheyWentIn(GameTestHelper helper) {
		ItemStack jetpack = new ItemStack(ModItems.JETPACK);
		jetpack.set(DataComponents.CUSTOM_NAME, Component.literal("Bourdon"));
		jetpack.set(ModComponents.JETPACK, new JetpackState(JetpackItem.CAPACITY / 2, true, false));
		ItemStack sail = new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.SAIL));
		sail.set(DataComponents.CUSTOM_NAME, Component.literal("Grand-voile"));
		ItemStack chest = chestplate(1_234);
		ItemStack bare = chest.copy();
		helper.assertTrue(SuitModules.fits(EquipmentSlot.CHEST, chest, jetpack), "the jetpack fits the chest");
		SuitModules.add(chest, jetpack);
		SuitModules.add(chest, sail);
		helper.assertFalse(SuitModules.fits(EquipmentSlot.CHEST, chest, jetpack), "one jetpack is enough");
		helper.assertFalse(SuitModules.fits(EquipmentSlot.CHEST, chest, sail), "one sail is enough");
		helper.assertFalse(SuitModules.fits(EquipmentSlot.FEET, new ItemStack(ModItems.STELLAR_BOOTS), jetpack), "no jetpack on the boots");
		// What was burnt while it was worn is burnt.
		chest.set(ModComponents.JETPACK, JetpackItem.state(chest).withFuel(JetpackItem.CAPACITY / 4).withThrusting(true));
		helper.assertTrue(ItemStack.matches(sail, SuitModules.takeLast(chest)), "the sail comes out as it was");
		jetpack.set(ModComponents.JETPACK, new JetpackState(JetpackItem.CAPACITY / 4, true, false));
		helper.assertTrue(ItemStack.matches(jetpack, SuitModules.takeLast(chest)), "the jetpack comes out as it was");
		helper.assertTrue(SuitModules.takeLast(chest).isEmpty(), "nothing else comes out");
		helper.assertTrue(ItemStack.matches(bare, chest), "the chestplate is as before");
		helper.succeed();
	}

	/** The very same flights as {@link JetpackGameTest}, under the armour. */
	private static Pilot dressed(GameTestHelper helper, double height, long fuel, boolean hovering) {
		Pilot pilot = new Pilot(helper, height, fuel, hovering);
		ItemStack chest = chestplate(0);
		SuitModules.add(chest, pilot.player.getItemBySlot(EquipmentSlot.CHEST));
		pilot.player.setItemSlot(EquipmentSlot.CHEST, chest);
		return pilot;
	}

	@GameTest
	public void theJetpackFliesTheSameUnderTheArmour(GameTestHelper helper) {
		double[][] heights = new double[2][120];
		long[] fuels = new long[2];
		for (int worn = 0; worn < 2; worn++) {
			try (Pilot pilot = worn == 0 ? new Pilot(helper, 5, Pilot.FULL, true) : dressed(helper, 5, Pilot.FULL, true)) {
				for (int step = 0; step < 120; step++) {
					pilot.step(step < 40 || step > 60 && step < 80, step > 100);
					heights[worn][step] = pilot.height();
				}
				fuels[worn] = pilot.fuel();
			}
		}
		for (int step = 0; step < 120; step++) {
			helper.assertValueEqual(heights[0][step], heights[1][step], "height at step " + step);
		}
		helper.assertValueEqual(fuels[0], fuels[1], "fuel");
		helper.succeed();
	}

	@GameTest
	public void theCushionOfTheJetpackAnswersFirst(GameTestHelper helper) {
		try (Pilot pilot = dressed(helper, 40, Pilot.FULL, false)) {
			ItemStack chest = pilot.player.getItemBySlot(EquipmentSlot.CHEST);
			chest.set(EnergyStorage.ENERGY_COMPONENT, 500_000L);
			ItemStack boots = new ItemStack(ModItems.STELLAR_BOOTS);
			SuitModules.add(boots, new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.IMPACT)));
			pilot.player.setItemSlot(EquipmentSlot.FEET, boots);
			while (!pilot.player.onGround()) {
				pilot.step(false, false);
			}
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health");
			helper.assertTrue(Pilot.FULL - pilot.fuel() >= 33L * JetpackFlight.CUSHION_USE, "the cushion of the jetpack should have been paid");
			helper.assertValueEqual(500_000L, StellarSuit.stored(pilot.player), "energy");
		}
		// Without any fuel, the boots do it.
		try (Pilot pilot = dressed(helper, 40, 0, false)) {
			pilot.player.getItemBySlot(EquipmentSlot.CHEST).set(EnergyStorage.ENERGY_COMPONENT, 500_000L);
			ItemStack boots = new ItemStack(ModItems.STELLAR_BOOTS);
			SuitModules.add(boots, new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.IMPACT)));
			pilot.player.setItemSlot(EquipmentSlot.FEET, boots);
			while (!pilot.player.onGround()) {
				pilot.step(false, false);
			}
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health with the boots");
			helper.assertTrue(StellarSuit.stored(pilot.player) < 480_000, "the boots should have been paid, left " + StellarSuit.stored(pilot.player));
		}
		helper.succeed();
	}

	private static void toggle(Pilot pilot) {
		pilot.player.tickCount += Sail.DELAY + 1;
		StellarSuit.toggleSail(pilot.player);
	}

	@GameTest
	public void theSailOnlyOpensWhenItCan(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 0, 0, false)) {
			ServerPlayer player = pilot.player;
			player.setItemSlot(EquipmentSlot.CHEST, chestplate(500_000, SuitModule.SAIL));
			toggle(pilot);
			helper.assertFalse(player.isFallFlying(), "not on the ground");
			player.setPos(player.getX(), player.getY() + 30, player.getZ());
			player.setOnGroundWithMovement(false, Vec3.ZERO);
			player.setItemSlot(EquipmentSlot.CHEST, chestplate(500_000));
			toggle(pilot);
			helper.assertFalse(player.isFallFlying(), "not without the module");
			player.setItemSlot(EquipmentSlot.CHEST, chestplate(0, SuitModule.SAIL));
			toggle(pilot);
			helper.assertFalse(player.isFallFlying(), "not without energy");
			helper.assertFalse(player.tryToStartFallFlying(), "a jump in the air must not open it: the jetpack needs that key");
			player.setItemSlot(EquipmentSlot.CHEST, chestplate(500_000, SuitModule.SAIL));
			toggle(pilot);
			helper.assertTrue(player.isFallFlying() && StellarSuit.sailing(player), "in the air, with everything, it opens");
			StellarSuit.toggleSail(player);
			helper.assertTrue(StellarSuit.sailing(player), "two clicks at once count for one");
			// The light pushes and is paid for, gliding is free.
			for (int tick = 0; tick < 20; tick++) {
				player.tickCount++;
				player.setLastClientInput(new Input(false, false, false, false, tick < 10, false, false));
				StellarSuit.tick(player);
			}
			helper.assertValueEqual(500_000L - 10 * Sail.USE, StellarSuit.stored(player), "energy after ten ticks of light");
			player.setPos(player.getX(), player.getY() - 30, player.getZ());
			player.setOnGroundWithMovement(true, Vec3.ZERO);
			StellarSuit.tick(player);
			helper.assertFalse(StellarSuit.sailing(player) || player.isFallFlying(), "it closes at the landing");
		}
		helper.succeed();
	}

	/** Energy goes in from a battery, and never comes out. */
	@GameTest
	public void theArmourOnlyDrinks(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, ModBlocks.BATTERY);
		BatteryBlockEntity battery = (BatteryBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, 1, 1)));
		battery.energy().setAmount(150_000);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, chestplate(0));
		helper.assertValueEqual(150_000L, GloveCharging.charge(player, InteractionHand.MAIN_HAND, battery), "energy that went in");
		EnergyStorage item = ContainerItemContext.ofPlayerHand(player, InteractionHand.MAIN_HAND).find(EnergyStorage.ITEM);
		try (Transaction transaction = Transaction.openOuter()) {
			helper.assertValueEqual(0L, item.extract(10_000, transaction), "energy that came out");
		}
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** Under its star, it fills up and makes a shield. */
	@GameTest(maxTicks = 200)
	public void theLightFillsItAndShields(GameTestHelper helper) {
		StellarBridge star = new StellarBridge(helper, StarStage.YELLOW_DWARF);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		player.setNoGravity(true);
		player.snapTo(star.pos().getX() + 4.5, star.pos().getY() + 2, star.pos().getZ() + 4.5);
		player.setItemSlot(EquipmentSlot.CHEST, chestplate(0));
		// Nobody is behind this player: its own ticks have to be asked for.
		helper.onEachTick(player::doTick);
		helper.runAfterDelay(170, () -> {
			helper.assertTrue(StellarSuit.stored(player) > 100_000, "the light should have filled it, found " + StellarSuit.stored(player));
			helper.assertTrue(player.getAbsorptionAmount() > 2, "a shield should have grown, found " + player.getAbsorptionAmount());
			player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
		});
		helper.runAfterDelay(175, () -> {
			helper.assertValueEqual(0F, player.getAbsorptionAmount(), "the shield leaves with the chestplate");
			helper.getLevel().getServer().getPlayerList().remove(player);
			star.close();
			helper.succeed();
		});
	}
}
