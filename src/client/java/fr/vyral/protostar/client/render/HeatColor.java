package fr.vyral.protostar.client.render;

import fr.vyral.protostar.star.StarTint;

/** The colour of heat, the same everywhere in the mod: dull red, orange, yellow, then bluish white. */
public final class HeatColor {
	private HeatColor() {
	}

	public static int of(float heat) {
		return StarTint.of(StarTint.HEAT, heat);
	}
}
