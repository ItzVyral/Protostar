package fr.vyral.protostar.star;

/**
 * How violent the end of a star is: one formula for the crater, the fire, the wave and the noise, so that they all grow
 * together. Only maths, shared by both sides: the players see beforehand the very line where the destruction stops.
 *
 * <p>The radius of a star already follows from its mass, and each stage has its own temper ({@link StarStage#temper()}):
 * a later stage has nothing else to choose.
 *
 * @param stage whose end it is: a pulsar cuts trenches, a black hole leaves a smooth bowl
 * @param power about 13 for a star that has just been born, 25 for a young yellow dwarf, 84 for the heaviest giant
 * @param bearing only for the jet of a quasar that comes down: which way its trench goes, clockwise from the north, and then the power is
 *                how far it reaches. Otherwise not a number
 */
public record StarFury(StarStage stage, double power, double bearing) {
	/** The biggest crater, whatever the star: a world has to live with it. */
	private static final double WIDEST = 90;
	private static final double DEEPEST = 40;
	/** Nothing is worse than a hole that opens. */
	private static final double HOLE_WIDEST = 100;
	private static final double HOLE_DEEPEST = 45;
	/** A pulsar carves this many trenches, in both ways, with beams that nothing holds any more. */
	private static final int PULSAR_ARMS = 3;
	private static final double ARM_LENGTH = 3.3;
	/** Half of the width of a trench, and the crater in the middle, as parts of its length. */
	private static final double ARM_WIDTH = 0.085;
	private static final double ARM_MIDDLE = 0.32;
	/** The edge of a crater is uneven: it goes in by this part of its reach, never out. */
	private static final double UNEVEN = 0.2;
	/** The jet of a quasar only cuts the land beyond the feet of the dome, and never further than its hole would eat. */
	public static final double JET_FROM = 66;
	private static final double JET_HALF = 5.5;
	private static final double JET_DEPTH = 6.5;
	private static final int JET_DEBRIS = 40;
	/** That of a hole is almost a perfect circle. */
	private static final double SMOOTH = 0.02;

	public StarFury(StarStage stage, double power) {
		this(stage, power, Double.NaN);
	}

	/**
	 * One trench, away from the dome.
	 *
	 * @param reach what the end of its hole would destroy, in blocks: everybody has been shown that line
	 */
	public static StarFury jet(double bearing, double reach) {
		return new StarFury(StarStage.PULSAR, reach, bearing);
	}

	/** Whether it is only a jet that comes down. */
	boolean isJet() {
		return !Double.isNaN(bearing);
	}

	public StarFury(double power) {
		this(StarStage.YELLOW_DWARF, power);
	}

	public static StarFury of(StarStage stage, double radius) {
		return new StarFury(stage, Math.pow(Math.max(0, radius), 1.2) * stage.temper());
	}

	/** The trenches that cross in the middle, for the stars that have beams. */
	private int arms() {
		return stage == StarStage.PULSAR ? PULSAR_ARMS : 0;
	}

	/** Whether it eats the ground instead of blowing it away, see {@link Crater}. */
	public boolean eats() {
		return stage == StarStage.BLACK_HOLE;
	}

	public static StarFury of(StarView star) {
		return of(star.stage(), star.radius());
	}

	/** From the anchor to the furthest block that the crater can touch. */
	public double reach() {
		return isJet() ? power : Math.min(eats() ? HOLE_WIDEST : WIDEST, (arms() > 0 ? ARM_LENGTH : 1.06) * power);
	}

	/** What an interface says: beyond this many blocks, nothing is destroyed. */
	public int danger() {
		return (int) Math.ceil(reach());
	}

	/** In the middle, in blocks below the anchor. */
	public double depth() {
		return isJet() ? JET_DEPTH : Math.min(eats() ? HOLE_DEEPEST : DEEPEST, 0.47 * power);
	}

	/** The ball of fire, from its middle to its edge. */
	public double fireball() {
		return 1.12 * power;
	}

	/** How far the shock is felt. */
	public double wave() {
		return 12.9 * Math.pow(power, 0.72);
	}

	/** Blocks torn out of the ground that really fly and land somewhere. */
	public int debris() {
		return isJet() ? JET_DEBRIS : (int) Math.clamp(Math.round(3 * power), 12, 120);
	}

	/** 1 for a young yellow dwarf: for the sounds, the shakes, and how far things fly. */
	public double scale() {
		return isJet() ? 1 : power / 13.7;
	}

	/**
	 * Where the crater stops in one direction, as a part of its reach.
	 *
	 * @param seed  that of the star: its crater is its own
	 * @param angle around the anchor, in radians
	 */
	public static double edge(int seed, double angle) {
		return edge(StarStage.YELLOW_DWARF, seed, angle);
	}

	private static double edge(StarStage stage, int seed, double angle) {
		int arms = stage == StarStage.PULSAR ? PULSAR_ARMS : 0;
		double first = (seed & 0xFF) * 0.0245;
		double second = (seed >> 8 & 0xFF) * 0.0245;
		double third = (seed >> 16 & 0xFF) * 0.0245;
		double bumps = 0.5 * Math.sin(3 * angle + first) + 0.3 * Math.sin(5 * angle + second) + 0.2 * Math.sin(11 * angle + third);
		double round = 1 - (stage == StarStage.BLACK_HOLE ? SMOOTH : UNEVEN) * (0.5 + 0.5 * bumps);
		if (arms == 0) {
			return round;
		}
		double furthest = ARM_MIDDLE * round;
		for (int arm = 0; arm < arms; arm++) {
			// Seen from the middle, a straight trench is far away in its own direction, and close on its sides.
			double off = Math.abs(Math.sin(angle - first - Math.PI * arm / arms - 0.35 * Math.sin(second + 2 * arm)));
			furthest = Math.max(furthest, Math.min(1 - 0.18 * (0.5 + 0.5 * Math.sin(third + 5 * arm)), ARM_WIDTH / Math.max(1.0E-6, off)));
		}
		return furthest;
	}

	/** The same for the star that the players see: they know everything it takes. */
	public static double edge(StarView star, double angle) {
		return edge(star.stage(), star.seed(), angle);
	}

	public static double outward(StarView star, double reach, double x, double z) {
		return Math.sqrt(x * x + z * z) / (reach * edge(star, Math.atan2(z, x)));
	}

	double outward(int seed, double x, double z) {
		if (isJet()) {
			double along = x * Math.sin(bearing) - z * Math.cos(bearing);
			double beside = Math.abs(x * Math.cos(bearing) + z * Math.sin(bearing));
			double beyond = Math.max(0, Math.max(JET_FROM - along, along - Math.max(JET_FROM, power - JET_HALF)));
			return Math.sqrt(beside * beside + beyond * beyond) / (JET_HALF * (0.86 + 0.14 * Math.sin(along * 0.31 + (seed & 0xFF))));
		}
		return Math.sqrt(x * x + z * z) / (reach() * edge(stage, seed, Math.atan2(z, x)));
	}

	/** How far a place is from the anchor: 0 in the middle, 1 on the line where the destruction stops. */
	public static double outward(int seed, double reach, double x, double z) {
		return Math.sqrt(x * x + z * z) / (reach * edge(seed, Math.atan2(z, x)));
	}
}
