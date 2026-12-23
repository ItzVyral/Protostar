package fr.vyral.protostar.star;

import net.minecraft.util.ARGB;

/**
 * The colours of a star, the same in the sky, in the interfaces and on what was forged in its light. The shaders hold the
 * same lists: a test compares them.
 */
public final class StarTint {
	/** From a dull ember to a white flame: the heat of the whole mod, and of the first two ages of a star. */
	public static final int HEAT = 0;
	/** The deep blue of a giant, up to almost white. */
	public static final int GIANT = 1;
	/** The violet white of a pulsar. */
	public static final int PULSAR = 2;
	/** The disc of a black hole, from a dying ember to a white glow. */
	public static final int HOLE = 3;

	private static final int[][] RAMPS = {
			{0xFF4A2B30, 0xFF8E2A2E, 0xFFC93F33, 0xFFFF6A3D, 0xFFFFA04A, 0xFFFFDB7D, 0xFFFFF7DC, 0xFFDDF3FF},
			{0xFF14245C, 0xFF2450C8, 0xFF4C93FF, 0xFF9AD0FF, 0xFFF0FAFF},
			{0xFF2B2158, 0xFF5B45C4, 0xFF9D86FF, 0xFFDCD2FF, 0xFFFFFFFF},
			{0xFF2B0F14, 0xFF8E2A2E, 0xFFFF6A3D, 0xFFFFDB7D, 0xFFFFF7DC}};

	private StarTint() {
	}

	/** @param heat between 0 and 1. Beyond, it stays at the end of the list */
	public static int of(int kind, float heat) {
		int[] steps = RAMPS[Math.clamp(kind, 0, RAMPS.length - 1)];
		float position = Math.clamp(heat, 0F, 1F) * (steps.length - 1);
		int index = Math.min((int) position, steps.length - 2);
		return ARGB.linearLerp(position - index, steps[index], steps[index + 1]);
	}

	/** For the test that compares them with those of the shaders. */
	public static int[] ramp(int kind) {
		return RAMPS[kind].clone();
	}
}
