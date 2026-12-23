package fr.vyral.protostar.hole;

import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.Protostar;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** The struggle of a hole, without the game: thousands of automatic players say whether it is hard, and whether it is fair. */
public class HoleFightGameTest {
	private static final int FIGHTS = 500;

	private static HoleBots.Result play(HoleBots.Skill[] team, double mass, HoleFight.Rules rules, String who) {
		HoleBots.Result result = HoleBots.play(team, mass, rules, FIGHTS, 1);
		Protostar.LOGGER.info("Bots: {}, mass {}: {} % of {} fights won, {} s when it is won, {} s when it is lost", who, (int) mass, Math.round(100 * result.rate()), FIGHTS, Math.round(result.seconds()), Math.round(result.lostAfter()));
		return result;
	}

	private static void between(GameTestHelper helper, double value, double least, double most, String what) {
		helper.assertTrue(value >= least && value <= most, what + ": " + Math.round(value * 100) / 100.0 + ", wanted between " + least + " and " + most);
	}

	/** What the user asked for: really hard, by what one does and not by luck, and never won by standing still. */
	@GameTest
	public void theFightIsHardAndFair(GameTestHelper helper) {
		HoleFight.Rules hard = HoleFight.Rules.HARD;
		HoleBots.Skill[] good = {HoleBots.Skill.GOOD};
		HoleBots.Skill[] average = {HoleBots.Skill.AVERAGE};
		double wins = play(good, 80, hard, "one good player").rate();
		between(helper, wins, 0.55, 0.72, "a good player, alone, at mass 80");
		between(helper, play(average, 80, hard, "one average player").rate(), 0.13, 0.30, "an average player, alone, at mass 80");
		helper.assertValueEqual(0, play(new HoleBots.Skill[] {HoleBots.Skill.STUBBORN}, 80, hard, "one who only holds the helm").won(), "fights won with the helm alone");
		HoleBots.Result idle = play(new HoleBots.Skill[0], 80, hard, "nobody");
		helper.assertValueEqual(0, idle.won(), "fights won by nobody");
		between(helper, idle.lostAfter(), 20, 45, "seconds before it leaves when nobody holds it");
		between(helper, play(good, 100, hard, "one good player").rate() / wins, 0.5, 0.8, "the heaviest hole against that of mass 80");
		HoleBots.Skill[] two = {HoleBots.Skill.GOOD, HoleBots.Skill.GOOD};
		between(helper, play(two, 100, hard, "two good players").rate(), 0.85, 1, "two good players against the heaviest hole");
		HoleBots.Skill[] three = {HoleBots.Skill.AVERAGE, HoleBots.Skill.AVERAGE, HoleBots.Skill.AVERAGE};
		between(helper, play(three, 80, hard, "three average players").rate(), 0.6, 0.95, "three average players at mass 80");
		double soft = play(average, 80, HoleFight.Rules.NORMAL, "one average player, softer world").rate();
		between(helper, soft, 0.5, 0.85, "an average player in a softer world");
		helper.succeed();
	}

	/** Everything that hurts is announced, each kind comes alone the first time, never twice in a row, and never too many at once. */
	@GameTest
	public void everythingIsAnnounced(GameTestHelper helper) {
		HoleFight.Orders orders = new HoleFight.Orders();
		int tempers = 0;
		for (int seed = 0; seed < 300; seed++) {
			double mass = 60 + seed % 41;
			HoleFight fight = new HoleFight(seed * 101, mass, HoleFight.Rules.HARD);
			tempers |= 1 << fight.temper().ordinal();
			int seen = 0;
			HoleFight.Kind last = null;
			long[] announced = new long[HoleFight.Kind.values().length];
			for (int tick = 0; tick < 6_000 && fight.stage() != HoleFight.Stage.WON; tick++) {
				// Somebody who never loses: only what the hole does is looked at.
				fight.setGrip(1);
				orders.clear();
				orders.raised = 1;
				for (int side = 0; side < HoleFight.SIDES; side++) {
					double along = Math.sin(HoleFight.angle(side)) * fight.x() - Math.cos(HoleFight.angle(side)) * fight.z();
					orders.pushes[side] = along > 0.1 && along >= 0.92 * fight.offset() ? 1 : 0;
				}
				HoleFight.Attack hunger = fight.attack(HoleFight.Kind.HUNGER);
				orders.bites = hunger != null && !hunger.announced() ? 1 : 0;
				orders.cleared = tick % 100 == 0 ? 0xFF : 0;
				for (HoleFight.Event event : fight.tick(orders)) {
					if (event.what() == HoleFight.What.ANNOUNCED) {
						helper.assertTrue(event.kind() != last, "twice the same in a row: " + last);
						boolean known = (seen >> event.kind().ordinal() & 1) != 0;
						helper.assertTrue(known || fight.attacks().size() == 1, "the first " + event.kind() + " must come alone");
						helper.assertTrue(fight.attacks().size() <= fight.atOnce(fight.wave()), "too many at once in wave " + fight.wave() + ": " + fight.attacks().size());
						last = event.kind();
						announced[event.kind().ordinal()] = tick;
					} else if (event.what() == HoleFight.What.STRUCK) {
						seen |= 1 << event.kind().ordinal();
						helper.assertTrue(tick - announced[event.kind().ordinal()] >= event.kind().warning() - 1, event.kind() + " struck without its warning");
					}
				}
			}
			helper.assertTrue(fight.stage() == HoleFight.Stage.WON, "who never slips ends up winning, seed " + seed);
		}
		helper.assertValueEqual((1 << HoleFight.Temper.values().length) - 1, tempers, "every temper exists");
		for (HoleFight.Kind kind : HoleFight.Kind.values()) {
			helper.assertTrue(kind.warning() >= 60, kind + " gives three seconds at least");
		}
		helper.succeed();
	}

	/** The same seed always gives the same fight, also after a save in the middle. */
	@GameTest
	public void aSavedFightGoesOnWhereItWas(GameTestHelper helper) {
		HoleFight one = new HoleFight(4_242, 90, HoleFight.Rules.HARD);
		HoleFight.Orders orders = new HoleFight.Orders();
		for (int tick = 0; tick < 700; tick++) {
			one.setGrip(0.9);
			one.tick(orders.clear());
		}
		var written = HoleFight.CODEC.encodeStart(JsonOps.INSTANCE, one).getOrThrow();
		HoleFight other = HoleFight.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow();
		for (int tick = 0; tick < 1_500; tick++) {
			orders.clear();
			orders.pushes[tick / 40 % HoleFight.SIDES] = 1;
			orders.bites = tick % 90 == 0 ? 3 : 0;
			orders.cleared = tick % 300 == 0 ? 0xFF : 0;
			List<HoleFight.Event> events = one.tick(orders);
			helper.assertValueEqual(events, other.tick(orders), "what happens at " + tick);
			helper.assertTrue(one.x() == other.x() && one.grip() == other.grip() && one.stage() == other.stage(), "the same place at " + tick);
		}
		var broken = HoleFight.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("{\"seed\":1,\"mass\":80,\"random\":5,\"integers\":[1],\"decimals\":[],\"attacks\":[]}")).getOrThrow();
		helper.assertTrue(broken.grip() > 0 && broken.stage() == HoleFight.Stage.WAVE, "a broken one starts again");
		helper.succeed();
	}

	/** A helm pushes away from where one looks, tires its cannon, and a cannon that burns stops for eight seconds. */
	@GameTest
	public void theHelmPushesAndBurns(GameTestHelper helper) {
		HoleFight fight = new HoleFight(7, 80, HoleFight.Rules.HARD);
		HoleFight.Orders orders = new HoleFight.Orders();
		int burnt = 0;
		for (int tick = 0; tick < 12 * HoleFight.TICKS; tick++) {
			fight.setGrip(1);
			orders.clear().pushes[2] = 1;
			burnt += (int) fight.tick(orders).stream().filter(event -> event.what() == HoleFight.What.OVERHEATED && event.side() == 2).count();
		}
		helper.assertTrue(fight.x() < -0.5, "pushed away from the east: " + fight.x());
		helper.assertValueEqual(1, burnt, "the eastern cannon burnt once");
		helper.assertFalse(fight.works(2), "it rests");
		for (int tick = 0; tick < 8 * HoleFight.TICKS; tick++) {
			fight.setGrip(1);
			fight.tick(orders.clear());
		}
		helper.assertTrue(fight.works(2) && fight.heat(2) < 1, "it works again");
		helper.succeed();
	}
}
