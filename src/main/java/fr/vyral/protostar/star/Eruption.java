package fr.vyral.protostar.star;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** An eruption of a giant, in ticks and in blocks: a long warning, then a jet of burning drops, always in one direction. */
public final class Eruption {
	/** An arch grows where the jet will leave, and everybody has the time to run there. */
	public static final int WARNING = 400;
	public static final int DROP_INTERVAL = 20;
	public static final int DROPS = 8;
	public static final int END = WARNING + DROPS * DROP_INTERVAL;
	/** From the end of one to the warning of the next. */
	public static final int LEAST_WAIT = 4 * 60 * 20;
	public static final int MOST_WAIT = 7 * 60 * 20;
	public static final double WITNESS_RANGE = 96;
	/** The drops fall between these two distances from the anchor. */
	public static final double NEAREST = 6;
	public static final double FURTHEST = 24;
	/** On each side of the direction that was announced, in radians. */
	private static final double SPREAD = 0.3;
	/** Something was thrown in to provoke it: not again before this. */
	public static final int PROVOKED_WAIT = 90 * 20;

	public static final double GRAVITY = 0.012;
	public static final double DRAG = 0.98;
	private static final int LONGEST_FALL = 600;

	private Eruption() {
	}

	/** The way out, among the directions of the eight pylons. */
	public static Vec3 direction(int pylon) {
		Vec3i foot = Pylons.FEET.get(Math.floorMod(pylon, Pylons.COUNT));
		return new Vec3(foot.getX(), 0, foot.getZ()).normalize();
	}

	/** Where the fire comes out, from the middle of the star: low on its side, or a drop would have to go back through it to fall near the ring. */
	public static Vec3 mouth(int pylon) {
		return direction(pylon).scale(0.77).add(0, -0.64, 0);
	}

	/** Where a drop should fall, at the height of the anchor. */
	public static Vec3 landing(BlockPos anchor, int pylon, RandomSource random) {
		double away = NEAREST + random.nextDouble() * (FURTHEST - NEAREST);
		return Vec3.atBottomCenterOf(anchor).add(direction(pylon).yRot((float) ((random.nextDouble() * 2 - 1) * SPREAD)).scale(away));
	}

	/** The speed that takes a drop from one point to another, when nothing stands in its way. */
	public static Vec3 launch(Vec3 from, Vec3 to, double up) {
		double y = from.y;
		double rising = up;
		double carried = 0;
		double left = 1;
		for (int tick = 0; tick < LONGEST_FALL && (y > to.y || rising > 0); tick++) {
			rising -= GRAVITY;
			y += rising;
			rising *= DRAG;
			carried += left;
			left *= DRAG;
		}
		return new Vec3((to.x - from.x) / Math.max(1, carried), up, (to.z - from.z) / Math.max(1, carried));
	}
}
