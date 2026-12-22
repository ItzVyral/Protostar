package fr.vyral.protostar.plasma;

/**
 * Where the heat of a plasma chamber comes from and where it goes, in kelvins per tick. Only maths, so that every
 * promise of the balance can be tested: what is safe, what is risky, and that no crown makes energy out of nothing.
 */
public final class HeatBalance {
	public static final float COLD = 300;
	/** The plasma starts to work. */
	public static final float WORKING = 7_000;
	/** Hydrogen starts to turn into helium, which heats by itself. */
	public static final float FUSION = 8_000;
	/** Above it, the magnets lose their grip. */
	public static final float LIMIT = 10_000;
	public static final float HOTTEST = 12_000;
	public static final int NOTCHES = 4;

	private static final float HEAT_PER_NOTCH = 4;
	private static final float FUSION_HEAT = 2;
	private static final float NATURAL_LOSS = 5.5F;
	private static final float RADIATOR_LOSS = 0.5F;
	private static final float JACKET_LOSS = 1.5F;
	private static final float THERMOPILE_LOSS = 0.8F;
	private static final float ORE_LOSS = 0.75F;
	private static final int STANDING_USE = 20;
	private static final int USE_PER_NOTCH = 35;
	/** The shortest time between the limit and the accident, however hot it gets. */
	public static final int LEAST_ALARM_TICKS = 1_200;
	private static final int RELIEF_TICKS = 600;

	/**
	 * What acts on the plasma during a tick.
	 *
	 * @param notch    position of the lever, 0 when nothing heats
	 * @param fed      the part of the wanted energy that was received, between 0 and 1
	 * @param jackets  only those that have water
	 * @param haste    how much faster than normal the modules make the ore melt
	 * @param ores     the least temperature of each busy lane
	 */
	public record Load(int notch, float fed, int radiators, int jackets, int thermopiles, float haste, float... ores) {
	}

	private HeatBalance() {
	}

	/** 0 when cold, 1 at the limit. */
	private static float warmth(float kelvin) {
		return (kelvin - COLD) / (LIMIT - COLD);
	}

	/** How much of the hydrogen fuses, between 0 and 1. */
	public static float fusion(float kelvin) {
		return Math.clamp((kelvin - FUSION) / (LIMIT - FUSION), 0F, 1F);
	}

	/** How fast an ore melts. 1 is halfway to the limit, and 2 at the limit. */
	public static float speed(float kelvin, float least) {
		return 2 * Math.clamp((kelvin - least) / (LIMIT - least), 0F, 1.25F);
	}

	/** The heat taken by one jacket, which is also the water it boils, in millibuckets. */
	public static float jacketLoss(float kelvin) {
		return JACKET_LOSS * Math.clamp((kelvin - 9_000) / 1_000, 0F, 1.5F);
	}

	/** What the temperature gains during a tick. */
	public static float change(float kelvin, Load load) {
		float warmth = warmth(kelvin);
		// With the lever low, less hydrogen comes in: the first notch can never run away by itself.
		float gain = load.fed * (HEAT_PER_NOTCH * load.notch + Math.min(FUSION_HEAT, load.notch) * fusion(kelvin));
		float loss = NATURAL_LOSS * warmth + load.radiators * RADIATOR_LOSS * warmth * warmth * warmth * warmth + load.jackets * jacketLoss(kelvin)
				+ load.thermopiles * THERMOPILE_LOSS * warmth;
		for (float least : load.ores) {
			loss += ORE_LOSS * speed(kelvin, least) * load.haste;
		}
		return gain - loss;
	}

	/** Where the temperature will settle if nothing changes. */
	public static float settle(float kelvin, Load load) {
		float direction = Math.signum(change(kelvin, load));
		if (direction == 0) {
			return kelvin;
		}
		float near = kelvin;
		while (true) {
			float far = Math.clamp(near + direction * 200, COLD, HOTTEST);
			if (far == near) {
				return far;
			}
			if (Math.signum(change(far, load)) != direction) {
				return between(near, far, direction, load);
			}
			near = far;
		}
	}

	private static float between(float near, float far, float direction, Load load) {
		for (int step = 0; step < 8; step++) {
			float middle = (near + far) / 2;
			if (Math.signum(change(middle, load)) == direction) {
				near = middle;
			} else {
				far = middle;
			}
		}
		return (near + far) / 2;
	}

	/** Electricity wanted per tick, before the modules and the settings of the world. */
	public static int energyUse(int notch) {
		return notch == 0 ? 0 : STANDING_USE + USE_PER_NOTCH * notch;
	}

	/** Electricity given back per tick by the thermopiles: half the price of the heat they take. */
	public static float recovered(float kelvin, int thermopiles) {
		return thermopiles * THERMOPILE_LOSS * Math.max(0, warmth(kelvin)) * USE_PER_NOTCH / HEAT_PER_NOTCH / 2;
	}

	/** How much closer to the accident a tick brings, or further from it below the limit. */
	public static float strain(float kelvin) {
		return kelvin > LIMIT ? Math.clamp((kelvin - LIMIT) / 1_500, 0F, 1F) / LEAST_ALARM_TICKS : -1F / RELIEF_TICKS;
	}
}
