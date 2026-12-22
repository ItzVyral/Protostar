package fr.vyral.protostar.client.star;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How a star looks right now. The shaders read exactly this.
 *
 * @param time     in seconds. It starts again every hour, where every loop of the shaders starts again too
 * @param heat     between 0 and 1, as for the colours of the heat
 * @param strain   how close it is to slipping away, between 0 and 1
 * @param seed     so that no two stars look the same
 * @param glare    how white everything turns, between 0 and 1
 * @param meal     the colour left by what it ate last. Its alpha is what remains of the trace
 * @param mealSide where that came in, from the middle
 */
public record StarLook(float time, float heat, float strain, int seed, float glare, int meal, Vec3 mealSide) {
	/** In seconds. */
	public static final float LOOP = 3_600;
	private static final float SPIN_TURN = 200;

	/** The speed of the surface, and the tilt of its axis: the same numbers as in star.fsh. */
	private float spin() {
		return Mth.TWO_PI * time / SPIN_TURN;
	}

	private float tilt() {
		return 0.3F + 0.2F * (float) Math.sin(shaderSeed());
	}

	private float shaderSeed() {
		return Math.floorMod(seed, 1_000) / 10F;
	}

	int seedShort() {
		return Math.floorMod(seed, 1_000);
	}

	/** How the surface is turned right now. Worked out once for all the corners of a picture. */
	public record Turn(double cos, double sin, double tiltCos, double tiltSin) {
		/** From a place on the surface to its direction in the world. */
		public Vec3 toWorld(Vec3 surface) {
			double x = cos * surface.x + sin * surface.z;
			double z = cos * surface.z - sin * surface.x;
			return new Vec3(tiltCos * x + tiltSin * surface.y, tiltCos * surface.y - tiltSin * x, z);
		}
	}

	public Turn turn() {
		return new Turn(Math.cos(spin()), Math.sin(spin()), Math.cos(tilt()), Math.sin(tilt()));
	}
}
