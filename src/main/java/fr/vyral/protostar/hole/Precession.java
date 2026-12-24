package fr.vyral.protostar.hole;

import java.util.ArrayList;
import java.util.List;

/**
 * The axis of a quasar, that turns slowly like a top about to fall. Left alone, it leans more and more: its jet licks the crown of the
 * dome, cuts its ribs, and comes down on the land. The helm pushes it back, as it does for a hole that drifts. Only maths, from one seed.
 */
public final class Precession {
	/** In degrees: where the jet licks the crown, where it cuts a rib, and where nothing holds it any more. */
	public static final double LICKS = 6;
	public static final double CUTS = 10;
	public static final double FALLS = 25;
	/** Nothing is cut, and nothing falls, before the alarm has rung for this long. */
	public static final int WARNING = 8 * HoleFight.TICKS;
	/** With this many ribs less, it falls. */
	public static final int MOST_CUT = 3;
	private static final double STEP = 1.0 / HoleFight.TICKS;
	/** How quickly it answers, in seconds. */
	private static final double INERTIA = 0.6;
	/** The same cannons as for a fight: this long to burn them, then this long to cool them, in seconds. */
	private static final double HEATS = 10;
	private static final double COOLS = 14;
	private static final int BURNT = 8 * HoleFight.TICKS;
	/** A rib that is cut throws the jet back towards the middle: this is what is left of its angle. */
	private static final double RECOIL = 0.5;
	private static final double WANDER_TURN = 1.3;

	public enum What {
		/** The alarm starts. */
		LICKS, OVERHEATED, CUT, FALLS
	}

	/** @param side a rib, or -1 when there is none left on that side */
	public record Event(What what, int side) {
	}

	/**
	 * Every number that makes it easy or hard.
	 *
	 * @param growth how much of its angle it gains each second
	 * @param wander what shakes it, in degrees per second
	 * @param older  after this many seconds, both are twice as strong
	 * @param cut    what each rib that is missing adds to the growth, as a part of it
	 * @param helm   what a helm takes away, in degrees per second
	 * @param turn   how quickly it goes round, in radians per second
	 */
	public record Rules(double growth, double wander, double older, double cut, double helm, double turn) {
		public static final Rules HARD = new Rules(0.075, 0.6, 142, 0.3, 2.6, 0.38);
		public static final Rules NORMAL = new Rules(0.06, 0.5, 220, 0.2, 2.6, 0.30);
	}

	private final Rules rules;
	private final double weight;
	private final double turn;
	private long random;
	private double x;
	private double z;
	private double vx;
	private double vz;
	private double wanderAngle;
	private double wanderTurn;
	private int age;
	private int licking;
	private int cut;
	private int ribs = 0xFF;
	private boolean fallen;
	private final double[] heat = new double[HoleFight.SIDES];
	private final int[] burnt = new int[HoleFight.SIDES];

	/** @param mass that of the hole: 0 for one of 80, 1 for one of 100 */
	public Precession(int seed, double mass, Rules rules) {
		this.rules = rules;
		weight = Math.clamp((mass - 80) / 20, 0, 1);
		random = seed * 0x9E3779B97F4A7C15L + 0x7654321;
		turn = rules.turn * (next() < 0.5 ? -1 : 1);
		wanderAngle = next() * 2 * Math.PI;
	}

	private double next() {
		random += 0x9E3779B97F4A7C15L;
		long mixed = random;
		mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
		return (mixed >>> 33) / (double) (1L << 31);
	}

	/** @param fed otherwise its jets are dying: it does not lean any further, and hurts nothing */
	public List<Event> tick(HoleFight.Orders orders, boolean fed) {
		List<Event> events = new ArrayList<>(1);
		if (fallen) {
			return events;
		}
		ribs = orders.standing < 0 ? ribs : orders.standing & 0xFF;
		double wantedX = 0;
		double wantedZ = 0;
		if (fed) {
			age++;
			double older = 1 + age * STEP / rules.older;
			wanderTurn = Math.clamp(wanderTurn + (next() - 0.5) * 0.35, -1, 1);
			wanderAngle += wanderTurn * WANDER_TURN * STEP;
			double growth = rules.growth * older * (1 + 0.25 * weight) * (1 + rules.cut * cut);
			double wander = rules.wander * older * (1 + 0.15 * weight);
			wantedX = growth * x - turn * z + Math.sin(wanderAngle) * wander;
			wantedZ = growth * z + turn * x - Math.cos(wanderAngle) * wander;
		}
		for (int side = 0; side < HoleFight.SIDES; side++) {
			int pushes = Math.min(2, orders.pushes[side]);
			if (pushes > 0 && works(side)) {
				double push = rules.helm * (pushes == 1 ? 1 : 1.7);
				wantedX -= Math.sin(HoleFight.angle(side)) * push;
				wantedZ += Math.cos(HoleFight.angle(side)) * push;
				heat[side] += STEP / HEATS * (pushes == 1 ? 1 : 1.35);
				if (heat[side] >= 1) {
					heat[side] = 1;
					burnt[side] = BURNT;
					events.add(new Event(What.OVERHEATED, side));
				}
			} else {
				heat[side] = Math.max(0, heat[side] - STEP / COOLS);
			}
			burnt[side] = Math.max(0, burnt[side] - 1);
		}
		vx += (wantedX - vx) * STEP / INERTIA;
		vz += (wantedZ - vz) * STEP / INERTIA;
		x += vx * STEP;
		z += vz * STEP;
		if (fed) {
			touch(events);
		}
		return events;
	}

	/** What the jet meets on its way out. */
	private void touch(List<Event> events) {
		double angle = angle();
		if (angle < LICKS) {
			licking = Math.max(0, licking - 2);
			return;
		}
		if (licking++ == 0) {
			events.add(new Event(What.LICKS, side()));
		}
		if (licking < WARNING) {
			// The crown holds that long, whatever happens.
			if (angle > FALLS) {
				scale(FALLS / angle);
			}
			return;
		}
		if (angle >= CUTS) {
			int side = nearestRib();
			cut++;
			licking = 0;
			if (side >= 0) {
				ribs &= ~(1 << side);
			}
			events.add(new Event(What.CUT, side));
			if (cut >= MOST_CUT || angle >= FALLS) {
				fallen = true;
				events.add(new Event(What.FALLS, side()));
				return;
			}
			scale(RECOIL);
		}
	}

	private void scale(double part) {
		x *= part;
		z *= part;
		vx *= part;
		vz *= part;
	}

	/** The rib that it touches first, or -1 when none stands. */
	private int nearestRib() {
		int nearest = -1;
		double best = -2;
		for (int side = 0; side < HoleFight.SIDES; side++) {
			double along = Math.sin(HoleFight.angle(side)) * x - Math.cos(HoleFight.angle(side)) * z;
			if ((ribs >> side & 1) != 0 && along > best) {
				best = along;
				nearest = side;
			}
		}
		return nearest;
	}

	// ---- What is known of it

	/** Which way its upper jet goes. */
	public static net.minecraft.world.phys.Vec3 up(Precession axis) {
		double lean = Math.toRadians(axis.angle());
		return lean < 1.0E-4 ? new net.minecraft.world.phys.Vec3(0, 1, 0) : new net.minecraft.world.phys.Vec3(axis.x / axis.angle() * Math.sin(lean), Math.cos(lean), axis.z / axis.angle() * Math.sin(lean));
	}

	/** Whether a cannon can push. */
	public boolean works(int side) {
		return (ribs >> side & 1) != 0 && burnt[side] == 0;
	}

	/** In degrees, away from the sky. */
	public double angle() {
		return Math.sqrt(x * x + z * z);
	}

	/** Where it leans, clockwise from the north, in radians. */
	public double bearing() {
		return Math.atan2(x, -z);
	}

	/** The side that it leans towards. */
	public int side() {
		return Math.floorMod((int) Math.round(bearing() / (Math.PI / 4)), HoleFight.SIDES);
	}

	/** To the east, in degrees. */
	public double x() {
		return x;
	}

	/** To the south, in degrees. */
	public double z() {
		return z;
	}

	public double speedX() {
		return vx;
	}

	public double speedZ() {
		return vz;
	}

	public double heat(int side) {
		return heat[side];
	}

	public int burnt(int side) {
		return burnt[side];
	}

	/** How long the alarm has been ringing, in ticks. */
	public int licking() {
		return licking;
	}

	public int cut() {
		return cut;
	}

	public boolean fallen() {
		return fallen;
	}

	/** For the commands and the tests: it leans this much, right now, towards one side. */
	public void push(int side, double angle) {
		x = Math.sin(HoleFight.angle(side)) * angle;
		z = -Math.cos(HoleFight.angle(side)) * angle;
		vx = 0;
		vz = 0;
	}
}
