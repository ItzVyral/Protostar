package fr.vyral.protostar.star;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The promises of the balance, played out tick by tick, then the menu and what is written in the saves. */
public class StarModelGameTest {
	private static final StarState.Supply NOTHING = new StarState.Supply(0, false, 0, 1);

	private static void near(GameTestHelper helper, String what, double expected, double found, double margin) {
		helper.assertTrue(Math.abs(expected - found) <= margin, what + ": expected " + expected + ", found " + found);
	}

	/** Light, field and hydrogen of four stars, as the plan announces them. Hydrogen costs 4 E for each millibucket. */
	@GameTest
	public void theSmallestStarAlreadyPays(GameTestHelper helper) {
		double[][] rows = {{12, 3_200, 150}, {40, 4_400, 290}, {50, 7_750, 777}, {100, 9_500, 2_094}};
		for (double[] row : rows) {
			double light = StarBalance.light(row[0], row[1], 0);
			near(helper, "light at " + row[0], row[2], light, row[2] * 0.03);
			double cost = StarBalance.fieldWanted(row[0], 0, false) + 0.2 * row[0] * 4;
			helper.assertTrue(light > cost, "a star of mass " + row[0] + " must give more than it takes: " + light + " for " + cost);
		}
		helper.succeed();
	}

	@GameTest
	public void everyValveLeadsToItsOwnMass(GameTestHelper helper) {
		RandomSource random = RandomSource.create(1);
		for (int valve = 1; valve <= 4; valve++) {
			StarState star = StarState.igniting(0);
			star.enter(StarPhase.BURNING);
			StarState.Supply supply = new StarState.Supply(StarBalance.hydrogenUse(valve), false, 0, 1);
			for (int tick = 0; tick < 1_500_000; tick++) {
				star.live(supply, random);
			}
			near(helper, "mass with the valve at " + valve, 25 * valve, star.mass(), 0.1);
			near(helper, "announced mass", 25 * valve, StarBalance.settledMass(valve), 1.0E-6);
		}
		helper.succeed();
	}

	/** Helium and a squeeze at mass 40, or a squeeze alone from mass 69. Nothing less. */
	@GameTest
	public void theDwarfMustBeEarned(GameTestHelper helper) {
		helper.assertFalse(becomesDwarf(40, 4, false), "without helium, mass 40 must not be enough");
		helper.assertFalse(becomesDwarf(68, 4, false), "without helium, mass 68 must not be enough");
		helper.assertTrue(becomesDwarf(70, 4, false), "without helium, mass 70 and a squeeze must do");
		helper.assertTrue(becomesDwarf(41, 4, true), "with helium, mass 41 and a squeeze must do");
		helper.assertFalse(becomesDwarf(39, 4, true), "below mass 40, there is no dwarf");
		helper.succeed();
	}

	private static boolean becomesDwarf(double mass, int squeeze, boolean helium) {
		StarState star = StarState.igniting(0);
		star.enter(StarPhase.BURNING);
		RandomSource random = RandomSource.create(2);
		for (int tick = 0; tick < 12_000; tick++) {
			star.set(mass, star.kelvin(), 1);
			star.live(new StarState.Supply(0, helium, squeeze, 1), random);
			if (star.stage() == StarStage.YELLOW_DWARF) {
				return true;
			}
		}
		return false;
	}

	/** Somebody who prepares the heat gently first gets there with some calm to spare. */
	@GameTest
	public void theSqueezeIsRiskyButFair(GameTestHelper helper) {
		StarState star = StarState.igniting(0);
		star.enter(StarPhase.BURNING);
		star.set(45, 4_500, 0.75);
		RandomSource random = RandomSource.create(3);
		StarState.Supply gentle = new StarState.Supply(StarBalance.hydrogenUse(2), true, 2, 1);
		for (int tick = 0; tick < 9_000; tick++) {
			star.live(gentle, random);
		}
		StarState.Supply hard = new StarState.Supply(StarBalance.hydrogenUse(2), true, 4, 1);
		int ticks = 0;
		while (star.stage() == StarStage.PROTOSTAR && ticks++ < 6_000) {
			star.live(hard, random);
		}
		helper.assertTrue(star.stage() == StarStage.YELLOW_DWARF && star.stability() > 0, "the dwarf must come before the alarm, but the stability is " + star.stability() + " after " + ticks);
		helper.succeed();
	}

	@GameTest
	public void lettingGoSavesTheStarInTenSeconds(GameTestHelper helper) {
		StarState star = StarState.igniting(0);
		star.set(60, 8_000, 0);
		star.enter(StarPhase.ALARM);
		RandomSource random = RandomSource.create(4);
		int ticks = 0;
		while (star.stability() < StarBalance.RESCUED && ticks++ < StarBalance.ALARM_TICKS) {
			star.live(NOTHING, random);
		}
		near(helper, "ticks of the rescue", 200, ticks, 5);
		star.set(60, 8_000, 0);
		star.vent();
		helper.assertTrue(star.stability() >= StarBalance.RESCUED, "the relief valve must always work");
		near(helper, "mass left", 45, star.mass(), 1.0E-6);
		helper.succeed();
	}

	/** What the advice of an alarm counts on: it must never say « hold on » to somebody who will be too late. */
	@GameTest
	public void theTimeOfARescueIsTheOneAnnounced(GameTestHelper helper) {
		for (int squeeze = 0; squeeze <= 4; squeeze++) {
			StarState star = StarState.igniting(0);
			star.set(60, 8_000, 0.05);
			star.enter(StarPhase.ALARM);
			double announced = StarBalance.rescueTicks(0.05, squeeze);
			RandomSource random = RandomSource.create(6);
			int ticks = 0;
			while (star.stability() < StarBalance.RESCUED && ticks++ < 1_000) {
				star.live(new StarState.Supply(0, false, squeeze, 1), random);
			}
			if (squeeze > 2) {
				helper.assertTrue(Double.isInfinite(announced) && ticks > 1_000, "nothing calms a star at notch " + squeeze + ", but it took " + ticks);
			} else {
				near(helper, "ticks of a rescue at notch " + squeeze, announced, ticks, 3);
			}
		}
		helper.assertTrue(StarBalance.rescueTicks(0, 0) < StarBalance.ALARM_TICKS / 2, "letting go must leave the time to get there");
		helper.succeed();
	}

	/** Somebody who runs away from the foot of the anchor when the klaxon starts is out before the star falls in. */
	@GameTest
	public void theBiggestZoneCanBeLeftOnFoot(GameTestHelper helper) {
		double sprint = 5.6 / 20;
		for (StarStage stage : StarStage.values()) {
			int zone = StarFury.of(stage, StarBalance.radius(stage, StarBalance.MOST_MASS)).danger();
			helper.assertTrue(zone / sprint < StarBalance.ALARM_TICKS * 0.7, "leaving the zone of " + stage + ", " + zone + " blocks, takes " + zone / sprint + " ticks");
		}
		helper.succeed();
	}

	@GameTest
	public void aMealIsDigestedSlowlyAndWhole(GameTestHelper helper) {
		StarState star = StarState.igniting(0);
		star.enter(StarPhase.BURNING);
		star.set(20, 3_700, 0.5);
		star.eat(new StarState.Meal(1, 0, 0));
		RandomSource random = RandomSource.create(5);
		star.live(NOTHING, random);
		helper.assertTrue(star.mass() < 20.03, "no jump in a single tick");
		double burnt = 0;
		for (int tick = 0; tick < 100; tick++) {
			star.live(NOTHING, random);
			burnt += 0.2 * star.mass() / 40_000;
		}
		near(helper, "mass after the meal", 21 - burnt, star.mass(), 0.01);
		helper.succeed();
	}

	@GameTest
	public void theMenuIsReadAndEverythingElseStillCounts(GameTestHelper helper) {
		var registries = helper.getLevel().registryAccess();
		helper.assertTrue(registries.lookupOrThrow(StarFoods.REGISTRY).size() >= 20, "the default menu must be there");
		StarFood iron = StarFoods.of(registries, new ItemStack(Items.IRON_INGOT), 0);
		helper.assertTrue(iron.kelvin() < 0 && iron.show() == StarFood.Show.SMOTHER, "iron must smother");
		near(helper, "a block of iron", 9 * iron.kelvin(), StarFoods.of(registries, new ItemStack(Items.IRON_BLOCK), 0).kelvin(), 1.0E-6);
		helper.assertTrue(StarFoods.of(registries, new ItemStack(Items.RAW_GOLD), 0).stability() > 0, "gold must calm it");
		helper.assertTrue(StarFoods.listed(registries, new ItemStack(Items.DIRT)) == null, "dirt is not on the menu");
		helper.assertTrue(StarFoods.of(registries, new ItemStack(Items.DIRT), 0).mass() > 0, "dirt must still do something");
		helper.assertTrue(StarFoods.of(registries, new ItemStack(Items.OAK_PLANKS), 300).show() == StarFood.Show.SPARKS, "any other fuel must burn");
		var creeper = EntityTypes.CREEPER.create(helper.getLevel(), EntitySpawnReason.COMMAND);
		helper.assertTrue(creeper != null && StarFoods.of(registries, creeper).show() == StarFood.Show.CREEPER, "a creeper has its own show");
		helper.succeed();
	}

	@GameTest
	public void savesSurviveNewVersions(GameTestHelper helper) {
		StarState star = StarState.igniting(77);
		star.enter(StarPhase.BURNING);
		star.set(63, 7_900, 0.4);
		star.setName("Bételgeuse");
		JsonElement saved = StarState.CODEC.encodeStart(JsonOps.INSTANCE, star).getOrThrow();
		helper.assertTrue(saved.getAsJsonObject().get("version").getAsInt() == 3, "the format must have a version");
		StarState loaded = StarState.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		near(helper, "mass", star.mass(), loaded.mass(), 1.0E-9);
		helper.assertTrue(loaded.name().equals("Bételgeuse") && loaded.seed() == 77 && loaded.stage() == StarStage.YELLOW_DWARF, "everything must come back");
		StarState strange = StarState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\":9,\"stage\":\"quasar\",\"phase\":\"singing\",\"mass\":1e30}")).getOrThrow();
		helper.assertTrue(strange.stage() == StarStage.PROTOSTAR && strange.phase() == StarPhase.BURNING && strange.mass() == StarBalance.MOST_MASS, "a star of the future must still load");
		star.enter(StarPhase.COLLAPSING);
		StarState back = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, star).getOrThrow()).getOrThrow();
		helper.assertTrue(back.phase() == StarPhase.ALARM && back.age() == 0, "after a reload, the whole alarm starts again");
		helper.succeed();
	}

	/** A star of before the great growth: calm for a while, whatever it was doing, and its owner has to be told. */
	@GameTest
	public void anOlderStarGrowsWithoutHarm(GameTestHelper helper) {
		for (String phase : new String[] {"burning", "alarm", "collapsing"}) {
			StarState old = StarState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\":2,\"stage\":\"blue_giant\",\"phase\":\"" + phase + "\",\"age\":1400,\"mass\":88,\"kelvin\":21000,\"stability\":0.03,\"seed\":5,\"name\":\"Rigel\"}")).getOrThrow();
			helper.assertTrue(old.phase() == StarPhase.BURNING && old.stability() == 0.5 && old.grown(), phase + ": it should be calm again, it is " + old.phase() + " at " + old.stability());
			helper.assertTrue(old.mass() == 88 && old.name().equals("Rigel") && old.stage() == StarStage.BLUE_GIANT, "and still itself");
			near(helper, "radius", 35.2, old.radius(), 1.0E-9);
			StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow()).getOrThrow();
			helper.assertTrue(again.grown(), "nobody has been told yet");
			again.set(88, 21_000, 0.1);
			again.toldGrown();
			StarState last = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, again).getOrThrow()).getOrThrow();
			helper.assertTrue(!last.grown() && last.stability() == 0.1, "it only happens once");
		}
		StarState calm = StarState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\":2,\"stage\":\"yellow_dwarf\",\"phase\":\"burning\",\"mass\":60,\"kelvin\":8000,\"stability\":0.9}")).getOrThrow();
		helper.assertTrue(calm.stability() == 0.9, "a calm one keeps its calm");
		helper.succeed();
	}

	@GameTest
	public void theViewTravelsWhole(GameTestHelper helper) {
		StarView view = new StarView(new BlockPos(-300, 70, 12), "Sirius", StarStage.YELLOW_DWARF, 55, 7_600, 0.8F, StarPhase.ALARM, 123_456_789L, -42, 0b1011_0111, 3, true, 14.5F);
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		StarView.STREAM_CODEC.encode(buffer, view);
		helper.assertTrue(StarView.STREAM_CODEC.decode(buffer).equals(view), "the packet must carry everything");
		helper.assertTrue(StarView.CODEC.parse(JsonOps.INSTANCE, StarView.CODEC.encodeStart(JsonOps.INSTANCE, view).getOrThrow()).getOrThrow().equals(view), "so must the save");
		helper.succeed();
	}
}
