package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** What it takes to hold a quasar, measured with automatic players. */
public class PrecessionGameTest {
	private static final int RUNS = 400;
	private static final HoleBots.Skill[] AVERAGE = {HoleBots.Skill.AVERAGE};
	private static final HoleBots.Skill[] GOOD = {HoleBots.Skill.GOOD};

	private static PrecessionBots.Result play(HoleBots.Skill[] helms, double mass, Precession.Rules rules, String who) {
		PrecessionBots.Result result = PrecessionBots.play(helms, mass, rules, RUNS, 600);
		Protostar.LOGGER.info("Quasar bots: {} at mass {}: half of them hold {} s, one minute {} %, five minutes {} %, first alarm after {} s", who, (int) mass, Math.round(result.median()), Math.round(100 * result.atLeast(60)), Math.round(100 * result.atLeast(300)),
				Math.round(result.firstAlarm()));
		return result;
	}

	private static void between(GameTestHelper helper, double value, double least, double most, String what) {
		helper.assertTrue(value >= least && value <= most, what + ": " + Math.round(value * 100) / 100.0 + ", wanted between " + least + " and " + most);
	}

	/** One minute for anybody who tries, five minutes for a very good one, and never by standing still. */
	@GameTest
	public void holdingItIsAFeat(GameTestHelper helper) {
		Precession.Rules hard = Precession.Rules.HARD;
		for (double mass : new double[] {80, 100}) {
			PrecessionBots.Result idle = play(new HoleBots.Skill[0], mass, hard, "nobody");
			helper.assertTrue(idle.atLeast(60) == 0 && idle.median() > 18, "nobody at the helm: " + idle.median() + " s");
			helper.assertTrue(idle.warned() >= 7.9, "eight seconds of alarm before anything is cut: " + idle.warned());
		}
		PrecessionBots.Result average = play(AVERAGE, 80, hard, "an average player");
		between(helper, average.atLeast(60), 0.9, 1, "an average player holds it for a minute");
		between(helper, average.atLeast(300), 0, 0.05, "but not for five");
		PrecessionBots.Result good = play(GOOD, 80, hard, "a very good player");
		between(helper, good.atLeast(300), 0.35, 0.65, "five minutes for a very good one");
		between(helper, play(GOOD, 100, hard, "a very good player").atLeast(300), 0, 0.2, "the heaviest one");
		between(helper, play(AVERAGE, 100, hard, "an average player").atLeast(60), 0.8, 1, "a minute of the heaviest one");
		between(helper, play(AVERAGE, 80, Precession.Rules.NORMAL, "an average player, softer world").atLeast(300), 0.6, 1, "a softer world");
		helper.succeed();
	}

	/** Cutting the food always works: from that moment on, nothing gets worse. */
	@GameTest
	public void aHungryJetHurtsNothing(GameTestHelper helper) {
		HoleFight.Orders orders = new HoleFight.Orders();
		for (int seed = 0; seed < 50; seed++) {
			Precession axis = new Precession(seed, 100, Precession.Rules.HARD);
			for (int tick = 0; tick < 100_000 && !(axis.licking() > 100 && axis.angle() > Precession.CUTS); tick++) {
				axis.tick(orders.clear(), true);
			}
			axis.push(seed % 8, 24);
			double before = axis.angle();
			int cut = axis.cut();
			for (int tick = 0; tick < 600; tick++) {
				helper.assertTrue(axis.tick(orders.clear(), false).isEmpty(), "something happened without food");
			}
			helper.assertTrue(axis.angle() <= before && axis.cut() == cut && !axis.fallen(), "from " + before + " to " + axis.angle());
		}
		// The helm pushes away from the side that one looks at, and the eighth second is the last one.
		Precession axis = new Precession(3, 80, Precession.Rules.HARD);
		axis.push(2, 5);
		for (int tick = 0; tick < 30; tick++) {
			orders.clear().pushes[2] = 1;
			axis.tick(orders, true);
		}
		helper.assertTrue(axis.x() < 4, "pushed back from the east: " + axis.x());
		axis.push(2, 60);
		int ticks = 0;
		List<Precession.Event> events;
		do {
			events = axis.tick(orders.clear(), true);
			ticks++;
		} while (events.stream().noneMatch(event -> event.what() == Precession.What.CUT));
		helper.assertTrue(ticks >= Precession.WARNING - 2 && events.getFirst().side() >= 0, "the crown holds for eight seconds: " + ticks);
		helper.succeed();
	}
}
