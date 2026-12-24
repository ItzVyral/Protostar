package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.hole.Precession;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;

/**
 * What a held black hole becomes while it is gorged: its disc outshines everything, and two jets leave by its poles. It is the same hole
 * all along, and the same one afterwards, to the last grain: what it eats meanwhile goes into the jets. Only maths.
 */
public final class Quasar {
	public enum Stage {
		CALM,
		/** Everything holds its breath. */
		OMEN,
		BURNING
	}

	/** What has just happened, for those who show it. */
	public enum Event {
		NONE,
		/** It is full: it will light if that goes on. */
		GORGING, OMEN, LIT,
		/** It was fed too little during the omen. */
		BROKEN,
		OUT
	}

	/** What a hole must be to light. */
	public static final double LEAST_MASS = 80;
	public static final double LEAST_STABILITY = 0.8;
	/** Below this mass, it goes out at once. */
	private static final double KEPT_MASS = 70;
	/** How long it must be full, then how long the omen lasts, in ticks. */
	public static final int GORGING = 1_200;
	public static final int OMEN = 200;
	/** What it eats each tick at the least mass, as a mass: twenty of the lightest things there are, each second. */
	private static final double NEED = 0.002;
	/** How long it remembers a meal, in ticks. */
	private static final double MEMORY = 100;
	/** It keeps a little more than it needs: a regular meal never leaves a hole in its appetite. */
	private static final double MOST = 1.1;
	/** Under this, it goes out: from the last meal to the end, thirty seconds. */
	public static final double STARVING = 0.6;
	public static final int FADING = 540;
	/** Against the same hole at its hottest. */
	private static final double BRIGHTER = 8;

	/** What is saved of it. One that burned does not burn any more when the world opens again: nobody was there to hold it. */
	record Saved(double appetite, int gorged, Best best) {
		static final Saved NONE = new Saved(0, 0, Best.NONE);
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.DOUBLE.optionalFieldOf("appetite", 0.0).forGetter(Saved::appetite),
				Codec.INT.optionalFieldOf("gorged", 0).forGetter(Saved::gorged),
				Best.CODEC.optionalFieldOf("best", Best.NONE).forGetter(Saved::best)
		).apply(fields, Saved::new));
	}

	/** The longest that this hole was held as a quasar, in ticks, and the most that it ever gave, per tick. */
	public record Best(int ticks, int energy) {
		public static final Best NONE = new Best(0, 0);
		static final Codec<Best> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.INT.optionalFieldOf("ticks", 0).forGetter(Best::ticks),
				Codec.INT.optionalFieldOf("energy", 0).forGetter(Best::energy)
		).apply(fields, Best::new));

		Best or(int newTicks, int newEnergy) {
			return newTicks <= ticks && newEnergy <= energy ? this : new Best(Math.max(ticks, newTicks), Math.max(energy, newEnergy));
		}
	}

	/**
	 * What everybody in the level sees of it.
	 *
	 * @param leanX how far its axis leans to the east, in degrees
	 * @param leanZ the same to the south
	 */
	public record Look(Stage stage, float leanX, float leanZ, Best best) {
		public static final Look NONE = new Look(Stage.CALM, 0, 0, Best.NONE);

		void write(ByteBuf buffer) {
			buffer.writeByte(stage.ordinal());
			if (stage != Stage.CALM) {
				buffer.writeFloat(leanX).writeFloat(leanZ);
			}
			buffer.writeInt(best.ticks).writeInt(best.energy);
		}

		static Look read(FriendlyByteBuf buffer) {
			Stage stage = Stage.values()[Math.clamp(buffer.readByte(), 0, Stage.values().length - 1)];
			float x = stage == Stage.CALM ? 0 : buffer.readFloat();
			float z = stage == Stage.CALM ? 0 : buffer.readFloat();
			return new Look(stage, x, z, new Best(buffer.readInt(), buffer.readInt()));
		}

		boolean looksLike(Look other) {
			return stage == other.stage && Math.abs(leanX - other.leanX) < 0.05F && Math.abs(leanZ - other.leanZ) < 0.05F;
		}
	}

	private Stage stage = Stage.CALM;
	private double appetite;
	private int gorged;
	/** Ticks since the omen, or the light, started. */
	private int age;
	private int fading;
	private double eaten;
	private boolean told;
	private boolean fed;
	/** Which way its jets go, while it burns. */
	private @Nullable Precession axis;
	/** For the commands and the tests: it is fed by itself for this long. */
	private int served;
	private Best best;

	Quasar(Saved saved) {
		best = saved.best;
		appetite = Double.isFinite(saved.appetite) ? Math.clamp(saved.appetite, 0, MOST) : 0;
		gorged = Math.clamp(saved.gorged, 0, GORGING - 1);
	}

	Saved saved() {
		return new Saved(appetite, lit() ? 0 : gorged, best);
	}

	// ---- The rules

	/** What it wants to eat each tick, as a mass. */
	public static double need(double mass) {
		return NEED * Math.max(LEAST_MASS, mass) / LEAST_MASS;
	}

	/** What it gives each tick, before the settings of the world. */
	public static double light(double mass, double appetite, int squeeze) {
		return BRIGHTER * StarBalance.light(StarStage.BLACK_HOLE, mass, StarStage.BLACK_HOLE.hottest(), squeeze, 0) * Math.clamp(appetite, 0, 1);
	}

	// ---- Its life

	/** Something has fallen in. */
	void eat(double mass) {
		eaten += mass;
	}

	/**
	 * One tick.
	 *
	 * @param hydrogen what the valve gave, as a mass
	 * @param ready    whether it is held well enough to light
	 * @param watched  whether somebody is there. It never burns alone
	 */
	public Event tick(double mass, double hydrogen, boolean ready, boolean watched) {
		appetite = Math.clamp(appetite + ((eaten + hydrogen) / need(mass) - appetite) / MEMORY, 0, MOST);
		eaten = 0;
		if (served > 0) {
			served--;
			appetite = MOST;
		}
		return switch (stage) {
			case CALM -> gorge(ready && watched);
			case OMEN -> {
				if (appetite < STARVING || !ready || !watched) {
					calm();
					gorged = GORGING / 2;
					yield Event.BROKEN;
				}
				if (++age < OMEN) {
					yield Event.NONE;
				}
				stage = Stage.BURNING;
				age = 0;
				yield Event.LIT;
			}
			case BURNING -> {
				age++;
				fed = appetite >= STARVING && watched;
				fading = fed ? Math.max(0, fading - 2) : fading + 1;
				if (fading < FADING && mass >= KEPT_MASS) {
					yield Event.NONE;
				}
				calm();
				yield Event.OUT;
			}
		};
	}

	/** Full for a minute. A break costs twice its length, and never everything. */
	private Event gorge(boolean allowed) {
		gorged = allowed && appetite >= 1 ? gorged + 1 : Math.max(0, gorged - 2);
		if (gorged >= GORGING) {
			stage = Stage.OMEN;
			age = 0;
			fading = 0;
			told = false;
			return Event.OMEN;
		}
		told &= gorged > 0;
		if (gorged < 20 || told) {
			return Event.NONE;
		}
		told = true;
		return Event.GORGING;
	}

	/** It has just been lit: this is what will have to be held. */
	public void steer(Precession axis) {
		this.axis = axis;
		fed = true;
	}

	/** Its axis, or null while it does not burn. */
	public @Nullable Precession axis() {
		return axis;
	}

	/** Whether it eats enough. Otherwise its jets are dying, and they do not lean any more. */
	public boolean fed() {
		return fed;
	}

	/** Back to what it was. Nothing breaks. */
	public void calm() {
		axis = null;
		fed = false;
		stage = Stage.CALM;
		gorged = 0;
		age = 0;
		fading = 0;
		told = false;
	}

	// ---- What is known of it

	/** Whether what it eats goes into the jets, and no more into the hole. */
	public boolean lit() {
		return stage != Stage.CALM;
	}

	public boolean burning() {
		return stage == Stage.BURNING;
	}

	public Stage stage() {
		return stage;
	}

	/** 1 when it is full. */
	public double appetite() {
		return appetite;
	}

	/** How much more it would take right now, as a mass. */
	public double room(double mass) {
		return (MOST - appetite) * need(mass) * MEMORY;
	}

	/** Ticks before the omen if it goes on eating, or below 0 when it is not full. */
	public int gorgedIn() {
		return stage == Stage.CALM && gorged > 0 ? GORGING - gorged : -1;
	}

	/** Ticks before it lights. */
	public int litIn() {
		return stage == Stage.OMEN ? OMEN - age : 0;
	}

	/** Ticks before it goes out if nothing changes, or below 0 when it is fed. */
	public int outIn() {
		return stage == Stage.BURNING && fading > 0 ? FADING - fading : -1;
	}

	/** Ticks since it was lit. */
	public int age() {
		return age;
	}

	public Look look() {
		return axis == null ? new Look(stage, 0, 0, best) : new Look(stage, (float) axis.x(), (float) axis.z(), best);
	}

	/** It has burned for this long, and gives this much. */
	public void remember(int energy) {
		best = best.or(age, energy);
	}

	public Best best() {
		return best;
	}

	// ---- For the commands and the tests

	/** It is fed by itself for some ticks. 0 cuts the food. */
	public void serve(int ticks) {
		served = ticks;
	}

	/** Straight to the end of the minute, or of the omen. */
	public void hurry() {
		if (stage == Stage.CALM) {
			gorged = GORGING - 1;
		} else if (stage == Stage.OMEN) {
			age = OMEN - 1;
		}
	}
}
