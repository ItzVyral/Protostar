package fr.vyral.protostar.star;

import net.minecraft.core.BlockPos;

/**
 * The music of a pulsar. Its beam turns like the light of a lighthouse, and a lens that opens its iris just before it
 * passes gets all of it. Only maths: the server and the clients find the same beam from the time alone.
 */
public final class Rhythm {
	/** How long a turn lasts for each position of the valve, in ticks. */
	private static final int[] PERIODS = {80, 64, 48, 40, 32};
	/** The iris must open this long before the beam, in ticks, both included. */
	public static final int LEAST_LEAD = 4;
	public static final int MOST_LEAD = 10;
	/** What a lens catches with its iris half closed. */
	public static final double BLIND = 0.3;
	/** Half of the turn, up and down a scale of five notes: whatever the order of the lenses, it sounds right. */
	private static final int[] SCALE = {-12, -10, -8, -5, -3, 0, 2, 4, 7};
	private static final int SIDES = 16;

	private Rhythm() {
	}

	public static int period(int valve) {
		return PERIODS[Math.clamp(valve, 0, PERIODS.length - 1)];
	}

	/**
	 * Where the lower beam points, in degrees, from the north and the way of the clock.
	 *
	 * @param beat a moment when it pointed north
	 */
	public static double angle(double time, long beat, int period) {
		double turns = (time - beat) / period;
		return (turns - Math.floor(turns)) * 360;
	}

	/** In which direction something stands around the star, in the same degrees. */
	public static double bearing(BlockPos anchor, BlockPos place) {
		double degrees = Math.toDegrees(Math.atan2(place.getX() - anchor.getX(), anchor.getZ() - place.getZ()));
		return degrees < 0 ? degrees + 360 : degrees;
	}

	/** How many ticks before the beam reaches a direction: 0 when it is there right now. */
	public static int untilPass(long time, long beat, int period, double bearing) {
		long pass = beat + Math.round(bearing / 360 * period);
		return (int) Math.floorMod(pass - time, (long) period);
	}

	public static boolean inRhythm(int lead) {
		return lead >= LEAST_LEAD && lead <= MOST_LEAD;
	}

	/**
	 * How wrong an iris was: below 0 when it opened too early, above 0 when it was too late, 0 in rhythm.
	 *
	 * @param lead   how long before the beam it opened, less than a turn
	 * @param period the length of a turn: past the middle of it, it is late for the beam before
	 */
	public static int error(int lead, int period) {
		if (inRhythm(lead)) {
			return 0;
		}
		if (lead < LEAST_LEAD) {
			return LEAST_LEAD - lead;
		}
		int late = period - lead + LEAST_LEAD;
		int early = lead - MOST_LEAD;
		return late < early ? late : -early;
	}

	/** The pitch that a direction plays. */
	public static float note(double bearing) {
		int side = (int) Math.floorMod(Math.round(bearing / 360 * SIDES), (long) SIDES);
		return (float) Math.pow(2, SCALE[side <= SIDES / 2 ? side : SIDES - side] / 12.0);
	}
}
