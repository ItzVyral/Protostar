package fr.vyral.protostar.star;

/** The end of a star that nobody caught in time. */
public final class Collapse {
	/** It shrinks and pulls the landscape towards it: 8 seconds. */
	public static final int TICKS = 160;
	/** The last half second of it: no light and no sound at all. */
	public static final int HELD = 11;
	/** The explosion, its cloud, then what smokes and glows on the ground: one minute. */
	public static final int BURST_TICKS = 1_200;
	/** A black hole does not blow up at once: it eats the land for twelve seconds, holds its breath, and gives everything back. */
	public static final int HOLE_EATS = 240;
	public static final int HOLE_BLAST = 270;
	/** How long what it gives back takes to rain down. */
	public static final int HOLE_RAIN = 190;
	/** A star that goes out quietly takes this long. */
	public static final int FADING_TICKS = 100;

	private Collapse() {
	}

	/** From the last moment of the collapse to the blow, in ticks. */
	public static int fuse(StarStage stage) {
		return stage == StarStage.BLACK_HOLE ? HOLE_BLAST : 0;
	}

	/** How much of the land around a hole is still there: it is eaten from the edge to the middle. 1 at first, 0 at the end. */
	public static double eaten(double age) {
		return 1 - Math.clamp(age / (HOLE_EATS - 24), 0, 1);
	}
}
