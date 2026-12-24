package fr.vyral.protostar.hole;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** Automatic players at the helm of a quasar that somebody else feeds. The same eyes and the same hands as those of {@link HoleBots}. */
final class PrecessionBots {
	/** For whoever keeps their eyes on one single thing for minutes, and never takes a side for another one. */
	static final HoleBots.Skill MASTER = new HoleBots.Skill(0.9, 0, true);
	private static final double TICK = 1.0 / HoleFight.TICKS;

	/** @param held how long each one held it, in seconds, from the shortest to the longest. @param warned the shortest time between an alarm and what followed */
	record Result(double[] held, double warned, double firstAlarm) {
		/** The part of those who held it for at least this long. */
		double atLeast(double seconds) {
			return (double) Arrays.stream(held).filter(time -> time >= seconds).count() / held.length;
		}

		double median() {
			return held[held.length / 2];
		}
	}

	private PrecessionBots() {
	}

	/** @param helms one for each helm. None: nobody holds it */
	static Result play(HoleBots.Skill[] helms, double mass, Precession.Rules rules, int runs, int most) {
		double[] held = new double[runs];
		double warned = Double.MAX_VALUE;
		double first = 0;
		for (int run = 0; run < runs; run++) {
			Precession axis = new Precession(1 + run * 7_919, mass, rules);
			Hand[] hands = new Hand[helms.length];
			for (int hand = 0; hand < hands.length; hand++) {
				hands[hand] = new Hand(helms[hand], run * 31L + hand);
			}
			HoleFight.Orders orders = new HoleFight.Orders();
			Deque<double[]> past = new ArrayDeque<>();
			int tick = 0;
			int alarm = -1;
			for (; tick < most * HoleFight.TICKS && !axis.fallen(); tick++) {
				orders.clear();
				past.addLast(new double[] {axis.x(), axis.z(), axis.speedX(), axis.speedZ()});
				if (past.size() > 3 * HoleFight.TICKS) {
					past.removeFirst();
				}
				List<double[]> memory = List.copyOf(past);
				for (Hand hand : hands) {
					int side = hand.push(axis, memory);
					if (side >= 0) {
						orders.pushes[side]++;
					}
				}
				for (Precession.Event event : axis.tick(orders, true)) {
					if (event.what() == Precession.What.LICKS) {
						first += alarm < 0 ? tick * TICK / runs : 0;
						alarm = tick;
					} else if (event.what() == Precession.What.CUT) {
						warned = Math.min(warned, (tick - alarm) * TICK);
					}
				}
			}
			held[run] = tick * TICK;
		}
		Arrays.sort(held);
		return new Result(held, warned, first);
	}

	private static final class Hand {
		private final HoleBots.Skill skill;
		private final Random random;
		private double nextThought;
		private int pushing = -1;
		private double wrongFor;
		private int wrongSide;

		private Hand(HoleBots.Skill skill, long seed) {
			this.skill = skill;
			random = new Random(seed);
		}

		private int push(Precession axis, List<double[]> memory) {
			nextThought -= TICK;
			wrongFor -= TICK;
			if (nextThought <= 0) {
				nextThought = 0.2;
				double[] seen = memory.get(Math.max(0, memory.size() - 1 - (int) (skill.reaction() * 0.4 * HoleFight.TICKS)));
				double x = seen[0] + seen[2] * 0.5;
				double z = seen[1] + seen[3] * 0.5;
				double away = Math.hypot(x, z);
				pushing = -1;
				double best = 0.2;
				for (int side = 0; side < HoleFight.SIDES && away > 1.2; side++) {
					double along = (Math.sin(HoleFight.angle(side)) * x - Math.cos(HoleFight.angle(side)) * z) / away;
					double worth = !axis.works(side) ? 0 : along - Math.max(0, axis.heat(side) - 0.7) * 2.2;
					if (worth > best) {
						best = worth;
						pushing = side;
					}
				}
				if (wrongFor <= 0 && random.nextDouble() < skill.mistakes() * 0.2) {
					wrongFor = 1.2;
					wrongSide = random.nextInt(HoleFight.SIDES);
				}
			}
			return wrongFor > 0 ? wrongSide : pushing;
		}
	}

	public static void main(String[] args) {
		Precession.Rules rules = args.length > 0 && args[0].equals("normal") ? Precession.Rules.NORMAL : Precession.Rules.HARD;
		if (args.length == 6) {
			rules = new Precession.Rules(Double.parseDouble(args[0]), Double.parseDouble(args[1]), Double.parseDouble(args[2]), Double.parseDouble(args[3]), Double.parseDouble(args[4]), Double.parseDouble(args[5]));
		}
		for (double mass : new double[] {80, 100}) {
			show("nobody", mass, play(new HoleBots.Skill[0], mass, rules, 500, 900));
			show("average", mass, play(new HoleBots.Skill[] {HoleBots.Skill.AVERAGE}, mass, rules, 500, 900));
			show("good", mass, play(new HoleBots.Skill[] {HoleBots.Skill.GOOD}, mass, rules, 500, 900));
			show("master", mass, play(new HoleBots.Skill[] {MASTER}, mass, rules, 500, 900));
			show("two average", mass, play(new HoleBots.Skill[] {HoleBots.Skill.AVERAGE, HoleBots.Skill.AVERAGE}, mass, rules, 500, 900));
		}
	}

	private static void show(String who, double mass, Result result) {
		System.out.printf("%-12s mass %3.0f: half of them hold %4.0f s (%3.0f to %3.0f), 60 s: %3.0f %%, 300 s: %3.0f %%, first alarm %3.0f s, warned %4.1f s%n", who, mass, result.median(), result.held[result.held.length / 10], result.held[result.held.length * 9 / 10],
				100 * result.atLeast(60), 100 * result.atLeast(300), result.firstAlarm, result.warned > 1_000 ? 0 : result.warned);
	}
}
