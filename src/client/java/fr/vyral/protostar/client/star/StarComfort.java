package fr.vyral.protostar.client.star;

import fr.vyral.protostar.config.ProtostarConfig;

/**
 * Keeps the light of a star bearable for those who asked for it. Without flashes, the landscape never changes faster than
 * from night to day in two seconds, and never gets brighter than under a quiet star. The show stays whole: only its jolts go.
 */
public final class StarComfort {
	/** The most that the light or the darkness may change in a tick, when flashes are off. */
	public static final float GENTLE = 1 / 40F;

	private float light;
	private float dark;
	private double last = Double.NaN;

	/**
	 * @param time     the time of the game, in ticks
	 * @param flashes  whether the player accepts them
	 * @param strength how bright they are then, between 0 and 1
	 */
	public void follow(double time, float wantedLight, float wantedDark, boolean flashes, float strength) {
		double passed = Double.isNaN(last) ? Double.MAX_VALUE : time - last;
		last = time;
		if (flashes || passed < 0 || passed > 100) {
			light = flashes ? Math.min(wantedLight, 1 + (wantedLight - 1) * strength) : Math.min(1, wantedLight);
			dark = wantedDark;
			return;
		}
		float most = (float) passed * GENTLE;
		light += Math.clamp(Math.min(1, wantedLight) - light, -most, most);
		dark += Math.clamp(wantedDark - dark, -most, most);
	}

	public float light() {
		return light;
	}

	public float dark() {
		return dark;
	}

	/** The fastest that a light may beat, in turns per tick: two each second. */
	public static final float FASTEST_BEAT = 0.1F;

	/** Where a beat has come to, in radians, when it quickens from one every two seconds to {@link #FASTEST_BEAT}. */
	public static float quickening(float age, float lasting) {
		float slow = FASTEST_BEAT / 4;
		float hurried = Math.clamp(age, 0, lasting);
		float turns = slow * hurried + (FASTEST_BEAT - slow) * hurried * hurried / (2 * lasting) + FASTEST_BEAT * Math.max(0, age - lasting);
		return turns * (float) (2 * Math.PI);
	}

	/** A light that comes and goes: as strong as the player wants it, and steady for those who refuse flashes. */
	public static float flashing(float steady, float full) {
		return StarCues.flashesAllowed() ? steady + (full - steady) * ProtostarConfig.get().flashStrength() : steady;
	}

	/** How bright the wave of light on the ground is: without flashes, a veil that passes. */
	static float sweep(boolean flashes, float strength) {
		return flashes ? 0.15F + 0.35F * strength : 0.12F;
	}

	/** The star itself, less white and with a glow that opens slowly. */
	static StarShow calm(StarShow show) {
		return new StarShow(show.radius(), show.heat(), show.strain(), show.glare() * 0.35F, Math.min(1.15F, show.halo()), show.violet(), show.beams(), show.light(), show.dark(), show.kind(), show.open(), show.bend());
	}
}
