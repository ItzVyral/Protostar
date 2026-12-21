package fr.vyral.protostar.client.render;

import net.minecraft.util.ARGB;

/** The colour of heat, the same everywhere in the mod: dull red, orange, yellow, then bluish white. */
public final class HeatColor {
	private static final int[] STEPS = {0xFF4A2B30, 0xFF8E2A2E, 0xFFC93F33, 0xFFFF6A3D, 0xFFFFA04A, 0xFFFFDB7D, 0xFFFFF7DC, 0xFFDDF3FF};

	private HeatColor() {
	}

	public static int of(float heat) {
		float position = Math.clamp(heat, 0F, 1F) * (STEPS.length - 1);
		int index = Math.min((int) position, STEPS.length - 2);
		return ARGB.linearLerp(position - index, STEPS[index], STEPS[index + 1]);
	}
}
