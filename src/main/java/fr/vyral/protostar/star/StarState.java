package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;

/** One star, as its anchor keeps it. The rules are in {@link StarBalance}; here is only what changes. */
public final class StarState {
	/** Written in every save. A later format reads the older ones from this number. */
	private static final int VERSION = 4;
	/** Until this version the stars were four times smaller: one that comes from there has just grown over its base. */
	private static final int GROWN = 3;
	private static final double GROWN_STABILITY = 0.5;
	/** The most that a meal changes in a tick, so that a chest of coal never makes a star jump. */
	private static final double MASS_PER_TICK = 0.02;
	private static final double KELVIN_PER_TICK = 10;
	private static final double STABILITY_PER_TICK = 0.005;

	/** Always written, even when the value is the usual one: the usual one may change in a later version. */
	private static <T> MapCodec<T> always(Codec<T> codec, String name, T otherwise) {
		return codec.fieldOf(name).orElse(otherwise);
	}

	public static final Codec<StarState> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			always(Codec.INT, "version", VERSION).forGetter(star -> VERSION),
			always(StarStage.CODEC, "stage", StarStage.PROTOSTAR).forGetter(star -> star.stage),
			always(StarPhase.CODEC, "phase", StarPhase.BURNING).forGetter(star -> star.phase),
			always(Codec.INT, "age", 0).forGetter(star -> star.age),
			always(Codec.DOUBLE, "mass", StarBalance.BIRTH_MASS).forGetter(star -> star.mass),
			always(Codec.DOUBLE, "kelvin", StarBalance.BIRTH_KELVIN).forGetter(star -> star.kelvin),
			always(Codec.DOUBLE, "stability", StarBalance.BIRTH_STABILITY).forGetter(star -> star.stability),
			Meal.CODEC.lenientOptionalFieldOf("owed", Meal.NONE).forGetter(star -> star.owed),
			always(Codec.INT, "shudder_in", StarBalance.SHUDDER_LEAST_WAIT).forGetter(star -> star.shudderIn),
			Codec.INT.lenientOptionalFieldOf("seed", 0).forGetter(star -> star.seed),
			Codec.STRING.lenientOptionalFieldOf("name", "").forGetter(star -> star.name),
			Later.CODEC.lenientOptionalFieldOf("later", Later.NONE).forGetter(StarState::later),
			Quasar.Saved.CODEC.lenientOptionalFieldOf("quasar", Quasar.Saved.NONE).forGetter(star -> star.quasar.saved())
	).apply(fields, StarState::new));

	/** What only the later stages need. A save without it is that of a quiet star. */
	private record Later(StarStage next, int eruptIn, int eruptAge, int direction, int provokedAgo, int spin, int turned, int fasting, boolean grown) {
		static final Later NONE = new Later(StarStage.YELLOW_DWARF, Eruption.LEAST_WAIT, -1, 0, Eruption.PROVOKED_WAIT, 0, 0, 0, false);
		static final Codec<Later> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				StarStage.CODEC.optionalFieldOf("next", StarStage.YELLOW_DWARF).forGetter(Later::next),
				Codec.INT.optionalFieldOf("erupt_in", Eruption.LEAST_WAIT).forGetter(Later::eruptIn),
				Codec.INT.optionalFieldOf("erupt_age", -1).forGetter(Later::eruptAge),
				Codec.INT.optionalFieldOf("direction", 0).forGetter(Later::direction),
				Codec.INT.optionalFieldOf("provoked_ago", Eruption.PROVOKED_WAIT).forGetter(Later::provokedAgo),
				Codec.INT.optionalFieldOf("spin", 0).forGetter(Later::spin),
				Codec.INT.optionalFieldOf("turned", 0).forGetter(Later::turned),
				Codec.INT.optionalFieldOf("fasting", 0).forGetter(Later::fasting),
				Codec.BOOL.optionalFieldOf("grown", false).forGetter(Later::grown)
		).apply(fields, Later::new));
	}

	/** What has been eaten and is not digested yet. */
	public record Meal(double mass, double kelvin, double stability) {
		public static final Meal NONE = new Meal(0, 0, 0);
		public static final Codec<Meal> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.DOUBLE.optionalFieldOf("mass", 0.0).forGetter(Meal::mass),
				Codec.DOUBLE.optionalFieldOf("kelvin", 0.0).forGetter(Meal::kelvin),
				Codec.DOUBLE.optionalFieldOf("stability", 0.0).forGetter(Meal::stability)
		).apply(fields, Meal::new));

		public Meal plus(Meal other) {
			return new Meal(mass + other.mass, kelvin + other.kelvin, stability + other.stability);
		}

		public Meal times(double count) {
			return new Meal(mass * count, kelvin * count, stability * count);
		}
	}

	/**
	 * What the anchor gives during a tick.
	 *
	 * @param hydrogen in millibuckets
	 * @param hold     how well the field holds, between 0 and 1
	 * @param valve    only for a pulsar: how fast it is told to spin
	 * @param missed   only for a pulsar: the part of the last turn of its beam that no lens took
	 * @param grip     how much of a dome holds it too, between 0 and 1
	 */
	public record Supply(double hydrogen, boolean helium, int squeeze, double hold, int valve, double missed, double grip) {
		public Supply(double hydrogen, boolean helium, int squeeze, double hold, int valve, double missed) {
			this(hydrogen, helium, squeeze, hold, valve, missed, 0);
		}

		public Supply(double hydrogen, boolean helium, int squeeze, double hold) {
			this(hydrogen, helium, squeeze, hold, 0, 0);
		}
	}

	private StarStage stage;
	private StarPhase phase;
	private int age;
	private double mass;
	private double kelvin;
	private double stability;
	private Meal owed;
	private int shudderIn;
	private int shudderFor;
	private final int seed;
	private String name;
	private StarStage next;
	private int eruptIn;
	/** Ticks since the warning, or below 0 when nothing is coming. */
	private int eruptAge;
	private int direction;
	private int provokedAgo;
	private int spin;
	/** How far the beam of a pulsar is from the north, in ticks. */
	private int turned;
	/** How long a hole has been given nothing at all, in ticks. */
	private int fasting;
	/** It comes from a version where it was smaller, and its owner does not know yet. */
	private boolean grown;
	/** Only for a hole: how much it is gorged, and what that makes of it. */
	private final Quasar quasar;

	private StarState(int version, StarStage stage, StarPhase phase, int age, double mass, double kelvin, double stability, Meal owed, int shudderIn, int seed, String name, Later later, Quasar.Saved quasar) {
		this.quasar = new Quasar(quasar);
		this.stage = stage;
		boolean small = version < GROWN && phase != StarPhase.IGNITING;
		// The accident never goes on behind the back of the players: they get the whole alarm again.
		boolean slipping = phase == StarPhase.ALARM || phase == StarPhase.COLLAPSING;
		// A star that has just grown four times gets its calm back first, and nobody is told that it was lit again.
		this.phase = !slipping ? phase : small ? StarPhase.BURNING : StarPhase.ALARM;
		this.age = !slipping ? Math.max(0, age) : small ? 1_000 : 0;
		this.mass = sane(mass, StarBalance.BIRTH_MASS, StarBalance.MOST_MASS);
		this.kelvin = sane(kelvin, StarBalance.BIRTH_KELVIN, stage.hottest());
		this.stability = Math.max(small ? GROWN_STABILITY : 0, sane(stability, StarBalance.BIRTH_STABILITY, 1));
		this.owed = owed;
		this.shudderIn = shudderIn;
		this.seed = seed;
		this.name = name;
		next = later.next;
		eruptIn = Math.clamp(later.eruptIn, 0, Eruption.MOST_WAIT);
		eruptAge = Math.min(later.eruptAge, Eruption.END);
		direction = Math.floorMod(later.direction, Pylons.COUNT);
		provokedAgo = Math.max(0, later.provokedAgo);
		spin = Math.clamp(later.spin, 0, StarBalance.NOTCHES);
		turned = Math.floorMod(later.turned, Rhythm.period(spin));
		fasting = Math.clamp(later.fasting, 0, StarBalance.FASTING_TICKS);
		grown = small || later.grown;
	}

	private Later later() {
		return new Later(next, eruptIn, eruptAge, direction, provokedAgo, spin, turned, fasting, grown);
	}

	private static double sane(double value, double otherwise, double most) {
		return Double.isFinite(value) ? Math.clamp(value, 0, most) : otherwise;
	}

	/** A star about to be lit. */
	public static StarState igniting(int seed) {
		return new StarState(VERSION, StarStage.PROTOSTAR, StarPhase.IGNITING, 0, StarBalance.BIRTH_MASS, StarBalance.BIRTH_KELVIN, StarBalance.BIRTH_STABILITY,
				Meal.NONE, StarBalance.SHUDDER_MOST_WAIT, seed, "", Later.NONE, Quasar.Saved.NONE);
	}

	/** One tick of the life of a star that burns. */
	public void live(Supply supply, RandomSource random) {
		// What a quasar is given goes into its jets.
		mass = Math.clamp(mass + (quasar.lit() ? 0 : StarBalance.massChange(stage, mass, supply.hydrogen, spin)), 0, StarBalance.MOST_MASS);
		kelvin += StarBalance.kelvinChange(stage, kelvin, StarBalance.settledKelvin(stage, mass, supply.squeeze, supply.helium, supply.hydrogen));
		fasting = supply.hydrogen > 0 ? 0 : Math.min(StarBalance.FASTING_TICKS, fasting + 1);
		stability += StarBalance.gripped(StarBalance.stabilityChange(stage, stability, supply.hold, supply.squeeze, phase == StarPhase.ALARM, hungry()), supply.grip);
		if (stage == StarStage.PULSAR) {
			stability += StarBalance.missedChange(supply.missed, spin);
			turn(supply.valve);
		}
		provokedAgo++;
		digest();
		shudder(random);
		settle();
	}

	/** The beam turns. It only changes its pace when it points north, so that nobody loses the beat. */
	private void turn(int valve) {
		turned++;
		if (turned >= Rhythm.period(spin)) {
			turned = 0;
			spin = Math.clamp(valve, 0, StarBalance.NOTCHES);
		}
	}

	private void digest() {
		if (owed.equals(Meal.NONE)) {
			return;
		}
		Meal bite = new Meal(Math.clamp(owed.mass, -MASS_PER_TICK, quasar.lit() ? 0 : MASS_PER_TICK), Math.clamp(owed.kelvin, -KELVIN_PER_TICK, KELVIN_PER_TICK),
				Math.clamp(owed.stability, -STABILITY_PER_TICK, STABILITY_PER_TICK));
		owed = new Meal(owed.mass - bite.mass, owed.kelvin - bite.kelvin, owed.stability - bite.stability);
		mass += bite.mass;
		kelvin += bite.kelvin;
		stability += bite.stability;
	}

	private void shudder(RandomSource random) {
		shudderFor = Math.max(0, shudderFor - 1);
		// During the alarm it holds its breath: the way out must not depend on luck.
		if (stage != StarStage.PROTOSTAR || phase != StarPhase.BURNING || --shudderIn > 0) {
			return;
		}
		shudderIn = random.nextIntBetweenInclusive(StarBalance.SHUDDER_LEAST_WAIT, StarBalance.SHUDDER_MOST_WAIT);
		shudderFor = StarBalance.SHUDDER_TICKS;
		stability -= StarBalance.SHUDDER;
	}

	private void settle() {
		mass = Math.clamp(mass, 0, StarBalance.MOST_MASS);
		// The disc of a hole can go out. The hole does not care.
		kelvin = Math.clamp(kelvin, stage == StarStage.BLACK_HOLE ? stage.warmth() : 0, stage.hottest());
		stability = Math.clamp(stability, 0, 1);
		StarStage before = stage;
		stage = StarBalance.stage(stage, mass, kelvin);
		if (before.ordinal() > StarStage.YELLOW_DWARF.ordinal() && stage != before) {
			// Back to gold. What it had eaten was meant for something much bigger.
			kelvin = StarBalance.FALLEN_KELVIN;
			mass = StarBalance.fallenMass(before, mass);
			owed = Meal.NONE;
			calmDown();
		}
	}

	public void eat(Meal meal) {
		if (stage == StarStage.BLACK_HOLE && meal.mass > 0) {
			quasar.eat(meal.mass);
		}
		owed = owed.plus(quasar.lit() && meal.mass > 0 ? new Meal(0, meal.kelvin, meal.stability) : meal);
	}

	public Quasar quasar() {
		return quasar;
	}

	/** Something real has fallen in: a hole forgets its hunger for a while. */
	public void feast() {
		fasting = 0;
	}

	/** Only for a hole: it has been given nothing for too long. */
	public boolean hungry() {
		return stage == StarStage.BLACK_HOLE && fasting >= StarBalance.FASTING_TICKS;
	}

	/** Its mass once everything that it already owes has left. Whoever takes some of it looks at this one. */
	public double massLeft() {
		return mass + Math.min(0, owed.mass);
	}

	/** Its stability once it has felt everything that already tired it. Whoever asks it for an effort looks at this one. */
	public double stabilityLeft() {
		return stability + Math.min(0, owed.stability);
	}

	/** Lets a quarter of it escape. This always works. */
	public void vent() {
		mass *= 0.75;
		stability = Math.max(stability, 0.5);
		kelvin -= 500;
		owed = new Meal(0, 0, Math.max(0, owed.stability));
		settle();
	}

	public void enter(StarPhase next) {
		phase = next;
		age = 0;
	}

	// ---- The later stages

	/** A seed has taken. */
	public void turnInto(StarStage stage) {
		next = stage;
		calmDown();
		enter(StarPhase.TURNING);
	}

	/** The new star is there. */
	public void become(StarStage stage) {
		this.stage = stage;
		kelvin = stage == StarStage.BLACK_HOLE ? StarBalance.HOLE_BIRTH_KELVIN : StarBalance.settledKelvin(stage, mass, 0, false);
		fasting = 0;
		quasar.calm();
		owed = Meal.NONE;
		spin = 0;
		turned = 0;
		calmDown();
	}

	/** No eruption any more, and none for a while. */
	public void calmDown() {
		eruptAge = -1;
		eruptIn = Eruption.LEAST_WAIT;
	}

	/** @return whether an eruption has just been announced */
	public boolean waitForEruption(RandomSource random) {
		if (stage != StarStage.BLUE_GIANT || eruptAge >= 0 || --eruptIn > 0) {
			return false;
		}
		announce(random);
		return true;
	}

	public void announce(RandomSource random) {
		eruptAge = 0;
		direction = random.nextInt(Pylons.COUNT);
		eruptIn = random.nextIntBetweenInclusive(Eruption.LEAST_WAIT, Eruption.MOST_WAIT);
	}

	/** One tick of a coming eruption. It ends by itself. */
	public void erupt() {
		if (eruptAge >= 0 && ++eruptAge > Eruption.END) {
			eruptAge = -1;
		}
	}

	public int eruptAge() {
		return eruptAge;
	}

	public int direction() {
		return direction;
	}

	/** Whether something thrown in makes it burst out. Not again before a while. */
	public boolean provoke() {
		if (stage == StarStage.PROTOSTAR || provokedAgo < Eruption.PROVOKED_WAIT) {
			return false;
		}
		provokedAgo = 0;
		return true;
	}

	/** Whether its owner must be told that it has grown. */
	public boolean grown() {
		return grown;
	}

	public void toldGrown() {
		grown = false;
	}

	public StarStage next() {
		return next;
	}

	public int spin() {
		return spin;
	}

	public int turned() {
		return turned;
	}

	public double radius() {
		return StarBalance.radius(stage, mass);
	}

	/** For the commands and the tests. */
	public void set(double mass, double kelvin, double stability) {
		this.mass = mass;
		this.kelvin = kelvin;
		this.stability = stability;
		settle();
	}

	public void setAge(int age) {
		this.age = age;
	}

	public void setName(String name) {
		this.name = name;
	}

	public StarStage stage() {
		return stage;
	}

	public StarPhase phase() {
		return phase;
	}

	/** Ticks spent in this phase. */
	public int age() {
		return age;
	}

	public double mass() {
		return mass;
	}

	public double kelvin() {
		return kelvin;
	}

	public double stability() {
		return stability;
	}

	public boolean shuddering() {
		return shudderFor > 0;
	}

	public int seed() {
		return seed;
	}

	public String name() {
		return name;
	}
}
