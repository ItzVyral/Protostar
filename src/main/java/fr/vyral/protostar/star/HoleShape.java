package fr.vyral.protostar.star;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The shape of a black hole, the same for everybody: how its disc leans, and how far it goes. The shaders hold the same numbers. */
public final class HoleShape {
	/** The disc, as parts of the radius of the shadow. */
	public static final double DISC_INNER = 1.154;
	public static final double DISC_OUTER = 2.808;
	private static final double TILT = Math.toRadians(22);

	private HoleShape() {
	}

	/** Which way the disc leans. Every hole has its own. */
	public static Vec3 axis(int seed) {
		double way = Math.floorMod(seed, 1_000) / 1_000.0 * Mth.TWO_PI;
		return new Vec3(Math.sin(TILT) * Math.cos(way), Math.cos(TILT), Math.sin(TILT) * Math.sin(way));
	}

	/** A place on the disc, from its middle. The disc turns the way that the angle grows. */
	public static Vec3 onDisc(int seed, double angle, double away) {
		Vec3 axis = axis(seed);
		Vec3 east = axis.cross(new Vec3(1, 0, 0)).normalize();
		Vec3 north = axis.cross(east);
		return east.scale(Math.cos(angle) * away).add(north.scale(Math.sin(angle) * away));
	}

	/** Where something stands around the disc: the angle that {@link #onDisc} would need to point there. */
	public static double angle(int seed, Vec3 place) {
		Vec3 axis = axis(seed);
		Vec3 east = axis.cross(new Vec3(1, 0, 0)).normalize();
		return Math.atan2(place.dot(axis.cross(east)), place.dot(east));
	}
}
