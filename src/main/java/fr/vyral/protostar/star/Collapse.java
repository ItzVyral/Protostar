package fr.vyral.protostar.star;

/** The end of a star that nobody caught in time. */
public final class Collapse {
	/** It shrinks and pulls the landscape towards it: 8 seconds. */
	public static final int TICKS = 160;
	/** The last half second of it: no light and no sound at all. */
	public static final int HELD = 11;
	/** The explosion, its cloud, then what smokes and glows on the ground: one minute, twice that for the biggest. */
	public static final int BURST_TICKS = 1_200;
	/** A black hole takes a gulp of land this often, in ticks. */
	public static final int GULP = 40;
	/** The smallest meal and the biggest one, and the holes they belong to, as their reach. */
	private static final int SHORT_MEAL = 1_800;
	private static final int LONG_MEAL = 3_600;
	private static final double SMALL_HOLE = 31;
	private static final double BIG_HOLE = 100;
	/** Once it has eaten everything, it closes in two seconds, holds its breath for one, and there is a last flash. */
	public static final int HOLE_EATS = 40;
	public static final int HOLE_BLAST = 60;
	/** A star that goes out quietly takes this long. */
	public static final int FADING_TICKS = 100;

	/** A big thing falls slowly: how many times longer everything lasts in this explosion. */
	private static final double SLOWEST = 1.9;
	/** From this power on, the heart of the star goes off once more inside its own fire. */
	private static final double TWO_BLOWS = 40;
	/** When, in ticks of a small explosion. */
	public static final int SECOND_BLOW = 30;

	private Collapse() {
	}

	public static double slowness(StarFury fury) {
		return Math.clamp(Math.pow(fury.scale(), 0.35), 1, SLOWEST);
	}

	/** From the blow to the last ember, in ticks. */
	public static int burstTicks(StarFury fury) {
		return (int) Math.ceil(BURST_TICKS * slowness(fury));
	}

	/** How long after the first blow the second one comes, in ticks. Below 0 when there is only one. */
	public static int secondBlow(StarFury fury) {
		return fury.power() < TWO_BLOWS || fury.eats() ? -1 : (int) Math.round(SECOND_BLOW * slowness(fury));
	}

	/** From the last moment of the collapse to the blow, in ticks. */
	public static int fuse(StarStage stage) {
		return stage == StarStage.BLACK_HOLE ? HOLE_BLAST : 0;
	}

	/** How long a black hole eats, in ticks: a minute and a half, or three for the biggest. */
	public static int devourTicks(StarFury fury) {
		double part = Math.clamp((fury.reach() - SMALL_HOLE) / (BIG_HOLE - SMALL_HOLE), 0, 1);
		return (int) Math.round((SHORT_MEAL + part * (LONG_MEAL - SHORT_MEAL)) / GULP) * GULP;
	}

	/** How far the land is gone, from the middle to the edge, as a part of its reach. It moves with each gulp, and stays still between them. */
	public static double devoured(StarFury fury, double age) {
		return age < 0 ? 0 : Math.min(1, (Math.floor(age / GULP) + 1) * GULP / devourTicks(fury));
	}

	/** It comes down to feed: this much lower than it hung in its ring, in blocks. */
	public static double sunk(double radius, double age) {
		double part = Math.clamp(age / 200, 0, 1);
		return (4 + 0.2 * radius) * part * part * (3 - 2 * part);
	}
}
