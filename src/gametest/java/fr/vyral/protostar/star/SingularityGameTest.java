package fr.vyral.protostar.star;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;

/** The black hole: what it gives, what it wants, and how it lets go. */
public class SingularityGameTest {
	private static void near(GameTestHelper helper, String what, double expected, double found, double part) {
		helper.assertTrue(Math.abs(expected - found) <= expected * part, what + ": expected " + expected + ", found " + found);
	}

	private static StarState hole(double mass) {
		StarState star = StarState.igniting(7);
		star.enter(StarPhase.BURNING);
		star.set(90, 20_000, 1);
		star.become(StarStage.BLACK_HOLE);
		star.set(mass, 22_000, 1);
		return star;
	}

	/** Light, then field and hydrogen at 4 E for each millibucket, as the plan announces them. */
	@GameTest
	public void aHolePaysWhatItPromises(GameTestHelper helper) {
		double[][] rows = {{35, 1, 0, 0, 1_148, 694}, {60, 2, 0, 0, 2_970, 944}, {100, 4, 2, 1, 10_800, 1_960}};
		for (double[] row : rows) {
			int valve = (int) row[1];
			int squeeze = (int) row[2];
			double hydrogen = StarBalance.hydrogenUse(StarStage.BLACK_HOLE, valve);
			double kelvin = StarBalance.settledKelvin(StarStage.BLACK_HOLE, row[0], squeeze, row[3] > 0, hydrogen);
			near(helper, "light of a hole", row[4], StarBalance.light(StarStage.BLACK_HOLE, row[0], kelvin, squeeze, 0), 0.01);
			near(helper, "cost of a hole", row[5], StarBalance.fieldWanted(StarStage.BLACK_HOLE, row[0], squeeze, false) + hydrogen * 4, 0.01);
		}
		int[] reaches = {20, 30, 48};
		double[] masses = {35, 60, 100};
		for (int row = 0; row < 3; row++) {
			helper.assertValueEqual(reaches[row], StarFury.of(StarStage.BLACK_HOLE, StarBalance.radius(StarStage.BLACK_HOLE, masses[row])).danger(), "danger around a hole of mass " + masses[row]);
		}
		helper.succeed();
	}

	/** Held but forgotten, it takes eight minutes and a half to open. Fed, it only gets heavier. */
	@GameTest
	public void onlyAHungryHoleSlipsAway(GameTestHelper helper) {
		RandomSource random = RandomSource.create(1);
		StarState forgotten = hole(60);
		StarState.Supply nothing = new StarState.Supply(0, false, 0, 1);
		int ticks = 0;
		while (forgotten.stability() > 0 && ticks < 20_000) {
			forgotten.live(nothing, random);
			ticks++;
			helper.assertValueEqual(ticks >= StarBalance.FASTING_TICKS, forgotten.hungry(), "hunger after " + ticks + " ticks");
		}
		near(helper, "life of a forgotten hole", 10_200, ticks, 0.01);
		near(helper, "mass of a forgotten hole", 60, forgotten.mass(), 0.001);
		near(helper, "a cold disc", 4_000, forgotten.kelvin(), 0.01);
		StarState fed = hole(60);
		fed.set(60, 22_000, 0.5);
		for (int tick = 0; tick < 1_200; tick++) {
			fed.live(new StarState.Supply(20, false, 0, 1), random);
		}
		near(helper, "mass of a fed hole", 60.6, fed.mass(), 0.001);
		near(helper, "stability of a fed hole", 0.75, fed.stability(), 0.01);
		// A single meal is enough to be quiet for a while.
		for (int tick = 0; tick < 700; tick++) {
			fed.live(nothing, random);
		}
		fed.feast();
		helper.assertFalse(fed.hungry(), "it has just eaten");
		helper.succeed();
	}

	@GameTest
	public void twoPurgesGiveTheDwarfBack(GameTestHelper helper) {
		StarState star = hole(60);
		star.vent();
		helper.assertValueEqual(StarStage.BLACK_HOLE, star.stage(), "after one purge");
		star.vent();
		helper.assertValueEqual(StarStage.YELLOW_DWARF, star.stage(), "after two purges");
		near(helper, "mass", 40, star.mass(), 0.001);
		near(helper, "heat", 8_000, star.kelvin(), 0.001);
		helper.succeed();
	}

	/** What the last version wrote, without any of the new fields. */
	@GameTest
	public void olderSavesStillLoad(GameTestHelper helper) {
		String saved = "{\"version\":2,\"stage\":\"blue_giant\",\"phase\":\"burning\",\"age\":900,\"mass\":88.5,\"kelvin\":21000.0,\"stability\":0.9,\"shudder_in\":2000,\"seed\":12,\"name\":\"Suzie\","
				+ "\"later\":{\"next\":\"blue_giant\",\"erupt_in\":3000,\"erupt_age\":-1,\"direction\":3,\"provoked_ago\":50,\"spin\":0,\"turned\":0}}";
		StarState star = StarState.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(saved)).getOrThrow();
		helper.assertValueEqual(StarStage.BLUE_GIANT, star.stage(), "stage");
		helper.assertValueEqual("Suzie", star.name(), "name");
		near(helper, "mass", 88.5, star.mass(), 0.001);
		StarState hole = hole(70);
		for (int tick = 0; tick < 650; tick++) {
			hole.live(new StarState.Supply(0, false, 0, 1), RandomSource.create(2));
		}
		StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, hole).getOrThrow()).getOrThrow();
		helper.assertTrue(again.hungry() && again.stage() == StarStage.BLACK_HOLE, "a hungry hole stays hungry after a reload");
		helper.succeed();
	}
}
