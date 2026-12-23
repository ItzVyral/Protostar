package fr.vyral.protostar.dome;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where everything stands in a dome, in blocks, seen from the middle of the anchor at the level of its feet. Only maths, for both
 * sides: what is drawn, what one walks on and what the hole pulls on must be the same thing.
 */
public final class DomeShape {
	public static final int SIDES = 8;
	/** In the order of the pylons: the directions of the eruptions and of the ribs are the same. */
	public static final List<Vec3i> FEET = List.of(new Vec3i(0, 0, -56), new Vec3i(40, 0, -40), new Vec3i(56, 0, 0), new Vec3i(40, 0, 40),
			new Vec3i(0, 0, 56), new Vec3i(-40, 0, 40), new Vec3i(-56, 0, 0), new Vec3i(-40, 0, -40));
	/** From the lowest block of a foot to its socket. */
	public static final int SOCKET = 7;

	/** The curve of the ribs: the quarter of an ellipse, cut before its top by the ring of the crown. */
	public static final double WIDE = 57.2;
	public static final double HIGH = 106;
	public static final double LAST = Math.toRadians(80);
	/** Nothing ever stands inside of it: something may have to come out that way, one day. */
	public static final double CROWN = 10;
	public static final double CROWN_HEIGHT = 104.5;
	/** How thick a rib is on both sides of the curve, inwards and outwards, and how wide on each side of its middle. */
	public static final double RIB_IN = 2.5;
	public static final double RIB_OUT = 2.4;
	public static final double RIB_SIDE = 3;

	/** The three rings of walkways: their height, then their two edges. The middle one is that of the cannons. */
	public static final double[][] RINGS = {{12, 49, 52}, {30, 46, 50}, {48, 43, 46}};
	public static final int MAIN = 1;
	/** The turning point of a cannon: from the middle, and above the ground. */
	public static final double CANNON_AWAY = 47.6;
	public static final double CANNON_HEIGHT = 34.6;
	/** From this point to its mouth. */
	public static final double CANNON_LENGTH = 13;
	/** What stays between the mouth of a cannon and the surface of what it aims at. */
	private static final double CANNON_ROOM = 5;
	private static final double CANNON_SHORTEST = 7.5;

	/** A rib unfolds in this many ticks, then its cannon slides into place in as many as this. */
	public static final int UNFOLDING = 160;
	public static final int MOUNTING = 80;
	/** Each side closes this long after the one before, and takes this long. */
	public static final int SHUTTER_STEP = 12;
	public static final int SHUTTER_TICKS = 34;
	public static final int SHUTTING = SHUTTER_STEP * (SIDES - 1) + SHUTTER_TICKS;

	private DomeShape() {
	}

	/** Clockwise from the north, in radians. */
	public static double angle(int side) {
		return Math.PI / 4 * side;
	}

	/** Away from the middle, along the ground. */
	public static Vec3 out(double angle) {
		return new Vec3(Math.sin(angle), 0, -Math.cos(angle));
	}

	/** A point of a vertical cylinder around the middle. */
	public static Vec3 at(double angle, double away, double height) {
		return new Vec3(Math.sin(angle) * away, height, -Math.cos(angle) * away);
	}

	public static double angleOf(double x, double z) {
		return Mth.positiveModulo(Math.atan2(x, -z), 2 * Math.PI);
	}

	/** How far one direction is from another, in radians, always positive. */
	public static double between(double one, double other) {
		return Math.abs(Mth.positiveModulo(one - other + Math.PI, 2 * Math.PI) - Math.PI);
	}

	/** The side whose rib is the closest to a direction. */
	public static int side(double angle) {
		return Math.floorMod((int) Math.round(angle / (Math.PI / 4)), SIDES);
	}

	/** How far the shell is from the middle at some height. 0 above it. */
	public static double shell(double height) {
		double up = Math.max(0, height) / HIGH;
		return up >= 1 ? 0 : WIDE * Math.sqrt(1 - up * up);
	}

	/** Where the middle of the dome is in the world: the middle of its anchor, at the level of its feet. */
	public static Vec3 middle(BlockPos anchor) {
		return new Vec3(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5);
	}

	/** Whether a point of the world is inside the shell. */
	public static boolean contains(BlockPos anchor, Vec3 point) {
		Vec3 from = point.subtract(middle(anchor));
		return from.y > -8 && from.y < CROWN_HEIGHT && from.horizontalDistance() < shell(from.y);
	}

	public static Vec3 cannon(int side) {
		return at(angle(side), CANNON_AWAY, CANNON_HEIGHT);
	}

	/** How far the mouth of a cannon is from its turning point: it draws its barrel in when what it holds is too big. */
	public static double barrel(Vec3 pivot, Vec3 target, double radius) {
		return Math.clamp(pivot.distanceTo(target) - radius - CANNON_ROOM, CANNON_SHORTEST, CANNON_LENGTH);
	}

	/**
	 * How far the shutters of one side are closed, between 0 and 1.
	 *
	 * @param age ticks since they were told to close, or to open
	 */
	public static float shut(boolean closing, float age, int side) {
		float done = Math.clamp((age - side * SHUTTER_STEP) / SHUTTER_TICKS, 0F, 1F);
		// Heavy: slow to leave, and it stops at once.
		float moved = done * done * (1.6F - 0.6F * done);
		return closing ? moved : 1 - moved;
	}
}
