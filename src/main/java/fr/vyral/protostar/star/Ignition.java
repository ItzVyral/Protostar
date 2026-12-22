package fr.vyral.protostar.star;

/** The score of the great moment, in ticks. The server counts them, and every client plays them from the same start. */
public final class Ignition {
	/** A pylon lights up at each of these steps, from the first tick on. */
	public static final int PYLON_STEP = 25;
	/** All the pylons shine: the plasma starts to flow. */
	public static final int CONVERGENCE = 200;
	/** 3, 2, 1. */
	public static final int COUNTDOWN = 440;
	public static final int HEARTBEAT = 20;
	/** Everything goes quiet. */
	public static final int SILENCE = 500;
	/** The star is born, and everything is paid for in this single tick. */
	public static final int BIRTH = 560;
	/** Swelling, then settling, counted from the birth. */
	public static final int SETTLED = 240;

	private Ignition() {
	}
}
