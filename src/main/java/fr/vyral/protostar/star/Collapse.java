package fr.vyral.protostar.star;

/** The end of a star that nobody caught in time. */
public final class Collapse {
	/** It shrinks and pulls the landscape towards it: 8 seconds. */
	public static final int TICKS = 160;
	/** The last half second of it: no light and no sound at all. */
	public static final int HELD = 11;
	/** The explosion, its cloud, then what smokes and glows on the ground: one minute. */
	public static final int BURST_TICKS = 1_200;
	/** A star that goes out quietly takes this long. */
	public static final int FADING_TICKS = 100;

	private Collapse() {
	}
}
