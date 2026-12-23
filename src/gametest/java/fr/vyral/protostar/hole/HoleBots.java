package fr.vyral.protostar.hole;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Automatic players, who live thousands of fights against a hole in a second. They see late, they get tired of nothing, they make
 * mistakes, and they have two legs: a cannon to clear is far from the console. Only maths, like what they fight.
 */
final class HoleBots {
	/** @param reaction in seconds, before anything new is understood. @param mistakes how often the wrong thing is done */
	record Skill(double reaction, double mistakes, boolean onlyHelm) {
		static final Skill GOOD = new Skill(1.5, 0, false);
		static final Skill AVERAGE = new Skill(2.5, 0.1, false);
		static final Skill STUBBORN = new Skill(1.5, 0, true);
	}

	record Result(int won, int fights, double seconds, double lostAfter, int[] lostInWave, double[] costs) {
		double rate() {
			return (double) won / fights;
		}
	}

	private static final double TICK = 1.0 / HoleFight.TICKS;
	/** From the console to a cannon with what one wears at that point of the game, and the time to break what lies there. */
	private static final double TRAVEL = 6;
	private static final double CLEAR = 1.4;
	private static final double BITE = 0.28;
	private static final double DOWN = 5;
	private static final double CONFUSED = 5;

	private HoleBots() {
	}

	/** One pair of hands. */
	private static final class Bot {
		private final Skill skill;
		private final Random random;
		/** Whether this one takes care of the helm first. */
		private final boolean helmsman;
		private double busy;
		private int clearing = -1;
		private double clearedIn = -1;
		private double wrongFor;
		private int wrongSide;
		private double throwIn;
		private double nextThought;
		private int pushing = -1;
		/** What it took for something else: it answers this much later, in seconds. */
		private double confused;
		private int known;

		private Bot(Skill skill, long seed, boolean helmsman) {
			this.skill = skill;
			this.helmsman = helmsman;
			random = new Random(seed);
		}

		private boolean mistaken() {
			return random.nextDouble() < skill.mistakes;
		}
	}

	private record Seen(double x, double z, double vx, double vz) {
	}

	static Result play(Skill[] team, double mass, HoleFight.Rules rules, int fights, int firstSeed) {
		int won = 0;
		double seconds = 0;
		double lostAfter = 0;
		int[] waves = new int[HoleFight.WAVES];
		double[] costs = new double[HoleFight.Cause.values().length];
		for (int seed = 0; seed < fights; seed++) {
			HoleFight fight = new HoleFight(firstSeed + seed * 7_919, mass, rules);
			double lasted = live(fight, team, firstSeed + seed);
			for (HoleFight.Cause cause : HoleFight.Cause.values()) {
				costs[cause.ordinal()] += fight.cost(cause) / fights;
			}
			if (fight.stage() == HoleFight.Stage.WON) {
				won++;
				seconds += lasted;
			} else {
				lostAfter += lasted;
				waves[fight.wave()]++;
			}
		}
		return new Result(won, fights, seconds / Math.max(1, won), lostAfter / Math.max(1, fights - won), waves, costs);
	}

	/** @return how long it lasted, in seconds */
	private static double live(HoleFight fight, Skill[] team, long seed) {
		List<Bot> bots = new ArrayList<>();
		for (int index = 0; index < team.length; index++) {
			bots.add(new Bot(team[index], seed * 31 + index, index == 0 || team.length > 2 && index == 1));
		}
		Deque<Seen> past = new ArrayDeque<>();
		HoleFight.Orders orders = new HoleFight.Orders();
		double time = 0;
		while (fight.stage() != HoleFight.Stage.WON && fight.stage() != HoleFight.Stage.LOST && time < 900) {
			orders.clear();
			past.addLast(new Seen(fight.x(), fight.z(), fight.speedX(), fight.speedZ()));
			if (past.size() > 3 * HoleFight.TICKS) {
				past.removeFirst();
			}
			List<Seen> memory = List.copyOf(past);
			for (Bot bot : bots) {
				act(fight, bot, bots.size(), memory, orders);
			}
			for (HoleFight.Event event : fight.tick(orders)) {
				if (event.what() == HoleFight.What.STRUCK && event.kind() == HoleFight.Kind.WAVE) {
					boolean anybody = false;
					for (Bot bot : bots) {
						// Three seconds to kneel: enough, unless one looks elsewhere.
						if (bot.random.nextDouble() < 0.06 + 2 * bot.skill.mistakes + Math.max(0, bot.skill.reaction - 2) * 0.3) {
							bot.busy = Math.max(bot.busy, DOWN);
							anybody |= bot.helmsman;
						}
					}
					if (anybody) {
						fight.thrown();
					}
				}
			}
			time += TICK;
		}
		return time;
	}

	private static void act(HoleFight fight, Bot bot, int team, List<Seen> memory, HoleFight.Orders orders) {
		if (team == 0) {
			return;
		}
		if (bot.clearing >= 0) {
			bot.clearedIn -= TICK;
			if (bot.clearedIn <= 0 && bot.clearedIn > -TICK * 1.5) {
				orders.cleared |= 1 << bot.clearing;
				bot.busy = TRAVEL * (bot.helmsman ? 1 : 0.4);
				bot.clearing = -1;
			}
			return;
		}
		if (bot.busy > 0) {
			bot.busy -= TICK;
			return;
		}
		HoleFight.Attack hunger = fight.attack(HoleFight.Kind.HUNGER);
		if (fight.attacks().size() > bot.known) {
			bot.confused = bot.mistaken() ? CONFUSED : 0;
		}
		bot.known = fight.attacks().size();
		boolean feeder = team == 1 || !bot.helmsman;
		if (!bot.skill.onlyHelm && feeder && hunger != null && hunger.age() * TICK > bot.skill.reaction + bot.confused) {
			bot.throwIn -= TICK;
			if (bot.throwIn <= 0) {
				bot.throwIn = BITE;
				orders.bites++;
			}
			return;
		}
		if (!bot.skill.onlyHelm && feeder) {
			int dirty = -1;
			for (int side = 0; side < HoleFight.SIDES; side++) {
				if (fight.slag(side) * TICK > bot.skill.reaction && fight.rib(side)) {
					dirty = side;
				}
			}
			boolean calm = team > 1 || fight.offset() < 0.3 && fight.attack(HoleFight.Kind.DRIFT) == null && fight.stage() == HoleFight.Stage.WAVE;
			if (dirty >= 0 && calm) {
				bot.clearing = dirty;
				bot.clearedIn = TRAVEL + CLEAR + (bot.mistaken() ? 4 : 0);
				return;
			}
		}
		if (!bot.helmsman && team > 1) {
			return;
		}
		helm(fight, bot, memory, orders);
	}

	/** Following something with the eyes is quicker than understanding something new, but it is never immediate. */
	private static void helm(HoleFight fight, Bot bot, List<Seen> memory, HoleFight.Orders orders) {
		bot.nextThought -= TICK;
		bot.wrongFor -= TICK;
		if (bot.nextThought <= 0) {
			bot.nextThought = 0.2;
			Seen seen = memory.get(Math.max(0, memory.size() - 1 - (int) (bot.skill.reaction * 0.4 * HoleFight.TICKS)));
			double ahead = 0.5;
			double x = seen.x + seen.vx * ahead;
			double z = seen.z + seen.vz * ahead;
			HoleFight.Attack drift = fight.attack(HoleFight.Kind.DRIFT);
			if (drift != null && drift.age() * TICK > bot.skill.reaction + bot.confused && drift.age() > drift.kind().warning() - 20) {
				x += Math.sin(HoleFight.angle(drift.side())) * 0.35;
				z -= Math.cos(HoleFight.angle(drift.side())) * 0.35;
			}
			double away = Math.hypot(x, z);
			boolean lock = fight.stage() == HoleFight.Stage.LOCK;
			if (away < (lock ? 0.13 : 0.16)) {
				bot.pushing = -1;
			} else {
				double best = 0;
				for (int side = 0; side < HoleFight.SIDES; side++) {
					double along = (Math.sin(HoleFight.angle(side)) * x - Math.cos(HoleFight.angle(side)) * z) / away;
					double worth = !fight.works(side) ? 0 : along - Math.max(0, fight.heat(side) - 0.7) * 2.2;
					if (worth > best) {
						best = worth;
						bot.pushing = side;
					}
				}
				if (best <= 0.2) {
					bot.pushing = -1;
				}
			}
			if (bot.wrongFor <= 0 && bot.random.nextDouble() < bot.skill.mistakes * 0.2) {
				bot.wrongFor = 1.2;
				bot.wrongSide = bot.random.nextInt(HoleFight.SIDES);
			}
		}
		int side = bot.wrongFor > 0 ? bot.wrongSide : bot.pushing;
		if (side >= 0) {
			orders.pushes[side]++;
		} else if (fight.stage() == HoleFight.Stage.LOCK && fight.age() * TICK > bot.skill.reaction) {
			orders.raised++;
		}
	}

	public static void main(String[] args) {
		HoleFight.Rules rules = args.length > 0 && args[0].equals("normal") ? HoleFight.Rules.NORMAL : HoleFight.Rules.HARD;
		for (double mass : new double[] {60, 80, 90, 100}) {
			show("good", mass, play(new Skill[] {Skill.GOOD}, mass, rules, 1_000, 1));
			show("average", mass, play(new Skill[] {Skill.AVERAGE}, mass, rules, 1_000, 1));
			show("helm only", mass, play(new Skill[] {Skill.STUBBORN}, mass, rules, 300, 1));
			show("idle", mass, play(new Skill[0], mass, rules, 300, 1));
			show("two good", mass, play(new Skill[] {Skill.GOOD, Skill.GOOD}, mass, rules, 300, 1));
			show("three average", mass, play(new Skill[] {Skill.AVERAGE, Skill.AVERAGE, Skill.AVERAGE}, mass, rules, 300, 1));
		}
	}

	private static void show(String who, double mass, Result result) {
		System.out.printf("%-14s mass %3.0f: wins %5.1f %%  in %3.0f s, loses after %3.0f s, waves %s ribs %.2f hunger %.2f slag %.2f wave %.2f%n", who, mass, 100 * result.rate(), result.seconds, result.lostAfter, java.util.Arrays.toString(result.lostInWave), result.costs[0], result.costs[1], result.costs[2], result.costs[3]);
	}
}
