package fr.vyral.protostar.gadget;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The server does not take the client's word for what spares fuel. */
public class JetpackFuelGameTest {
	@GameTest
	public void claimingTheGroundInMidAirBurnsFuel(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 10, Pilot.FULL, false)) {
			pilot.player.setOnGroundWithMovement(true, Vec3.ZERO);
			pilot.player.setLastClientInput(new Input(false, false, false, false, true, false, false));
			for (int tick = 0; tick < 20; tick++) {
				pilot.player.tickCount++;
				JetpackFlight.tick(pilot.player);
			}
			helper.assertTrue(pilot.fuel() < Pilot.FULL, "flying should cost fuel");
		}
		helper.succeed();
	}

	/** Hydrogen is easy to get: a flight must be short, and planned. */
	@GameTest
	public void aFullTankLastsAboutFortySeconds(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 10, Pilot.FULL, false)) {
			double high = pilot.player.getY();
			int ticks = 0;
			while (pilot.fuel() > 0 && ticks < 2_000) {
				if (pilot.step(true, false) == JetpackFlight.Mode.THRUST) {
					ticks++;
				}
				pilot.player.setPos(pilot.player.getX(), high, pilot.player.getZ());
			}
			helper.assertTrue(ticks >= 35 * 20 && ticks <= 45 * 20, "a full tank lasts " + ticks / 20.0 + " s of thrust");
			helper.assertValueEqual(JetpackFlight.Mode.OFF, pilot.step(true, false), "an empty engine");
		}
		helper.assertValueEqual(120, JetpackFlight.ticksLeft(Pilot.FULL, JetpackFlight.Mode.HOVER) / 20, "seconds of hovering");
		long fall = 20L * JetpackFlight.CUSHION_USE;
		helper.assertTrue(fall * 8 < Pilot.FULL && fall * 12 > Pilot.FULL, "a deadly fall costs about a tenth");
		helper.succeed();
	}

	@GameTest
	public void standingOnTheGroundCostsNothing(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 0, Pilot.FULL, true)) {
			for (int tick = 0; tick < 40; tick++) {
				pilot.step(false, false);
			}
			helper.assertValueEqual(Pilot.FULL, pilot.fuel(), "fuel");
		}
		helper.succeed();
	}

	@GameTest
	public void takingTheJetpackOffForgetsNoFuel(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 30, Pilot.FULL, true)) {
			for (int tick = 0; tick < 5; tick++) {
				pilot.step(false, false);
			}
			ItemStack jetpack = JetpackItem.wornBy(pilot.player);
			pilot.player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
			pilot.step(false, false);
			pilot.player.setItemSlot(EquipmentSlot.CHEST, jetpack);
			// Up to the next tick that writes the fuel.
			while (pilot.player.tickCount % 10 != 9) {
				pilot.step(false, false);
			}
			pilot.step(false, false);
			// Every step but the one without the jetpack was powered.
			helper.assertValueEqual(Pilot.FULL - (pilot.player.tickCount - 1) * JetpackFlight.HOVER_USE, pilot.fuel(), "fuel");
		}
		helper.succeed();
	}
}
