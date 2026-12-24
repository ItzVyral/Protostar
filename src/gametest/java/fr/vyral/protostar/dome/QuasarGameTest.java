package fr.vyral.protostar.dome;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.command.DomeCommand;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.star.Quasar;
import fr.vyral.protostar.star.StarArena;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;

/** The quasar: only a real factory lights it, it never uses up its hole, it gives no more than it should, and it always goes out in peace. */
public class QuasarGameTest {
	private static final StarState.Meal PEBBLE = new StarState.Meal(0.002, 1, 0);

	private static StarState hole(double mass) {
		StarState star = StarState.igniting(12);
		star.become(StarStage.BLACK_HOLE);
		star.enter(StarPhase.BURNING);
		star.set(mass, 22_000, 0.95);
		return star;
	}

	/** @return how long it takes to light, in ticks, or -1 */
	private static int feed(StarState star, double itemsPerSecond, double hydrogen, int most) {
		double owed = 0;
		for (int tick = 0; tick < most; tick++) {
			// Eight at a time, like the parcels of the rails.
			for (owed += itemsPerSecond / 20; owed >= 8; owed -= 8) {
				star.eat(PEBBLE.times(8));
			}
			if (star.quasar().tick(star.mass(), StarBalance.worth(hydrogen), true, true) == Quasar.Event.LIT) {
				return tick;
			}
		}
		return -1;
	}

	@GameTest
	public void onlyARealFactoryLightsIt(GameTestHelper helper) {
		int lit = feed(hole(80), 22, 0, 4_000);
		helper.assertTrue(lit > Quasar.GORGING + Quasar.OMEN && lit < Quasar.GORGING + Quasar.OMEN + 700, "twenty-two things a second light the lightest one after " + lit + " ticks");
		helper.assertValueEqual(-1, feed(hole(80), 17, 0, 6_000), "seventeen a second are not enough");
		helper.assertValueEqual(-1, feed(hole(100), 22, 0, 6_000), "a heavier one wants more");
		helper.assertTrue(feed(hole(100), 28, 0, 4_000) > 0, "and gets it");
		for (int mass = 80; mass <= 100; mass += 5) {
			StarState star = hole(mass);
			helper.assertValueEqual(-1, feed(star, 0, StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES), 6_000), "hydrogen alone");
			helper.assertTrue(star.quasar().appetite() < 0.6, "hydrogen alone at mass " + mass + ": " + star.quasar().appetite());
		}
		helper.assertTrue(feed(hole(80), 13, StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES), 6_000) > 0, "but it helps");
		// One rich thing now and then is not a flood: a chest of diamonds thrown by hand does nothing.
		StarState spoiled = hole(80);
		for (int tick = 0; tick < 6_000; tick++) {
			if (tick % 60 == 0) {
				spoiled.eat(new StarState.Meal(19, 0, 0));
			}
			helper.assertTrue(spoiled.quasar().tick(80, 0, true, true) != Quasar.Event.OMEN, "a stack of diamonds every three seconds");
		}
		// A break costs a little, never everything.
		Quasar quasar = hole(80).quasar();
		quasar.serve(900);
		for (int tick = 0; tick < 900; tick++) {
			quasar.tick(80, 0, true, true);
		}
		int before = quasar.gorgedIn();
		for (int tick = 0; tick < 60; tick++) {
			quasar.tick(80, 0, true, true);
		}
		helper.assertTrue(before <= 300 && quasar.gorgedIn() > before && quasar.gorgedIn() < before + 130, "from " + before + " to " + quasar.gorgedIn());
		// Never without a witness, nor when it is badly held.
		for (boolean ready : new boolean[] {true, false}) {
			Quasar other = hole(80).quasar();
			other.serve(3_000);
			for (int tick = 0; tick < 3_000; tick++) {
				other.tick(80, 0, ready, !ready);
			}
			helper.assertFalse(other.lit(), "ready " + ready + ", watched " + !ready);
		}
		helper.succeed();
	}

	@GameTest
	public void itAlwaysGoesOutInPeace(GameTestHelper helper) {
		Quasar quasar = hole(90).quasar();
		light(quasar);
		int seconds = 0;
		for (int tick = 0; quasar.burning() && tick < 2_000; tick++) {
			quasar.tick(90, 0, true, true);
			seconds = tick / 20;
		}
		helper.assertTrue(seconds >= 27 && seconds <= 31, "without food it goes out in " + seconds + " s");
		// Fed, but nobody is there.
		light(quasar);
		quasar.serve(5_000);
		int alone = 0;
		while (quasar.burning() && alone < 2_000) {
			quasar.tick(90, 0, true, false);
			alone++;
		}
		helper.assertValueEqual(Quasar.FADING, alone, "ticks without a witness");
		// In the middle of the omen.
		quasar.serve(0);
		light(quasar);
		quasar.calm();
		quasar.serve(20);
		quasar.hurry();
		helper.assertValueEqual(Quasar.Event.OMEN, quasar.tick(90, 0, true, true), "the omen");
		helper.assertValueEqual(Quasar.Event.BROKEN, quasar.tick(90, 0, false, true), "a dome that fails");
		helper.assertTrue(quasar.gorgedIn() == Quasar.GORGING / 2, "half of the way is left");
		// What was saved while it burned is a quiet hole of the very same mass. An old save knows nothing of all this.
		StarState star = hole(91.234567);
		light(star.quasar());
		StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, star).getOrThrow()).getOrThrow();
		helper.assertTrue(!again.quasar().lit() && again.quasar().gorgedIn() < 0 && again.mass() == star.mass() && again.stage() == StarStage.BLACK_HOLE, "after a reload");
		StarState old = StarState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\":3,\"stage\":\"black_hole\",\"phase\":\"burning\",\"age\":5000,\"mass\":88.5,\"kelvin\":22000,\"stability\":0.9,\"shudder_in\":2000}")).getOrThrow();
		helper.assertTrue(old.mass() == 88.5 && old.stability() == 0.9 && old.quasar().appetite() == 0 && !old.quasar().lit(), "an old save");
		helper.succeed();
	}

	private static void light(Quasar quasar) {
		quasar.serve(3);
		quasar.hurry();
		quasar.tick(90, 0, true, true);
		quasar.hurry();
		quasar.tick(90, 0, true, true);
		quasar.serve(0);
	}

	/** Eight times the hottest hole, only while it eats, and never enough hydrogen in all of its energy to feed it alone. */
	@GameTest
	public void itsLightIsPaidFor(GameTestHelper helper) {
		double most = Quasar.light(100, 1, StarBalance.NOTCHES);
		Protostar.LOGGER.info("Quasar: {} E/t at mass 80, {} at mass 100, {} held tight", (int) Quasar.light(80, 1, 0), (int) Quasar.light(100, 1, 0), (int) most);
		helper.assertTrue(most > 95_000 && most < 105_000, "about a hundred thousand: " + most);
		helper.assertTrue(Quasar.light(100, 0, 4) == 0 && Quasar.light(100, 5, 0) == Quasar.light(100, 1, 0), "nothing without food, and no more for too much of it");
		for (double mass = 80; mass <= 100; mass++) {
			double gas = StarBalance.worth(StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES)) / Quasar.need(mass);
			helper.assertTrue(gas < Quasar.STARVING, "what its own energy could make keeps it alight at mass " + mass);
		}
		helper.succeed();
	}

	/** In a real hall, fed through the slots of the anchor. */
	@GameTest(maxTicks = 1_600)
	public void theSameHoleBeforeAndAfter(GameTestHelper helper) {
		StarArena arena = DomeGameTest.open(helper);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity anchor = arena.core();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		ServerPlayer player = arena.witness(helper);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		BlockPos lens = arena.anchor().offset(20, 0, 0);
		double[] mass = new double[1];
		double[] sums = new double[3];
		helper.startSequence().thenExecuteAfter(4, () -> {
			dome.ripen(level);
			anchor.bear(level).become(StarStage.BLACK_HOLE);
			anchor.star().set(85, 22_000, 0.95);
			anchor.setValve(0);
		}).thenExecuteFor(200, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertTrue(anchor.star().quasar().gorgedIn() >= 0, "gorged: " + anchor.star().quasar().appetite());
			helper.assertValueEqual(MachineStatus.QUASAR_SOON, dome.status(), "the console warns");
			helper.assertTrue(anchor.star().mass() > 85, "until then, it grows as before");
			anchor.star().quasar().hurry();
		}).thenExecuteFor(20, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertValueEqual(Quasar.Stage.OMEN, anchor.star().quasar().stage(), "stage");
			helper.assertValueEqual(Quasar.Stage.OMEN, StarIndex.of(level).at(arena.anchor()).quasar().stage(), "everybody sees it");
			mass[0] = anchor.star().mass();
			anchor.star().quasar().hurry();
		}).thenExecuteFor(4, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertTrue(anchor.star().quasar().burning(), "lit");
			anchor.setValve(4);
			dome.energy().setAmount(dome.energy().capacity() / 4);
			sums[0] = dome.energy().amount();
		}).thenExecuteFor(100, () -> {
			anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
			sums[1] += anchor.light();
			sums[2] += anchor.lightFor(level, lens, 10);
		}).thenExecute(() -> {
			double drunk = dome.energy().amount() - sums[0];
			helper.assertTrue(drunk > 0.8 * sums[1] && drunk + sums[2] <= sums[1] * 1.03, "of " + sums[1] + " the console drank " + drunk + " and the lens took " + sums[2]);
			helper.assertValueEqual(MachineStatus.QUASAR_BURNS, dome.status(), "status");
			helper.assertTrue(anchor.star().mass() == mass[0], "it does not grow: " + anchor.star().mass() + " and " + mass[0]);
			CompoundTag saved = anchor.saveWithFullMetadata(level.registryAccess());
			StarAnchorBlockEntity again = new StarAnchorBlockEntity(anchor.getBlockPos(), anchor.getBlockState());
			again.setLevel(level);
			again.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
			helper.assertTrue(again.star().mass() == mass[0] && !again.star().quasar().lit() && again.star().phase() == StarPhase.BURNING, "after a reload, the same quiet hole");
			anchor.setItem(0, ItemStack.EMPTY);
			anchor.setValve(0);
		}).thenExecuteAfter(200, () -> {
			helper.assertValueEqual(MachineStatus.QUASAR_FADES, dome.status(), "status without food");
			helper.assertTrue(anchor.light() < 20_000, "it only shines while it eats: " + anchor.light());
		}).thenExecuteAfter(440, () -> {
			helper.assertTrue(!anchor.star().quasar().lit() && anchor.star().phase() == StarPhase.BURNING, "out, without an alarm");
			helper.assertTrue(anchor.star().mass() == mass[0], "the same mass: " + anchor.star().mass() + " and " + mass[0]);
			helper.assertValueEqual(DomeShape.SIDES, dome.ready(level.getGameTime()), "cannons in place");
			long kept = dome.energy().amount();
			helper.assertTrue(kept > 0, "and the energy stays in the console");
			arena.leave(player);
			anchor.extinguish(level);
			DomeGameTest.close(arena);
		}).thenSucceed();
	}
}
