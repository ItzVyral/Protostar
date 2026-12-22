package fr.vyral.protostar.star;

/** What a player throws into a star to choose what it becomes. */
public enum StarSeed {
	GIANT("giant_seed"),
	PULSAR("pulsar_seed");

	private final String id;

	StarSeed(String id) {
		this.id = id;
	}

	public String id() {
		return id;
	}
}
