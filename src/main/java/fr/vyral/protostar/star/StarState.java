package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;

/** One star, as its anchor keeps it. The rules are in {@link StarBalance}; here is only what changes. */
public final class StarState {
	/** Written in every save. A later format reads the older ones from this number. */
	private static final int VERSION = 1;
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
			Codec.STRING.lenientOptionalFieldOf("name", "").forGetter(star -> star.name)
	).apply(fields, StarState::new));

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
	 */
	public record Supply(double hydrogen, boolean helium, int squeeze, double hold) {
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

	private StarState(int version, StarStage stage, StarPhase phase, int age, double mass, double kelvin, double stability, Meal owed, int shudderIn, int seed, String name) {
		this.stage = stage;
		// The accident never goes on behind the back of the players: they get the whole alarm again.
		boolean slipping = phase == StarPhase.ALARM || phase == StarPhase.COLLAPSING;
		this.phase = slipping ? StarPhase.ALARM : phase;
		this.age = slipping ? 0 : Math.max(0, age);
		this.mass = sane(mass, StarBalance.BIRTH_MASS, StarBalance.MOST_MASS);
		this.kelvin = sane(kelvin, StarBalance.BIRTH_KELVIN, StarBalance.HOTTEST);
		this.stability = sane(stability, StarBalance.BIRTH_STABILITY, 1);
		this.owed = owed;
		this.shudderIn = shudderIn;
		this.seed = seed;
		this.name = name;
	}

	private static double sane(double value, double otherwise, double most) {
		return Double.isFinite(value) ? Math.clamp(value, 0, most) : otherwise;
	}

	/** A star about to be lit. */
	public static StarState igniting(int seed) {
		return new StarState(VERSION, StarStage.PROTOSTAR, StarPhase.IGNITING, 0, StarBalance.BIRTH_MASS, StarBalance.BIRTH_KELVIN, StarBalance.BIRTH_STABILITY,
				Meal.NONE, StarBalance.SHUDDER_MOST_WAIT, seed, "");
	}

	/** One tick of the life of a star that burns. */
	public void live(Supply supply, RandomSource random) {
		mass = Math.clamp(mass + StarBalance.massChange(mass, supply.hydrogen), 0, StarBalance.MOST_MASS);
		kelvin += StarBalance.kelvinChange(kelvin, StarBalance.settledKelvin(stage, mass, supply.squeeze, supply.helium));
		stability += StarBalance.stabilityChange(stage, stability, supply.hold, supply.squeeze, phase == StarPhase.ALARM);
		digest();
		shudder(random);
		settle();
	}

	private void digest() {
		if (owed.equals(Meal.NONE)) {
			return;
		}
		Meal bite = new Meal(Math.clamp(owed.mass, -MASS_PER_TICK, MASS_PER_TICK), Math.clamp(owed.kelvin, -KELVIN_PER_TICK, KELVIN_PER_TICK),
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
		kelvin = Math.clamp(kelvin, 0, StarBalance.HOTTEST);
		stability = Math.clamp(stability, 0, 1);
		stage = StarBalance.stage(stage, mass, kelvin);
	}

	public void eat(Meal meal) {
		owed = owed.plus(meal);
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
