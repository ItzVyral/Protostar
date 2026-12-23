package fr.vyral.protostar.client.music;

import java.util.Arrays;

/** The hall around the music: eight echoes that feed each other, softer and duller each time, and that drift a little so that they never ring. */
final class Room {
	private static final int BLOCK = Synth.BLOCK;
	private static final int[] LENGTHS = {1_103, 1_327, 1_559, 1_783, 2_011, 2_293, 2_539, 2_801};
	/** None is shorter than a block, so that a whole block can be read before it is written. */
	private static final int[] SPREAD = {142, 163, 379, 277, 157, 211, 331, 199};
	private static final int LINES = LENGTHS.length;
	private static final int RING = 64 * BLOCK;
	private final float[][] lines = new float[LINES][RING];
	private final float[][] spread = new float[8][RING];
	private final float[][] before = new float[2][RING];
	private final int[] length = new int[LINES];
	private final float[] back = new float[LINES];
	private final float[] dull = new float[LINES];
	private final float damp;
	private final int wait;
	private final float lowCut = (float) (1 - Math.exp(-2 * Math.PI * 130 / Score.RATE));
	private final float[] cut = new float[2];
	private final float[][] in = new float[2][BLOCK];
	private final float[][] out = new float[LINES][BLOCK];
	private final float[] sum = new float[BLOCK];
	private final float[] late = new float[BLOCK];
	private int at;
	private double turn;

	/** {@code decay} in seconds until nothing is left, {@code size} of the hall, {@code damp} how fast the high sounds die, {@code wait} in milliseconds. */
	Room(float decay, float size, float damp, float wait) {
		this.damp = damp;
		this.wait = Math.max(BLOCK, (int) (wait * Score.RATE / 1000));
		for (int i = 0; i < LINES; i++) {
			length[i] = (int) (LENGTHS[i] * size);
			back[i] = (float) Math.pow(10, -3.0 * length[i] / Score.RATE / decay);
		}
	}

	/** Not an echo left. */
	void empty() {
		for (float[][] group : new float[][][] {lines, spread, before}) {
			for (float[] line : group) {
				Arrays.fill(line, 0);
			}
		}
		Arrays.fill(dull, 0);
	}

	/** Adds the hall to the two outputs, a block at a time. */
	void render(float[] inLeft, float[] inRight, float[] left, float[] right) {
		channel(0, inLeft);
		channel(1, inRight);
		double turned = turn + BLOCK * 2 * Math.PI * 0.37 / Score.RATE;
		Arrays.fill(sum, 0);
		for (int l = 0; l < LINES; l++) {
			float[] heard = out[l];
			if (l < 4) {
				drift(l, drift(l, turn), drift(l, turned), heard);
			} else {
				read(lines[l], length[l], heard, BLOCK);
			}
			float held = dull[l];
			float open = 1 - damp;
			float again = back[l];
			for (int i = 0; i < BLOCK; i++) {
				held += (heard[i] - held) * open;
				heard[i] = held * again;
			}
			dull[l] = held;
			for (int i = 0; i < BLOCK; i++) {
				sum[i] += heard[i];
			}
		}
		turn = turned;
		for (int l = 0; l < LINES; l++) {
			float[] line = lines[l];
			float[] heard = out[l];
			float[] fed = in[l & 1];
			float side = (l & 2) == 0 ? 0.5F : -0.5F;
			for (int i = 0; i < BLOCK; i++) {
				line[at + i] = heard[i] - sum[i] * (2F / LINES) + fed[i] * side + 1e-15F;
			}
		}
		float[] a = in[0];
		float[] b = in[1];
		for (int i = 0; i < BLOCK; i++) {
			a[i] = out[0][i] - out[2][i] + out[4][i] - out[6][i];
			b[i] = out[1][i] - out[3][i] + out[5][i] - out[7][i];
		}
		// Both ears hear some of the same hall: the music keeps its middle, and holds together on a single speaker.
		for (int i = 0; i < BLOCK; i++) {
			left[i] += a[i] + 0.4F * b[i];
			right[i] += b[i] + 0.4F * a[i];
		}
		at = (at + BLOCK) % RING;
	}

	private static double drift(int line, double turn) {
		return 6 + 5 * ((line & 1) == 0 ? Math.sin(turn) : Math.cos(turn * 0.83));
	}

	/** Reads a line whose length slides a little during the block. */
	private void drift(int which, double from, double to, float[] heard) {
		float[] line = lines[which];
		float reach = (float) (length[which] + from);
		float step = (float) (to - from) / BLOCK;
		for (int i = 0; i < BLOCK; i++) {
			int whole = (int) reach;
			float part = reach - whole;
			int here = at + i - whole + RING & RING - 1;
			heard[i] = line[here] * (1 - part) + line[here - 1 & RING - 1] * part;
			reach += step;
		}
	}

	private void read(float[] line, int behind, float[] heard, int count) {
		int from = at - behind + RING & RING - 1;
		int first = Math.min(count, RING - from);
		System.arraycopy(line, from, heard, 0, first);
		System.arraycopy(line, 0, heard, first, count - first);
	}

	/** Waits, loses its lowest part, and is smeared over a few milliseconds. */
	private void channel(int ear, float[] sound) {
		float[] value = in[ear];
		System.arraycopy(sound, 0, before[ear], at, BLOCK);
		read(before[ear], wait, value, BLOCK);
		float low = cut[ear];
		for (int i = 0; i < BLOCK; i++) {
			low += (value[i] - low) * lowCut;
			value[i] -= low;
		}
		cut[ear] = low;
		for (int s = ear; s < 8; s += 2) {
			float[] line = spread[s];
			read(line, SPREAD[s], late, BLOCK);
			for (int i = 0; i < BLOCK; i++) {
				float fed = value[i] + late[i] * 0.62F;
				line[at + i] = fed;
				value[i] = late[i] - fed * 0.62F;
			}
		}
	}
}
