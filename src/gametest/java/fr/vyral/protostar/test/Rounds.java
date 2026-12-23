package fr.vyral.protostar.test;

import java.util.Arrays;

/** Fair measures: Java stops everything now and then to clean its memory, and that must not count as the work of a machine. */
public final class Rounds {
	private static final int ROUNDS = 5;

	private Rounds() {
	}

	/** @param nanos the time of each tick. @return the milliseconds per tick of the middle round, of five that share the ticks */
	public static double median(long[] nanos) {
		int length = nanos.length / ROUNDS;
		double[] rounds = new double[ROUNDS];
		for (int round = 0; round < ROUNDS; round++) {
			rounds[round] = Arrays.stream(nanos, round * length, (round + 1) * length).sum() / 1.0E6 / length;
		}
		Arrays.sort(rounds);
		return rounds[ROUNDS / 2];
	}
}
