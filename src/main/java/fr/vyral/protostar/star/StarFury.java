package fr.vyral.protostar.star;

/**
 * How violent the end of a star is: one formula for the crater, the fire, the wave and the noise, so that they all grow
 * together. Only maths, shared by both sides: the players see beforehand the very line where the destruction stops.
 *
 * <p>The radius of a star already follows from its mass, and each stage has its own temper ({@link StarStage#temper()}):
 * a later stage has nothing else to choose.
 *
 * @param power about 6 for a star that has just been born, 14 for a young yellow dwarf, 20 for the heaviest one
 */
public record StarFury(double power) {
	/** The biggest crater, whatever the star: a world has to live with it. */
	private static final double WIDEST = 39;
	private static final double DEEPEST = 22;
	/** The edge of a crater is uneven: it goes in by this part of its reach, never out. */
	private static final double UNEVEN = 0.2;

	public static StarFury of(StarStage stage, double radius) {
		return new StarFury(Math.pow(Math.max(0, radius), 1.8) * stage.temper());
	}

	public static StarFury of(StarView star) {
		return of(star.stage(), star.radius());
	}

	/** From the anchor to the furthest block that the crater can touch. */
	public double reach() {
		return Math.min(WIDEST, 1.06 * power);
	}

	/** What an interface says: beyond this many blocks, nothing is destroyed. */
	public int danger() {
		return (int) Math.ceil(reach());
	}

	/** In the middle, in blocks below the anchor. */
	public double depth() {
		return Math.min(DEEPEST, 0.66 * power);
	}

	/** The ball of fire, from its middle to its edge. */
	public double fireball() {
		return 1.12 * power;
	}

	/** How far the shock is felt. */
	public double wave() {
		return 12.9 * Math.pow(power, 0.835);
	}

	/** Blocks torn out of the ground that really fly and land somewhere. */
	public int debris() {
		return (int) Math.clamp(Math.round(3 * power), 12, 72);
	}

	/** 1 for a young yellow dwarf: for the sounds, the shakes, and how far things fly. */
	public double scale() {
		return power / 13.7;
	}

	/**
	 * Where the crater stops in one direction, as a part of its reach.
	 *
	 * @param seed  that of the star: its crater is its own
	 * @param angle around the anchor, in radians
	 */
	public static double edge(int seed, double angle) {
		double first = (seed & 0xFF) * 0.0245;
		double second = (seed >> 8 & 0xFF) * 0.0245;
		double third = (seed >> 16 & 0xFF) * 0.0245;
		double bumps = 0.5 * Math.sin(3 * angle + first) + 0.3 * Math.sin(5 * angle + second) + 0.2 * Math.sin(11 * angle + third);
		return 1 - UNEVEN * (0.5 + 0.5 * bumps);
	}

	/** How far a place is from the anchor: 0 in the middle, 1 on the line where the destruction stops. */
	public static double outward(int seed, double reach, double x, double z) {
		return Math.sqrt(x * x + z * z) / (reach * edge(seed, Math.atan2(z, x)));
	}
}
