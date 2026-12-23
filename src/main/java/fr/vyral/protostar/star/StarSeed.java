package fr.vyral.protostar.star;

/** What a player throws into a star to choose what it becomes. */
public enum StarSeed {
	GIANT("giant_seed", StarStage.YELLOW_DWARF, StarStage.BLUE_GIANT, StarBalance.GIANT_SEED_MASS, StarBalance.GIANT_SEED_KELVIN, true, StarBalance.GIANT_SEED_STABILITY),
	/** This one wants a cold star: iron first. */
	PULSAR("pulsar_seed", StarStage.YELLOW_DWARF, StarStage.PULSAR, StarBalance.PULSAR_SEED_MASS, StarBalance.PULSAR_SEED_KELVIN, false, StarBalance.PULSAR_SEED_STABILITY),
	/** Iron gives nothing back when it burns: it is what stops the biggest stars. */
	IRON_HEART("iron_heart", StarStage.BLUE_GIANT, StarStage.BLACK_HOLE, StarBalance.HOLE_SEED_MASS, 0, true, StarBalance.HOLE_SEED_STABILITY);

	private final String id;
	private final StarStage from;
	private final StarStage stage;
	private final double mass;
	private final double kelvin;
	private final boolean hot;
	private final double stability;

	StarSeed(String id, StarStage from, StarStage stage, double mass, double kelvin, boolean hot, double stability) {
		this.id = id;
		this.from = from;
		this.stage = stage;
		this.mass = mass;
		this.kelvin = kelvin;
		this.hot = hot;
		this.stability = stability;
	}

	/** The only stage that takes it. */
	public StarStage from() {
		return from;
	}

	/** What the star becomes. */
	public StarStage stage() {
		return stage;
	}

	/** The least mass it needs. */
	public double mass() {
		return mass;
	}

	/** The least temperature it needs, or the most: see {@link #hot}. */
	public double kelvin() {
		return kelvin;
	}

	public boolean hot() {
		return hot;
	}

	public double stability() {
		return stability;
	}

	public String id() {
		return id;
	}
}
