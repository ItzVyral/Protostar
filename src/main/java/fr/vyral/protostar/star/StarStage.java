package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;

/**
 * The ages of a star. The name written in the saves is {@link #id}, never the position in the list: later stages are
 * only added here, and a world that comes back from a newer version still loads.
 */
public enum StarStage {
	/** A red and nervous ember. */
	PROTOSTAR("protostar", 3_000),
	/** Golden and steady. */
	YELLOW_DWARF("yellow_dwarf", 6_000);

	/** A name nobody knows gives the first stage: a star is never lost for that. */
	public static final Codec<StarStage> CODEC = Codec.STRING.xmap(StarStage::byId, stage -> stage.id);

	private final String id;
	private final int warmth;

	StarStage(String id, int warmth) {
		this.id = id;
		this.warmth = warmth;
	}

	public String id() {
		return id;
	}

	/** The temperature it keeps by itself, in kelvins, before its mass and before the squeeze. */
	public int warmth() {
		return warmth;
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
