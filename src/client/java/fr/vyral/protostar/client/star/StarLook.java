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

	/** From a place on the surface to its direction in the world, now. */
	public Vec3 toWorld(Vec3 surface) {
		double c = Math.cos(spin());
		double s = Math.sin(spin());
		double x = c * surface.x + s * surface.z;
		double z = c * surface.z - s * surface.x;
		double tc = Math.cos(tilt());
		double ts = Math.sin(tilt());
		return new Vec3(tc * x + ts * surface.y, tc * surface.y - ts * x, z);
	}
}
