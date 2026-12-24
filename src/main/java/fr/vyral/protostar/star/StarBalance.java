package fr.vyral.protostar.star;

import fr.vyral.protostar.config.ProtostarConfig;

/**
 * What a star needs, gives and risks, per tick. Only maths, so that every promise of the balance can be tested: what is
 * safe, what is risky, and that the smallest star already gives a little more than it costs.
 */
public final class StarBalance {
	/** The heaviest a confinement can hold. */
	public static final double MOST_MASS = 100;
	/** Below one of these two, it goes out by itself. */
	public static final double LEAST_MASS = 5;
	public static final double COLDEST = 2_200;
	public static final double HOTTEST = 12_000;
	public static final int NOTCHES = 4;

	public static final double BIRTH_MASS = 12;
	public static final double BIRTH_KELVIN = 3_200;
	public static final double BIRTH_STABILITY = 0.6;

	/** What makes a yellow dwarf, and what makes it fall back. */
	public static final double DWARF_MASS = 40;
	public static final double DWARF_KELVIN = 7_000;
	public static final double DWARF_LEAST_MASS = 30;

	/** What a seed asks of a yellow dwarf, and what makes a giant or a pulsar one again. */
	public static final double GIANT_SEED_MASS = 80;
	public static final double GIANT_SEED_KELVIN = 9_000;
	public static final double GIANT_SEED_STABILITY = 0.5;
	public static final double GIANT_LEAST_MASS = 60;
	public static final double GIANT_LEAST_KELVIN = 14_000;
	public static final double PULSAR_SEED_MASS = 60;
	public static final double PULSAR_SEED_KELVIN = 5_000;
	public static final double PULSAR_SEED_STABILITY = 0.3;
	public static final double PULSAR_LEAST_MASS = 40;
	/** A star that falls back lands here. */
	public static final double FALLEN_KELVIN = 8_000;
	/** From the seed to the new star. */
	public static final int TURNING_TICKS = 300;
	/** What the iron heart asks of a giant, and what makes a hole a star again. */
	public static final double HOLE_SEED_MASS = GIANT_LEAST_MASS;
	public static final double HOLE_SEED_STABILITY = 0.6;
	public static final double HOLE_LEAST_MASS = 35;
	/** A hole that falls back is a dwarf at once, never an ember. */
	private static final double HOLE_FALLEN_MASS = 40;
	/** Below it, nothing can be forged around it. Above the other one, it says that it is heavy. */
	public static final double HOLE_FORGE_MASS = 42;
	public static final double HOLE_HEAVY = 90;
	/** The disc of a hole that has just opened. */
	public static final double HOLE_BIRTH_KELVIN = 22_000;
	public static final int HOLE_TURNING_TICKS = 400;
	/** In the middle of its own night, one learns what the giant has become. */
	public static final int HOLE_REVEAL = 236;
	/** After this long without hydrogen nor any meal, it is hungry. */
	public static final int FASTING_TICKS = 600;
	/** The free space that the disc needs: a wide and flat one. */
	public static final int HOLE_ROOM = 45;
	public static final int HOLE_ROOM_HIGH = 18;
	private static final double HOLE_FIELD = 6;
	private static final double HOLE_CALM_TICKS = 4_800;
	private static final double HUNGER_TICKS = 9_600;
	private static final double HOLE_HEAT_PER_NOTCH = 9_000;
	private static final double HOLE_HELIUM_HEAT = 4_000;
	private static final double HOLE_INERTIA = 600;
	private static final double HOLE_LIGHT = 6_000;
	/** The free space that a giant needs around its middle, in blocks. */
	public static final int GIANT_ROOM = 42;
	/** Whatever the size of a star, the base below it stays clear: this much between the anchor and its surface. */
	private static final int GROUND = 18;
	/** The disc of a hole leans: its middle is a little higher. */
	private static final double HOLE_LIFT = 1.2;
	private static final int PULSAR_HEIGHT = 26;
	private static final double GIANT_FIELD = 4;
	private static final double GIANT_CALM_TICKS = 9_600;
	/** What each beam that finds no lens takes from a pulsar, for each position of the valve. The slowest ones forgive everything. */
	private static final double[] MISSED = {0, 0, 1.0 / 9_600, 1.0 / 2_400, 1.0 / 1_200};

	/** With this part of the field it wants, a star calms down instead of slipping away. */
	private static final double HELD = 0.98;
	/** Above it, an alarm stops. */
	public static final double RESCUED = 0.25;
	/** From the alarm to the burst, whatever happens. Time to let go of the star, or to run out of the biggest zone. */
	public static final int ALARM_TICKS = 600;
	/** A protostar shudders: its stability drops at once, and it wants more for a moment. */
	public static final double SHUDDER = 0.12;
	public static final int SHUDDER_TICKS = 60;
	public static final int SHUDDER_LEAST_WAIT = 2_000;
	public static final int SHUDDER_MOST_WAIT = 3_200;

	/** Hydrogen for one point of mass, in millibuckets. */
	private static final double GAS_PER_MASS = 40_000;
	private static final double HYDROGEN_PER_NOTCH = 5;
	private static final double HYDROGEN_PER_MASS = 0.2;
	public static final double HELIUM_USE = 0.5;
	private static final double HEAT_PER_MASS = 35;
	private static final double HEAT_PER_SQUEEZE = 400;
	private static final double HELIUM_HEAT = 1_500;
	private static final double HEAT_INERTIA = 2_400;
	private static final double CALM_TICKS = 2_400;
	private static final double SLIP_TICKS = 1_800;

	private StarBalance() {
	}

	/** Of a star that is not a giant, in blocks. */
	public static double radius(double mass) {
		return radius(StarStage.YELLOW_DWARF, mass);
	}

	public static double radius(StarStage stage, double mass) {
		return stage.radius(mass);
	}

	/** From the anchor to the middle of the star: it rises as it grows. */
	public static double height(StarStage stage, double mass) {
		return stage == StarStage.PULSAR ? PULSAR_HEIGHT : GROUND + (stage == StarStage.BLACK_HOLE ? HOLE_LIFT : 1) * radius(stage, mass);
	}

	/** From the seed to the new star. */
	public static int turningTicks(StarStage next) {
		return next == StarStage.BLACK_HOLE ? HOLE_TURNING_TICKS : TURNING_TICKS;
	}

	/** Hydrogen taken when it is there, in millibuckets. */
	public static double hydrogenUse(int valve) {
		return HYDROGEN_PER_NOTCH * valve;
	}

	public static double hydrogenUse(StarStage stage, int valve) {
		return (stage == StarStage.BLUE_GIANT ? 3 : stage == StarStage.BLACK_HOLE ? 2 : 1) * hydrogenUse(valve);
	}

	/** It burns more as it grows, so every position of the valve leads to its own mass. */
	public static double massChange(double mass, double hydrogen) {
		return (hydrogen - HYDROGEN_PER_MASS * mass) / GAS_PER_MASS;
	}

	/** What a hole gains from its hydrogen. */
	public static double worth(double hydrogen) {
		return hydrogen / GAS_PER_MASS;
	}

	/** A pulsar only spins on its hydrogen, and wears out: it wants to be fed by hand. */
	public static double massChange(StarStage stage, double mass, double hydrogen, int valve) {
		return switch (stage) {
			case BLUE_GIANT -> (hydrogen - 3 * HYDROGEN_PER_MASS * mass) / GAS_PER_MASS;
			case PULSAR -> -(1 + valve) / 24_000.0;
			// Nothing ever comes out by itself.
			case BLACK_HOLE -> worth(hydrogen);
			default -> massChange(mass, hydrogen);
		};
	}

	/** Where the mass settles. */
	public static double settledMass(int valve) {
		return Math.min(MOST_MASS, hydrogenUse(valve) / HYDROGEN_PER_MASS);
	}

	/** Where the temperature settles. */
	public static double settledKelvin(StarStage stage, double mass, int squeeze, boolean helium) {
		if (stage == StarStage.PULSAR) {
			return stage.warmth();
		}
		return Math.min(stage.hottest(), stage.warmth() + HEAT_PER_MASS * mass + HEAT_PER_SQUEEZE * squeeze + (helium ? HELIUM_HEAT : 0));
	}

	/** @param hydrogen received this tick, in millibuckets: the disc of a hole is made of nothing else */
	public static double settledKelvin(StarStage stage, double mass, int squeeze, boolean helium, double hydrogen) {
		if (stage != StarStage.BLACK_HOLE) {
			return settledKelvin(stage, mass, squeeze, helium);
		}
		return Math.min(stage.hottest(), stage.warmth() + HOLE_HEAT_PER_NOTCH * hydrogen / hydrogenUse(stage, 1) + (helium ? HOLE_HELIUM_HEAT : 0));
	}

	public static double kelvinChange(double kelvin, double settled) {
		return (settled - kelvin) / HEAT_INERTIA;
	}

	public static double kelvinChange(StarStage stage, double kelvin, double settled) {
		return stage == StarStage.BLACK_HOLE ? (settled - kelvin) / HOLE_INERTIA : kelvinChange(kelvin, settled);
	}

	/** Electricity wanted by the field, before the modules and the settings of the world. */
	public static double fieldWanted(double mass, int squeeze, boolean shuddering) {
		return (60 + 1.4 * mass) * (1 + 0.25 * squeeze) * (shuddering ? 1.5 : 1);
	}

	public static double fieldWanted(StarStage stage, double mass, int squeeze, boolean shuddering) {
		return (stage == StarStage.BLUE_GIANT ? GIANT_FIELD : stage == StarStage.BLACK_HOLE ? HOLE_FIELD : 1) * fieldWanted(mass, squeeze, shuddering);
	}

	/** How well the star is held, between 0 and 1. */
	public static double hold(double received, double wanted, int pylons, int allPylons) {
		double fed = wanted <= 0 ? 1 : Math.clamp(received / wanted, 0, 1);
		return fed * pylons / allPylons;
	}

	/** The calmest a star can be while it is squeezed. Beyond the second notch, it never calms down. */
	public static double calmest(int squeeze) {
		return switch (squeeze) {
			case 0 -> 1;
			case 1 -> 0.9;
			case 2 -> 0.75;
			default -> 0;
		};
	}

	/** @param rescue whether the alarm rings: letting go of the star then helps three times more */
	public static double stabilityChange(StarStage stage, double stability, double hold, int squeeze, boolean rescue) {
		return stabilityChange(stage, stability, hold, squeeze, rescue, false);
	}

	/** @param hungry only for a hole: however well it is held, it pulls on everything around */
	public static double stabilityChange(StarStage stage, double stability, double hold, int squeeze, boolean rescue, boolean hungry) {
		double change = hungry ? -(ProtostarConfig.get().hard() ? 2 : 1) / HUNGER_TICKS : 0;
		if (hold < HELD) {
			change -= (1 - hold) / SLIP_TICKS;
		} else if (stability < calmest(squeeze) && !hungry) {
			change += Math.min(calmest(squeeze) - stability, (rescue && squeeze == 0 ? 3 : 1) / (rescue ? CALM_TICKS : calmTicks(stage)));
		}
		double strain = squeeze == 3 ? 1.0 / 12_000 : squeeze >= 4 ? 1.0 / 6_000 : 0;
		return change - (stage == StarStage.PROTOSTAR ? 2 * strain : strain);
	}

	/**
	 * What a dome changes: a star calms down twice as fast in it, and slips away twice as slowly.
	 *
	 * @param grip how much of the dome is there, between 0 and 1
	 */
	public static double gripped(double change, double grip) {
		return change * (change > 0 ? 1 + grip : 1 - 0.5 * grip);
	}

	/** How long a star that is held again takes to get out of its alarm, in ticks. Letting go of it is three times quicker. */
	public static double rescueTicks(double stability, int squeeze) {
		return calmest(squeeze) <= RESCUED ? Double.POSITIVE_INFINITY : Math.max(0, RESCUED - stability) * CALM_TICKS / (squeeze == 0 ? 3 : 1);
	}

	private static double calmTicks(StarStage stage) {
		return stage == StarStage.BLUE_GIANT ? GIANT_CALM_TICKS : stage == StarStage.BLACK_HOLE ? HOLE_CALM_TICKS : CALM_TICKS;
	}

	/** Energy that the lenses can share, per tick. */
	public static double light(double mass, double kelvin, int squeeze) {
		double warmth = kelvin / 8_000;
		return (120 + 14 * mass * warmth * warmth) * (1 + 0.1 * squeeze);
	}

	/** That of a pulsar comes in pulses: this is what it gives in the long run, each tick. */
	public static double light(StarStage stage, double mass, double kelvin, int squeeze, int valve) {
		return switch (stage) {
			case PULSAR -> 40 * mass * (1 + 0.5 * valve) * (1 + 0.1 * squeeze);
			// All of it comes from the disc: a hole that is not fed gives nothing.
			case BLACK_HOLE -> HOLE_LIGHT * stage.heat(kelvin) * (0.5 + mass / MOST_MASS) * (1 + 0.1 * squeeze);
			default -> light(mass, kelvin, squeeze);
		};
	}

	/** The mass of a star that has just fallen back to gold. */
	public static double fallenMass(StarStage from, double mass) {
		return from == StarStage.BLACK_HOLE ? Math.max(HOLE_FALLEN_MASS, mass) : mass;
	}

	/** @param missed the part of the last turn of the beam that no lens took */
	public static double missedChange(double missed, int valve) {
		return -missed * MISSED[Math.clamp(valve, 0, NOTCHES)];
	}

	public static StarStage stage(StarStage now, double mass, double kelvin) {
		return switch (now) {
			case PROTOSTAR -> mass >= DWARF_MASS && kelvin >= DWARF_KELVIN ? StarStage.YELLOW_DWARF : now;
			case YELLOW_DWARF -> mass < DWARF_LEAST_MASS ? StarStage.PROTOSTAR : now;
			case BLUE_GIANT -> mass < GIANT_LEAST_MASS || kelvin < GIANT_LEAST_KELVIN ? StarStage.YELLOW_DWARF : now;
			case PULSAR -> mass < PULSAR_LEAST_MASS ? StarStage.YELLOW_DWARF : now;
			case BLACK_HOLE -> mass < HOLE_LEAST_MASS ? StarStage.YELLOW_DWARF : now;
		};
	}

	public static boolean goesOut(double mass, double kelvin) {
		return mass < LEAST_MASS || kelvin < COLDEST;
	}
}
