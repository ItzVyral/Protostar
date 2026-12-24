package fr.vyral.protostar.gadget;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** Landing: the engine only spares a fall it has really braked, and the paid cushion catches the rest. */
public class JetpackGameTest {
	/** Falls without a key, then taps jump just above the ground. */
	private static void fallThenTap(Pilot pilot) {
		while (!pilot.player.onGround()) {
			pilot.step(pilot.height() < 2.5, false);
		}
	}

	@GameTest
	public void aLateTapStillPaysForTheCushion(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 40, Pilot.FULL, false)) {
			fallThenTap(pilot);
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health");
			helper.assertTrue(Pilot.FULL - pilot.fuel() >= 33L * JetpackFlight.CUSHION_USE, "the cushion should have been paid, used " + (Pilot.FULL - pilot.fuel()));
		}
		helper.succeed();
	}

	@GameTest
	public void aLateTapWithoutEnoughFuelHurts(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 12, 1000, false)) {
			fallThenTap(pilot);
			helper.assertTrue(pilot.player.getHealth() < 20, "the fall should hurt");
		}
		helper.succeed();
	}

	@GameTest
	public void brakingEarlyEnoughIsFree(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 40, Pilot.FULL, false)) {
			long burnt = 0;
			for (int step = 0; step < 600 && !pilot.player.onGround(); step++) {
				if (pilot.step(pilot.height() < 25 && pilot.speed() < -0.3, false) == JetpackFlight.Mode.THRUST) {
					burnt += JetpackFlight.THRUST_USE;
				}
			}
			helper.assertTrue(pilot.player.onGround(), "should have landed");
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health");
			// Written fuel may lag by a few ticks, but the cushion, far more expensive, was not needed.
			helper.assertTrue(Pilot.FULL - pilot.fuel() <= burnt, "nothing but thrust should be paid");
		}
		helper.succeed();
	}

	@GameTest
	public void flyingAndHoveringNeverStoreAFall(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 5, Pilot.FULL, true)) {
			for (int step = 0; step < 200 && !pilot.player.onGround(); step++) {
				boolean jump = step < 20 || step >= 60 && step < 70;
				if (pilot.step(jump, step >= 90) != JetpackFlight.Mode.OFF) {
					helper.assertValueEqual(0.0, pilot.player.fallDistance, "fall distance at step " + step);
				}
			}
			helper.assertTrue(pilot.player.onGround(), "sneaking should bring the hover down");
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health");
		}
		helper.succeed();
	}

	@GameTest
	public void sneakingOnLandingThrowsMonsters(GameTestHelper helper) {
		try (Pilot pilot = new Pilot(helper, 7, Pilot.FULL, false)) {
			Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(3, 2, 2));
			while (!pilot.player.onGround()) {
				pilot.step(false, true);
			}
			helper.assertValueEqual(20F, pilot.player.getHealth(), "health");
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the zombie should be hurt");
			helper.assertTrue(zombie.getDeltaMovement().y > 0.3 && zombie.getDeltaMovement().x > 0, "the zombie should be thrown away");
			zombie.discard();
		}
		helper.succeed();
	}
}
