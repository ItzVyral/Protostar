package fr.vyral.protostar.hole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The struggle of a black hole that has just been born, in the hall that holds it. Only maths: the hole slides, starves, spits and
 * strikes, those who hold it answer, and three locks close around it, or it leaves. The server says what the players do, and shows what
 * happens. Everything comes from one seed, so automatic players can live thousands of these fights, and a saved one goes on where it was.
 *
 * <p>Its grip is the stability of the star. The hole stands somewhere between the middle, 0, and the ribs, 1.
 */
public final class HoleFight {
	public static final int SIDES = 8;
	public static final int TICKS = 20;
	private static final double STEP = 1.0 / TICKS;

	/** What it does. New ones are only added at the end: a fight that was saved must go on. */
	public enum Kind {
		/** It throws itself at a rib. */
		DRIFT(80, 70),
		/** It wants to eat, whatever it is. */
		HUNGER(100, 200),
		/** It spits something heavy on a cannon. */
		SLAG(100, 0),
		/** It tightens, then strikes everybody. */
		WAVE(60, 0);

		/** From the moment when it is announced to its effect, then how long this lasts, in ticks. */
		private final int warning;
		private final int lasting;

		Kind(int warning, int lasting) {
			this.warning = warning;
			this.lasting = lasting;
		}

		public int warning() {
			return warning;
		}

		public int lasting() {
			return lasting;
		}
	}

	/** Every hole has its own. It is said at its birth, and decides of what it does most. */
	public enum Temper {
		VORACIOUS(Kind.HUNGER), ELUSIVE(Kind.DRIFT), FURIOUS(Kind.WAVE), SLY(Kind.SLAG);

		private final Kind liked;

		Temper(Kind liked) {
			this.liked = liked;
		}

		public String id() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public enum Stage {
		/** It fights. */
		WAVE,
		/** It gets its breath back: now, or later. */
		LOCK,
		WON, LOST
	}

	/** What has just happened, for those who show it. {@code side} is a rib, or -1. */
	public record Event(What what, @Nullable Kind kind, int side) {
	}

	public enum What {
		ANNOUNCED, STRUCK, ANSWERED, OVERHEATED, RIB_TORN, BLINDED, LOCK_OPENS, LOCKED, LOCK_MISSED, WAVE_STARTS, WON, LOST
	}

	/** What the grip was lost to. Whoever loses must know why. */
	public enum Cause {
		RIBS, HUNGER, SLAG, WAVE, ENERGY;

		public String id() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** What those who hold it do during one tick. */
	public static final class Orders {
		/** How many helms push away from each side. */
		public final int[] pushes = new int[SIDES];
		/** How many are held straight up. */
		public int raised;
		public int bites;
		/** One bit for each cannon that has just been cleared. */
		public int cleared;
		/** The part of the energy that it wants, and really gets. */
		public double energy = 1;
		/** One bit for each rib that stands, or below 0 when only the fight knows. */
		public int standing = -1;

		public Orders clear() {
			java.util.Arrays.fill(pushes, 0);
			raised = 0;
			bites = 0;
			cleared = 0;
			energy = 1;
			standing = -1;
			return this;
		}
	}

	/** One thing that it is doing. */
	public static final class Attack {
		static final Codec<Attack> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.INT.fieldOf("kind").forGetter(attack -> attack.kind.ordinal()),
				Codec.INT.fieldOf("side").forGetter(attack -> attack.side),
				Codec.INT.fieldOf("age").forGetter(attack -> attack.age),
				Codec.INT.fieldOf("wanted").forGetter(attack -> attack.wanted)
		).apply(fields, (kind, side, age, wanted) -> new Attack(Kind.values()[Math.floorMod(kind, Kind.values().length)], Math.floorMod(side, SIDES), age, wanted)));

		private final Kind kind;
		private final int side;
		private int age;
		/** The bites that it still wants. */
		private int wanted;

		private Attack(Kind kind, int side, int age, int wanted) {
			this.kind = kind;
			this.side = side;
			this.age = age;
			this.wanted = wanted;
		}

		public Kind kind() {
			return kind;
		}

		public int side() {
			return side;
		}

		public int age() {
			return age;
		}

		public int wanted() {
			return wanted;
		}

		public boolean announced() {
			return age < kind.warning;
		}
	}

	/** Every number that makes it easy or hard. */
	public record Rules(double grip, double calm, double edge, double edgeMost, double starving, double blinded, double power, double wander, double lunge, double helm, double lock, double struck, double torn) {
		public static final Rules HARD = new Rules(0.61, 0.008, 0.021, 0.062, 0.036, 0.015, 0.05, 0.078, 0.27, 0.150, 0.13, 0.32, 0.165);
		/** For the worlds that chose a softer game. */
		public static final Rules NORMAL = new Rules(0.7, 0.014, 0.012, 0.04, 0.02, 0.010, 0.04, 0.042, 0.15, 0.150, 0.20, 0.03, 0.08);
	}

	public static final int WAVES = 3;
	private static final int[] WAVE_TICKS = {45 * TICKS, 55 * TICKS, 65 * TICKS};
	private static final int LOCK_WINDOW = 8 * TICKS;
	/** The helm held straight up, with the hole in the middle, for this long. */
	public static final int LOCK_HOLD = 2 * TICKS;
	private static final int EXTRA = 15 * TICKS;
	/** Under this, it is in the middle. */
	public static final double CENTRED = 0.22;
	/** From here on, it costs. */
	public static final double NEAR = 0.40;
	/** The helm heats the cannons that it uses: this long to burn them, then this long without them, in seconds. */
	private static final double HEATS = 10;
	private static final double COOLS = 14;
	private static final int BURNT = 8 * TICKS;
	/** What a hole at rest wants to eat, for a light one and for a heavy one. */
	private static final int LEAST_BITES = 10;
	private static final int MOST_BITES = 12;
	/** What the grip gains each second during the last chance, with the hole in the middle. */
	private static final double RESCUE = 0.016;
	/** Slag does nothing at first. */
	public static final int SLAG_WAKES = 12 * TICKS;
	/** How quickly it changes its mind when it wanders, in radians per second. */
	private static final double WANDER_TURN = 2.2;
	/** How quickly it follows what pulls on it, in seconds. */
	private static final double INERTIA = 0.6;
	private static final double LIGHTEST = 60;

	private final int seed;
	private final double mass;
	private final Rules rules;
	private final Temper temper;
	private long random;

	private Stage stage = Stage.WAVE;
	private int wave;
	private int age;
	private int length;
	private double x;
	private double z;
	private double vx;
	private double vz;
	private double grip;
	private final double[] heat = new double[SIDES];
	private final int[] burnt = new int[SIDES];
	/** How long there has been slag on each cannon, or -1. */
	private final int[] slag = new int[SIDES];
	private int ribs = 0xFF;
	private final List<Attack> attacks = new ArrayList<>();
	/** What comes next in this wave, and when. */
	private int nextIn;
	private int left;
	private int last = -1;
	private int seen;
	private int held;
	private final double[] costs = new double[Cause.values().length];
	private double wanderAngle;
	private double wanderTurn;

	public HoleFight(int seed, double mass, Rules rules) {
		this.seed = seed;
		this.mass = mass;
		this.rules = rules;
		random = seed * 0x9E3779B97F4A7C15L + 0x1234567;
		temper = Temper.values()[(int) (next() * Temper.values().length)];
		grip = rules.grip;
		java.util.Arrays.fill(slag, -1);
		wanderAngle = next() * 2 * Math.PI;
		startWave(0);
	}

	// ---- Saving

	/** Written as two lists of numbers, in the order of {@link #integers} and {@link #decimals}: what is added later only goes at their end. */
	public static final Codec<HoleFight> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.fieldOf("seed").forGetter(fight -> fight.seed),
			Codec.DOUBLE.fieldOf("mass").forGetter(fight -> fight.mass),
			Codec.BOOL.optionalFieldOf("hard", true).forGetter(fight -> fight.rules == Rules.HARD),
			Codec.LONG.fieldOf("random").forGetter(fight -> fight.random),
			Codec.INT.listOf().fieldOf("integers").forGetter(HoleFight::integers),
			Codec.DOUBLE.listOf().fieldOf("decimals").forGetter(HoleFight::decimals),
			Attack.CODEC.listOf().fieldOf("attacks").forGetter(fight -> List.copyOf(fight.attacks))
	).apply(fields, HoleFight::new));

	private HoleFight(int seed, double mass, boolean hard, long random, List<Integer> integers, List<Double> decimals, List<Attack> attacks) {
		this(seed, mass, hard ? Rules.HARD : Rules.NORMAL);
		if (integers.size() < 10 + 2 * SIDES || decimals.size() < 7 + SIDES + Cause.values().length) {
			// Written by nobody knows what: it starts again.
			return;
		}
		this.random = random;
		stage = Stage.values()[Math.floorMod(integers.get(0), Stage.values().length)];
		wave = Math.clamp(integers.get(1), 0, WAVES - 1);
		age = integers.get(2);
		length = integers.get(3);
		ribs = integers.get(4);
		nextIn = integers.get(5);
		left = integers.get(6);
		last = integers.get(7);
		seen = integers.get(8);
		held = integers.get(9);
		x = decimals.get(0);
		z = decimals.get(1);
		vx = decimals.get(2);
		vz = decimals.get(3);
		grip = decimals.get(4);
		wanderAngle = decimals.get(5);
		wanderTurn = decimals.get(6);
		for (int side = 0; side < SIDES; side++) {
			burnt[side] = integers.get(10 + side);
			slag[side] = integers.get(10 + SIDES + side);
			heat[side] = decimals.get(7 + side);
		}
		for (int cause = 0; cause < costs.length; cause++) {
			costs[cause] = decimals.get(7 + SIDES + cause);
		}
		this.attacks.clear();
		this.attacks.addAll(attacks);
	}

	private List<Integer> integers() {
		List<Integer> all = new ArrayList<>(List.of(stage.ordinal(), wave, age, length, ribs, nextIn, left, last, seen, held));
		for (int side : burnt) {
			all.add(side);
		}
		for (int side : slag) {
			all.add(side);
		}
		return all;
	}

	private List<Double> decimals() {
		List<Double> all = new ArrayList<>(List.of(x, z, vx, vz, grip, wanderAngle, wanderTurn));
		for (double side : heat) {
			all.add(side);
		}
		for (double cost : costs) {
			all.add(cost);
		}
		return all;
	}

	/** Between 0 and 1, always the same ones for the same seed. */
	private double next() {
		random += 0x9E3779B97F4A7C15L;
		long mixed = random;
		mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
		return (mixed >>> 33) / (double) (1L << 31);
	}

	/** 0 for the lightest hole, 1 for the heaviest. */
	private double weight() {
		return Math.clamp((mass - LIGHTEST) / 40, 0, 1);
	}

	/** How many things it does in a wave. */
	int attacksIn(int wave) {
		int[] light = {3, 4, 6};
		int[] heavy = {4, 6, 8};
		return (int) Math.round(light[wave] + weight() * (heavy[wave] - light[wave]));
	}

	/** How many at once, at most. */
	int atOnce(int wave) {
		return wave == 0 ? 1 : wave == 1 || weight() < 0.5 ? 2 : 3;
	}

	private void startWave(int number) {
		wave = number;
		stage = Stage.WAVE;
		age = 0;
		length = WAVE_TICKS[number];
		left = attacksIn(number);
		nextIn = 5 * TICKS;
	}

	// ---- One tick

	public List<Event> tick(Orders orders) {
		List<Event> events = new ArrayList<>(2);
		if (stage == Stage.WON || stage == Stage.LOST) {
			return events;
		}
		age++;
		ribs = orders.standing < 0 ? ribs : orders.standing & 0xFF;
		slide(orders, events);
		answer(orders, events);
		if (stage == Stage.WAVE) {
			plan(events);
			if (age >= length && attacks.isEmpty()) {
				stage = Stage.LOCK;
				age = 0;
				held = 0;
				events.add(new Event(What.LOCK_OPENS, null, -1));
			}
		} else {
			lock(orders, events);
		}
		hold(orders);
		if (grip <= 0 && stage != Stage.WON) {
			grip = 0;
			stage = Stage.LOST;
			events.add(new Event(What.LOST, null, -1));
		}
		return events;
	}

	/**
	 * One tick of the last chance, while the alarm rings: it does nothing new, and only comes back to those who keep it in the middle.
	 */
	public void rescue(Orders orders) {
		ribs = orders.standing < 0 ? ribs : orders.standing & 0xFF;
		slide(orders, new ArrayList<>());
		double away = offset();
		grip = Math.clamp(grip + STEP * (away < CENTRED ? RESCUE : away < NEAR ? RESCUE / 3 : -RESCUE), 0, 1) * (orders.energy > 0.5 ? 1 : 0.99);
	}

	/** It was caught in time: it fights on, for a while. */
	public void resume() {
		stage = Stage.WAVE;
		attacks.clear();
		age = 0;
		length = EXTRA;
		left = 1 + wave;
		nextIn = 4 * TICKS;
	}

	/** It wanders by itself, always. The helms push it, and burn the cannons that they push with. */
	private void slide(Orders orders, List<Event> events) {
		wanderTurn = Math.clamp(wanderTurn + (next() - 0.5) * 0.35, -1, 1);
		wanderAngle += wanderTurn * WANDER_TURN * STEP;
		double strength = rules.wander * (1 + 0.10 * weight()) * (stage == Stage.LOCK ? 0.45 : 1);
		double wantedX = Math.sin(wanderAngle) * strength;
		double wantedZ = -Math.cos(wanderAngle) * strength;
		// Those that still hold it bring it back, a little.
		double working = 0;
		for (int side = 0; side < SIDES; side++) {
			working += works(side) ? 1.0 / SIDES : 0;
		}
		wantedX -= x * 0.05 * working;
		wantedZ -= z * 0.05 * working;
		for (Attack attack : attacks) {
			if (attack.kind == Kind.DRIFT && !attack.announced()) {
				double pull = rules.lunge * (1 + 0.1 * weight());
				wantedX += Math.sin(angle(attack.side)) * pull;
				wantedZ -= Math.cos(angle(attack.side)) * pull;
			}
		}
		for (int side = 0; side < SIDES; side++) {
			int pushes = Math.min(2, orders.pushes[side]);
			if (pushes > 0 && works(side)) {
				double push = rules.helm * (pushes == 1 ? 1 : 1.7);
				wantedX -= Math.sin(angle(side)) * push;
				wantedZ += Math.cos(angle(side)) * push;
				heat[side] += STEP / HEATS * (pushes == 1 ? 1 : 1.35);
				if (heat[side] >= 1) {
					heat[side] = 1;
					burnt[side] = BURNT;
					events.add(new Event(What.OVERHEATED, null, side));
				}
			} else {
				heat[side] = Math.max(0, heat[side] - STEP / COOLS);
			}
			burnt[side] = Math.max(0, burnt[side] - 1);
		}
		vx += (wantedX - vx) * STEP / INERTIA;
		vz += (wantedZ - vz) * STEP / INERTIA;
		x += vx * STEP;
		z += vz * STEP;
		double away = offset();
		if (away > 1) {
			// Against the ribs: it goes no further by itself.
			x /= away;
			z /= away;
		}
	}

	/** What it has already started. */
	private void answer(Orders orders, List<Event> events) {
		for (int side = 0; side < SIDES; side++) {
			if ((orders.cleared >> side & 1) != 0 && slag[side] >= 0) {
				slag[side] = -1;
				events.add(new Event(What.ANSWERED, Kind.SLAG, side));
			} else if (slag[side] >= 0 && ++slag[side] == SLAG_WAKES) {
				events.add(new Event(What.BLINDED, Kind.SLAG, side));
			}
		}
		int bites = orders.bites;
		for (Attack attack : List.copyOf(attacks)) {
			attack.age++;
			switch (attack.kind) {
				case DRIFT -> {
					if (attack.age == attack.kind.warning) {
						events.add(new Event(What.STRUCK, attack.kind, attack.side));
					} else if (attack.age >= attack.kind.warning + attack.kind.lasting) {
						over(attack);
					}
				}
				case HUNGER -> {
					int eaten = Math.min(bites, attack.wanted);
					bites -= eaten;
					attack.wanted -= eaten;
					if (attack.wanted <= 0) {
						over(attack);
						events.add(new Event(What.ANSWERED, attack.kind, -1));
					} else if (attack.age == attack.kind.warning) {
						events.add(new Event(What.STRUCK, attack.kind, -1));
					} else if (attack.age >= attack.kind.warning + attack.kind.lasting) {
						over(attack);
						tear(events);
					}
				}
				case SLAG -> {
					if (attack.age >= attack.kind.warning) {
						over(attack);
						slag[attack.side] = 0;
						events.add(new Event(What.STRUCK, attack.kind, attack.side));
					}
				}
				case WAVE -> {
					if (attack.age >= attack.kind.warning) {
						over(attack);
						events.add(new Event(What.STRUCK, attack.kind, -1));
					}
				}
			}
		}
	}

	/** Whoever has lived it once knows it. */
	private void over(Attack attack) {
		attacks.remove(attack);
		seen |= 1 << attack.kind.ordinal();
	}

	/** Nobody fed it: it feeds itself. */
	private void tear(List<Event> events) {
		int side = -1;
		for (int tries = 0; tries < 32 && side < 0; tries++) {
			int one = (int) (next() * SIDES);
			side = (ribs >> one & 1) != 0 ? one : -1;
		}
		pay(Cause.HUNGER, rules.torn);
		if (side >= 0) {
			ribs &= ~(1 << side);
			slag[side] = -1;
			events.add(new Event(What.RIB_TORN, Kind.HUNGER, side));
		}
	}

	/** Somebody was not ready for a wave: the server says so, once for each strike. */
	public void thrown() {
		pay(Cause.WAVE, rules.struck);
	}

	private void pay(Cause cause, double price) {
		grip -= price;
		costs[cause.ordinal()] += price;
	}

	/** What cost the most. */
	public Cause worst() {
		int worst = 0;
		for (int cause = 1; cause < costs.length; cause++) {
			worst = costs[cause] > costs[worst] ? cause : worst;
		}
		return Cause.values()[worst];
	}

	double cost(Cause cause) {
		return costs[cause.ordinal()];
	}

	private void plan(List<Event> events) {
		if (left <= 0 || age >= length || --nextIn > 0) {
			return;
		}
		boolean alone = attacks.stream().anyMatch(attack -> isNew(attack.kind));
		if (alone || attacks.size() >= atOnce(wave)) {
			nextIn = TICKS / 2;
			return;
		}
		Kind kind = choose();
		// Each kind first comes alone, so that everybody learns it.
		if (isNew(kind) && !attacks.isEmpty()) {
			nextIn = TICKS / 2;
			return;
		}
		Attack attack = new Attack(kind, chooseSide(kind), 0, kind == Kind.HUNGER ? LEAST_BITES + (int) Math.round(weight() * (MOST_BITES - LEAST_BITES)) : 0);
		attacks.add(attack);
		last = kind.ordinal();
		left--;
		events.add(new Event(What.ANNOUNCED, kind, attack.side));
		int rest = Math.max(TICKS, length - age);
		// What is left of the wave, shared between what is left to do, never quite regular.
		nextIn = (int) (rest / (left + 1.0) * (0.65 + 0.6 * next()));
	}

	/** Whether nobody has lived this one until its end yet. */
	private boolean isNew(Kind kind) {
		return (seen >> kind.ordinal() & 1) == 0;
	}

	private Kind choose() {
		double all = 0;
		double[] weights = new double[Kind.values().length];
		for (Kind kind : Kind.values()) {
			weights[kind.ordinal()] = kind.ordinal() == last ? 0 : kind == temper.liked ? 2.2 : 1;
			all += weights[kind.ordinal()];
		}
		double drawn = next() * all;
		for (Kind kind : Kind.values()) {
			drawn -= weights[kind.ordinal()];
			if (drawn < 0) {
				return kind;
			}
		}
		return Kind.DRIFT;
	}

	private int chooseSide(Kind kind) {
		if (kind == Kind.HUNGER || kind == Kind.WAVE) {
			return 0;
		}
		for (int tries = 0; tries < 32; tries++) {
			int side = (int) (next() * SIDES);
			if ((ribs >> side & 1) != 0 && slag[side] < 0) {
				return side;
			}
		}
		return (int) (next() * SIDES);
	}

	/** For the commands and the tests: this wave is over, and the hole gets its breath back. */
	public void openLock() {
		stage = Stage.LOCK;
		attacks.clear();
		age = 0;
		held = 0;
	}

	private void lock(Orders orders, List<Event> events) {
		held = orders.raised > 0 && offset() < CENTRED ? held + 1 : Math.max(0, held - 2);
		if (held >= LOCK_HOLD) {
			grip = Math.min(1, grip + rules.lock);
			events.add(new Event(What.LOCKED, null, wave));
			if (wave + 1 == WAVES) {
				stage = Stage.WON;
				events.add(new Event(What.WON, null, -1));
			} else {
				startWave(wave + 1);
				events.add(new Event(What.WAVE_STARTS, null, wave));
			}
		} else if (age >= LOCK_WINDOW) {
			// Fifteen seconds more of the same.
			stage = Stage.WAVE;
			age = 0;
			length = EXTRA;
			left = 1 + wave / 2;
			nextIn = 2 * TICKS;
			events.add(new Event(What.LOCK_MISSED, null, -1));
		}
	}

	private void hold(Orders orders) {
		double before = grip;
		double away = offset();
		if (away > NEAR) {
			pay(Cause.RIBS, STEP * (rules.edge + (rules.edgeMost - rules.edge) * Math.min(1, (away - NEAR) / (1 - NEAR))));
		}
		boolean starving = attacks.stream().anyMatch(attack -> attack.kind == Kind.HUNGER && !attack.announced());
		if (starving) {
			pay(Cause.HUNGER, STEP * rules.starving);
		}
		int blind = 0;
		for (int side = 0; side < SIDES; side++) {
			blind += slag[side] >= SLAG_WAKES || (ribs >> side & 1) == 0 ? 1 : 0;
		}
		if (blind > 0) {
			pay(Cause.SLAG, STEP * rules.blinded * blind);
		}
		if (orders.energy < 1) {
			pay(Cause.ENERGY, STEP * rules.power * (1 - Math.max(0, orders.energy)));
		}
		if (grip == before && grip > 0 && away < CENTRED) {
			grip = Math.min(1, grip + rules.calm * STEP);
		}
	}

	// ---- What is known of it

	public static double angle(int side) {
		return Math.PI / 4 * side;
	}

	/** Whether a cannon still holds. */
	public boolean works(int side) {
		return (ribs >> side & 1) != 0 && burnt[side] == 0 && slag[side] < SLAG_WAKES;
	}

	/** Between 0, in the middle, and 1, against the ribs. */
	public double offset() {
		return Math.sqrt(x * x + z * z);
	}

	public double x() {
		return x;
	}

	public double z() {
		return z;
	}

	/** How fast it goes, in the same unit, each second. */
	public double speedX() {
		return vx;
	}

	public double speedZ() {
		return vz;
	}

	public double grip() {
		return grip;
	}

	public void setGrip(double grip) {
		// Below 0, it is lost at the next tick.
		this.grip = Math.clamp(grip, -1, 1);
	}

	public double heat(int side) {
		return heat[side];
	}

	/** Ticks before a burnt cannon works again. */
	public int burnt(int side) {
		return burnt[side];
	}

	/** How long there has been slag on a cannon, in ticks, or -1. */
	public int slag(int side) {
		return slag[side];
	}

	public boolean rib(int side) {
		return (ribs >> side & 1) != 0;
	}

	public List<Attack> attacks() {
		return attacks;
	}

	public @Nullable Attack attack(Kind kind) {
		return attacks.stream().filter(attack -> attack.kind == kind).findFirst().orElse(null);
	}

	public Stage stage() {
		return stage;
	}

	public int wave() {
		return wave;
	}

	/** Ticks since this wave started, or since the lock opened. */
	public int age() {
		return age;
	}

	/** How much of the lock is closed, between 0 and 1. */
	public double locking() {
		return stage == Stage.LOCK ? Math.min(1, (double) held / LOCK_HOLD) : 0;
	}

	public int lockLeft() {
		return stage == Stage.LOCK ? LOCK_WINDOW - age : 0;
	}

	public Temper temper() {
		return temper;
	}

	public double mass() {
		return mass;
	}

	public int seed() {
		return seed;
	}
}
