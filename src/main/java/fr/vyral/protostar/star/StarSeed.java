package fr.vyral.protostar.star;

/** What a player throws into a star to choose what it becomes. */
public enum StarSeed {
	GIANT("giant_seed", StarStage.BLUE_GIANT, StarBalance.GIANT_SEED_MASS, StarBalance.GIANT_SEED_KELVIN, true, StarBalance.GIANT_SEED_STABILITY),
	/** This one wants a cold star: iron first. */
	PULSAR("pulsar_seed", StarStage.PULSAR, StarBalance.PULSAR_SEED_MASS, StarBalance.PULSAR_SEED_KELVIN, false, StarBalance.PULSAR_SEED_STABILITY);

	private final String id;
	private final StarStage stage;
	private final double mass;
	private final double kelvin;
	private final boolean hot;
	private final double stability;

	StarSeed(String id, StarStage stage, double mass, double kelvin, boolean hot, double stability) {
		this.id = id;
		this.stage = stage;
		this.mass = mass;
		this.kelvin = kelvin;
		this.hot = hot;
		this.stability = stability;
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
