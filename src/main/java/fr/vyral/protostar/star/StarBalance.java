package fr.vyral.protostar.star;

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

	/** With this part of the field it wants, a star calms down instead of slipping away. */
	private static final double HELD = 0.98;
	/** Above it, an alarm stops. */
	public static final double RESCUED = 0.25;
	/** From the alarm to the burst, whatever happens. */
	public static final int ALARM_TICKS = 1_500;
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

	/** In blocks. */
	public static double radius(double mass) {
		return 1.6 + 0.34 * Math.sqrt(Math.max(0, mass));
	}

	/** Hydrogen taken when it is there, in millibuckets. */
	public static double hydrogenUse(int valve) {
		return HYDROGEN_PER_NOTCH * valve;
	}

	/** It burns more as it grows, so every position of the valve leads to its own mass. */
	public static double massChange(double mass, double hydrogen) {
		return (hydrogen - HYDROGEN_PER_MASS * mass) / GAS_PER_MASS;
	}

	/** Where the mass settles. */
	public static double settledMass(int valve) {
		return Math.min(MOST_MASS, hydrogenUse(valve) / HYDROGEN_PER_MASS);
	}

	/** Where the temperature settles. */
	public static double settledKelvin(StarStage stage, double mass, int squeeze, boolean helium) {
		return Math.min(HOTTEST, stage.warmth() + HEAT_PER_MASS * mass + HEAT_PER_SQUEEZE * squeeze + (helium ? HELIUM_HEAT : 0));
	}

	public static double kelvinChange(double kelvin, double settled) {
		return (settled - kelvin) / HEAT_INERTIA;
	}

	/** Electricity wanted by the field, before the modules and the settings of the world. */
	public static double fieldWanted(double mass, int squeeze, boolean shuddering) {
		return (60 + 1.4 * mass) * (1 + 0.25 * squeeze) * (shuddering ? 1.5 : 1);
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
		double change = 0;
		if (hold < HELD) {
			change -= (1 - hold) / SLIP_TICKS;
		} else if (stability < calmest(squeeze)) {
			change += Math.min(calmest(squeeze) - stability, (rescue && squeeze == 0 ? 3 : 1) / CALM_TICKS);
		}
		double strain = squeeze == 3 ? 1.0 / 12_000 : squeeze >= 4 ? 1.0 / 6_000 : 0;
		return change - (stage == StarStage.PROTOSTAR ? 2 * strain : strain);
	}

	/** Energy that the lenses can share, per tick. */
	public static double light(double mass, double kelvin, int squeeze) {
		double warmth = kelvin / 8_000;
		return (120 + 14 * mass * warmth * warmth) * (1 + 0.1 * squeeze);
	}

	public static StarStage stage(StarStage now, double mass, double kelvin) {
		return switch (now) {
			case PROTOSTAR -> mass >= DWARF_MASS && kelvin >= DWARF_KELVIN ? StarStage.YELLOW_DWARF : now;
			case YELLOW_DWARF -> mass < DWARF_LEAST_MASS ? StarStage.PROTOSTAR : now;
		};
	}

	public static boolean goesOut(double mass, double kelvin) {
		return mass < LEAST_MASS || kelvin < COLDEST;
	}
}
