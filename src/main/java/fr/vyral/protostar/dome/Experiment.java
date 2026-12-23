package fr.vyral.protostar.dome;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.hole.HoleFight;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * An explosion that somebody dared to provoke under a dome, from the heart of iron to the last lock. It is kept by the anchor. Its luck
 * is drawn when the heart falls in, and never again: closing the world does not change it.
 */
public final class Experiment {
	public enum Outcome {
		HOLE, PULSAR, CONTAINED
	}

	/** The giant is squeezed for this long, in ticks, and bulges this many times. */
	public static final int SQUEEZE = 900;
	public static final int BULGES = 5;
	private static final int FIRST_BULGE = 60;
	public static final int BULGE_INTERVAL = 165;
	/** Announced, then it swells: it must be pushed back for this long before the end. */
	public static final int BULGE_WARNING = 50;
	public static final int BULGE_TICKS = 140;
	public static final int BULGE_HOLD = 30;
	/** When there is no hole: more often a pulsar than nothing. */
	private static final double PULSAR = 0.65;
	/** What the new hole keeps of its star. */
	public static final double KEPT = 0.9;
	public static final double LIGHTEST = 60;

	private static final Codec<Outcome> OUTCOME = Codec.INT.xmap(index -> Outcome.values()[Math.floorMod(index, Outcome.values().length)], Outcome::ordinal);
	public static final Codec<Experiment> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.fieldOf("seed").forGetter(experiment -> experiment.seed),
			Codec.DOUBLE.fieldOf("mass").forGetter(experiment -> experiment.mass),
			Codec.DOUBLE.fieldOf("chance").forGetter(experiment -> experiment.chance),
			Codec.DOUBLE.fieldOf("luck").forGetter(experiment -> experiment.luck),
			Codec.DOUBLE.fieldOf("fate").forGetter(experiment -> experiment.fate),
			Codec.INT.optionalFieldOf("caught", 0).forGetter(experiment -> experiment.caught),
			Codec.INT.optionalFieldOf("held", 0).forGetter(experiment -> experiment.held),
			OUTCOME.optionalFieldOf("outcome").forGetter(experiment -> Optional.ofNullable(experiment.outcome)),
			HoleFight.CODEC.optionalFieldOf("fight").forGetter(experiment -> Optional.ofNullable(experiment.fight))
	).apply(fields, Experiment::new));

	private final int seed;
	private final double mass;
	private final double chance;
	private final double luck;
	private final double fate;
	private int caught;
	/** How long the bulge of now has been pushed back, or -1 once it is. */
	private int held;
	private @Nullable Outcome outcome;
	private @Nullable HoleFight fight;

	private Experiment(int seed, double mass, double chance, double luck, double fate, int caught, int held, Optional<Outcome> outcome, Optional<HoleFight> fight) {
		this.seed = seed;
		this.mass = mass;
		this.chance = chance;
		this.luck = luck;
		this.fate = fate;
		this.caught = caught;
		this.held = held;
		this.outcome = outcome.orElse(null);
		this.fight = fight.orElse(null);
	}

	public Experiment(int seed, double mass, double chance, double luck, double fate) {
		this(seed, mass, chance, luck, fate, 0, 0, Optional.empty(), Optional.empty());
	}

	// ---- The chance

	/**
	 * What the console says before anything is thrown.
	 *
	 * @param reserve   how full the dome is, between 0 and 1
	 * @param stability that of the giant
	 */
	public static double chance(double mass, double reserve, double stability) {
		boolean hard = ProtostarConfig.get().hard();
		return (hard ? 0.05 : 0.15) + 0.40 * Math.clamp((mass - LIGHTEST) / 40, 0, 1) + 0.10 * Math.clamp(reserve, 0, 1) + (hard ? 0.05 : 0.10) * Math.clamp((stability - 0.6) / 0.3, 0, 1);
	}

	/** What each bulge that was pushed back adds. */
	public static double worthOfBulge() {
		return ProtostarConfig.get().hard() ? 0.03 : 0.02;
	}

	public double chance() {
		return chance + worthOfBulge() * caught;
	}

	/** Known since the heart fell in, but for the bulges. Asked once, in the dark. */
	public Outcome decide() {
		if (outcome == null) {
			outcome = luck < chance() ? Outcome.HOLE : fate < PULSAR ? Outcome.PULSAR : Outcome.CONTAINED;
		}
		return outcome;
	}

	public @Nullable Outcome outcome() {
		return outcome;
	}

	/** For the commands and the tests. */
	public void force(Outcome outcome) {
		this.outcome = outcome;
	}

	// ---- The bulges

	/** The bulge of this moment, or -1. */
	public static int bulge(int age) {
		int since = age - FIRST_BULGE;
		return since < 0 || since / BULGE_INTERVAL >= BULGES || since % BULGE_INTERVAL >= BULGE_TICKS ? -1 : since / BULGE_INTERVAL;
	}

	/** How long it has been there, in ticks. */
	public static int bulgeAge(int age) {
		return (age - FIRST_BULGE) % BULGE_INTERVAL;
	}

	/** Never twice in the same place. */
	public static int bulgeSide(int seed, int bulge) {
		int side = Math.floorMod(seed, DomeShape.SIDES);
		int mixed = seed;
		for (int past = 0; past < bulge; past++) {
			mixed = mixed * 0x41C64E6D + 0x3039;
			side = Math.floorMod(side + 2 + (mixed >>> 16) % 5, DomeShape.SIDES);
		}
		return side;
	}

	/**
	 * One tick of the squeeze.
	 *
	 * @param pushes whether a helm pushes on the side of the bulge
	 * @return whether it has just been pushed back
	 */
	public boolean push(int age, boolean pushes) {
		int bulge = bulge(age);
		if (bulge < 0) {
			held = 0;
			return false;
		}
		if (held < 0 || !pushes || bulgeAge(age) < BULGE_WARNING / 2) {
			return false;
		}
		if (++held < BULGE_HOLD) {
			return false;
		}
		held = -1;
		caught++;
		return true;
	}

	/** Whether the bulge of now is already gone. */
	public boolean pushedBack() {
		return held < 0;
	}

	public int caught() {
		return caught;
	}

	// ---- The struggle

	public HoleFight start() {
		fight = new HoleFight(seed, mass, ProtostarConfig.get().hard() ? HoleFight.Rules.HARD : HoleFight.Rules.NORMAL);
		return fight;
	}

	public @Nullable HoleFight fight() {
		return fight;
	}

	public int seed() {
		return seed;
	}

	public double mass() {
		return mass;
	}
}
