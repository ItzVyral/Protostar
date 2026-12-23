package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;

/**
 * The ages of a star. The name written in the saves is {@link #id}, never the position in the list: later stages are
 * only added here, and a world that comes back from a newer version still loads.
 */
public enum StarStage {
	/** A red and nervous ember. */
	PROTOSTAR("protostar", 3_000, 12_000, StarTint.HEAT, 4.4, 0.116, 1.6),
	/** Golden and steady. */
	YELLOW_DWARF("yellow_dwarf", 6_000, 12_000, StarTint.HEAT, 4.4, 0.116, 1.75),
	/** Eighty blocks wide, and blue. It bursts out every few minutes, and wants four times more field. */
	BLUE_GIANT("blue_giant", 16_000, 25_000, StarTint.GIANT, 0, 0.4, 1),
	/** Tiny, white and heavy. Two beams turn around it like those of a lighthouse. */
	PULSAR("pulsar", 600_000, 600_000, StarTint.PULSAR, 3, 0, 5.2),
	/** Nothing at all, and a disc of fire around it. The temperature is that of the disc: it only burns while it is fed. */
	BLACK_HOLE("black_hole", 4_000, 44_000, StarTint.HOLE, 0.6, 0.154, 3.39);

	/** A name nobody knows gives the first stage: a star is never lost for that. */
	public static final Codec<StarStage> CODEC = Codec.STRING.xmap(StarStage::byId, stage -> stage.id);

	private final String id;
	private final int warmth;
	private final int hottest;
	private final int tint;
	private final double base;
	private final double slope;
	private final double temper;

	StarStage(String id, int warmth, int hottest, int tint, double base, double slope, double temper) {
		this.id = id;
		this.warmth = warmth;
		this.hottest = hottest;
		this.tint = tint;
		this.base = base;
		this.slope = slope;
		this.temper = temper;
	}

	public String id() {
		return id;
	}

	/** The temperature it keeps by itself, in kelvins, before its mass and before the squeeze. */
	public int warmth() {
		return warmth;
	}

	/** The most it can bear, in kelvins. */
	public int hottest() {
		return hottest;
	}

	/** Which list of colours it takes: see {@link StarTint}. */
	public int tint() {
		return tint;
	}

	/** A temperature as a place in its list of colours, between 0 and 1. */
	public float heat(double kelvin) {
		// A giant is never cold: its whole list of blues is for what really happens to it.
		double coldest = this == BLUE_GIANT ? 11_000 : this == BLACK_HOLE ? warmth : 0;
		return (float) Math.clamp((kelvin - coldest) / (hottest - coldest), 0, 1);
	}

	/** In blocks, for its mass. That of a hole is the radius of its shadow: its disc reaches almost three times further. */
	public double radius(double mass) {
		return base + slope * Math.max(0, mass);
	}

	/** How violent its end is for its size, see {@link StarFury}. */
	public double temper() {
		return temper;
	}

	public String translationKey() {
		return "stage.protostar." + id;
	}

	public static StarStage byId(String id) {
		for (StarStage stage : values()) {
			if (stage.id.equals(id)) {
				return stage;
			}
		}
		return PROTOSTAR;
	}
}
