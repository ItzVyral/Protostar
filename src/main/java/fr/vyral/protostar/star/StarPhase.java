package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;

/** What a star is going through. The show of each phase is played by the clients, from the moment it started. */
public enum StarPhase {
	/** Nothing burns yet: the pylons pull the plasma together. */
	IGNITING("igniting"),
	BURNING("burning"),
	/** The field has let go. There is still time. */
	ALARM("alarm"),
	COLLAPSING("collapsing"),
	/** The confinement has just blown up. Only the light is left. */
	BURST("burst"),
	/** It goes out quietly, or its anchor is gone. */
	FADING("fading"),
	/** A seed has taken: it becomes something else, and nobody can stop it. */
	TURNING("turning"),
	/** Only a black hole: nothing holds it any more, and it eats the land around it, gulp after gulp. */
	DEVOURING("devouring"),
	/** Only a giant, under an armed dome: it is squeezed until its heart gives way. */
	SQUEEZING("squeezing"),
	/** Only a black hole that has just been born: it does not want to stay. */
	STRUGGLING("struggling");

	public static final Codec<StarPhase> CODEC = Codec.STRING.xmap(StarPhase::byId, phase -> phase.id);

	private final String id;

	StarPhase(String id) {
		this.id = id;
	}

	/** Whether there is a star to feed, to look at and to take light from. */
	public boolean alight() {
		return this == BURNING || this == ALARM || this == SQUEEZING || this == STRUGGLING;
	}

	private static StarPhase byId(String id) {
		for (StarPhase phase : values()) {
			if (phase.id.equals(id)) {
				return phase;
			}
		}
		return BURNING;
	}
}
