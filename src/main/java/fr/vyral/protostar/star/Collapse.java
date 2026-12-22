package fr.vyral.protostar.star;

/** The end of a star that nobody caught in time. */
public final class Collapse {
	/** It shrinks and pulls the landscape towards it: 8 seconds. */
	public static final int TICKS = 160;
	/** How long its last light is seen. */
	public static final int BURST_TICKS = 50;
	/** A star that goes out quietly takes this long. */
	public static final int FADING_TICKS = 100;

	private Collapse() {
	}
}
