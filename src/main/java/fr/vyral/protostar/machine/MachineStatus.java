package fr.vyral.protostar.machine;

import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Why a machine runs or not. Each one has a text and a hint saying what to do about it. */
public enum MachineStatus {
	RUNNING(Signal.ON),
	WARMING_UP(Signal.ON),
	/** Runs, but slower: the value is the missing energy per tick. */
	LOW_ENERGY(Signal.ON),
	WAITING_INPUT(Signal.OFF),
	NO_FUEL(Signal.OFF),
	ENERGY_FULL(Signal.OFF),
	NO_ENERGY(Signal.BLOCKED),
	OUTPUT_FULL(Signal.BLOCKED),
	NO_RECIPE(Signal.BLOCKED),
	CHARGING(Signal.ON),
	DISCHARGING(Signal.ON),
	BATTERY_IDLE(Signal.OFF),
	BATTERY_EMPTY(Signal.OFF),
	BATTERY_FULL(Signal.OFF),
	FILLING(Signal.ON),
	EMPTYING(Signal.ON),
	TANK_IDLE(Signal.OFF),
	TANK_EMPTY(Signal.OFF),
	TANK_FULL(Signal.OFF),
	LOWERING(Signal.ON),
	NOTHING_TO_PUMP(Signal.BLOCKED),
	WAITING_WATER(Signal.OFF),
	WAITING_OXYGEN(Signal.BLOCKED),
	/** Runs, but at a third of its speed. */
	UNBALANCED(Signal.ON),
	/** A multiblock with holes in it: the value is the number of missing blocks. */
	INCOMPLETE(Signal.BLOCKED),
	LEVER_DOWN(Signal.OFF),
	REDSTONE_STOP(Signal.OFF),
	WAITING_HYDROGEN(Signal.BLOCKED),
	PREHEATING(Signal.ON),
	/** The value is the least temperature for what is inside. */
	TOO_COLD(Signal.BLOCKED),
	PLASMA_READY(Signal.ON),
	VAPORIZING(Signal.ON),
	DRY_JACKETS(Signal.BLOCKED),
	/** The value is the time left, in seconds. */
	OVERHEATING(Signal.BLOCKED),
	RECOVERING(Signal.BLOCKED),
	/** Some chunks of the ring are not loaded: everything waits. */
	STAR_ASLEEP(Signal.OFF),
	/** The value is the time left, in seconds. */
	STAR_ALARM(Signal.BLOCKED),
	IGNITING(Signal.ON),
	COLLAPSING(Signal.BLOCKED),
	PYLONS_LOST(Signal.BLOCKED),
	/** The value is the missing energy per tick. */
	WEAK_FIELD(Signal.BLOCKED),
	STARVING(Signal.ON),
	/** The value is its stability, out of a hundred. */
	STAR_BURNING(Signal.ON),
	SKY_BLOCKED(Signal.BLOCKED),
	SKY_TOO_LOW(Signal.BLOCKED),
	STAR_TOO_CLOSE(Signal.BLOCKED),
	TOO_MANY_STARS(Signal.BLOCKED),
	ANCHOR_CHARGING(Signal.OFF),
	/** The value is what is missing, in buckets. */
	NEEDS_HYDROGEN(Signal.OFF),
	NEEDS_HELIUM(Signal.OFF),
	NEEDS_AMPOULES(Signal.OFF),
	STAR_READY(Signal.ON),
	NO_STAR_IN_SIGHT(Signal.OFF),
	LINE_BLOCKED(Signal.BLOCKED),
	/** The value is the light it gathers, per tick. */
	GATHERING(Signal.ON),
	/** The star becomes something else. The value is the time left, in seconds. */
	TURNING(Signal.ON),
	/** The value is the time left, in seconds. */
	ERUPTION_SOON(Signal.ON),
	ERUPTING(Signal.ON),
	/** Lenses that miss the beam of a pulsar: the value is how many. */
	OUT_OF_TUNE(Signal.BLOCKED),
	/** The value is the energy of the last beam. */
	PULSE_CAUGHT(Signal.ON),
	PULSE_BLIND(Signal.BLOCKED),
	/** The value is how wrong the redstone was, in ticks. */
	PULSE_EARLY(Signal.BLOCKED),
	PULSE_LATE(Signal.BLOCKED),
	PULSE_FULL(Signal.BLOCKED),
	FORGE_READY(Signal.ON),
	/** The value is the turn it is making. */
	FORGE_LAP(Signal.ON),
	/** The value is its stability, out of a hundred. */
	STAR_TIRED(Signal.BLOCKED),
	/** The pieces are on their way home. */
	FORGE_BACK(Signal.ON),
	/** What lies on the claws makes nothing yet. */
	FORGE_MISSING(Signal.OFF),
	STAR_TOO_YOUNG(Signal.BLOCKED),
	/** Too few lenses for the beam: the value is what is lost, out of a hundred. */
	BEAM_WASTED(Signal.BLOCKED),
	/** A hole that was given nothing for too long. The value is its stability, out of a hundred. */
	HOLE_HUNGRY(Signal.BLOCKED),
	/** The value is its mass: its end would be the worst of all. */
	HOLE_HEAVY(Signal.ON),
	/** For the forge: a lap would make it a star again. The value is its mass. */
	HOLE_TOO_LIGHT(Signal.BLOCKED),
	/** What lies on the claws is only forged around a black hole. */
	NEEDS_HOLE(Signal.BLOCKED),
	/** A gate without a thread. */
	GATE_ALONE(Signal.OFF),
	/** The other gate is not loaded: it wakes up when somebody comes close to this one. */
	GATE_ASLEEP(Signal.OFF),
	/** The other gate has lost some of its blocks. */
	GATE_BROKEN(Signal.BLOCKED),
	GATE_CARRIED(Signal.OFF),
	/** The value is the missing energy, on the poorer side. */
	GATE_HUNGRY(Signal.BLOCKED),
	GATE_CLOSED(Signal.OFF),
	/** The value is how far the other gate is, in blocks, or 0 when it is in another dimension. */
	GATE_OPEN(Signal.ON),
	/** The value is the level of the tanks above which it opens, out of a hundred. */
	WAITING_OVERFLOW(Signal.OFF),
	NO_WATER_AROUND(Signal.BLOCKED),
	/** The water still hides everything. */
	RELEASING(Signal.ON),
	/** The value is how many blocks are spoiled. */
	SPOILING_WATER(Signal.BLOCKED),
	WATER_SATURATED(Signal.BLOCKED),
	PUMPING_SPOILED(Signal.BLOCKED),
	/** Hydrogen and oxygen come out mixed. The value is the pressure, out of a hundred. */
	PRESSURE_RISING(Signal.BLOCKED),
	/** The value is the time left, in seconds. */
	PRESSURE_ALARM(Signal.BLOCKED),
	PRESSURE_HELD(Signal.OFF),
	CHOKED(Signal.BLOCKED),
	/** Makes clean water out of a spoiled one. */
	WASHING_WATER(Signal.ON),
	/** A part of the dome is not loaded. */
	DOME_ASLEEP(Signal.OFF),
	/** The value is how many feet have no rib. */
	DOME_RIBS(Signal.OFF),
	DOME_UNFOLDING(Signal.ON),
	/** No energy at all: nothing shines, nothing holds. */
	DOME_DARK(Signal.BLOCKED),
	/** The value is how many ribs have no cannon. */
	DOME_CANNONS(Signal.ON),
	DOME_READY(Signal.ON),
	/** The value is the star that it holds, as for the anchor. */
	DOME_HOLDS(Signal.ON),
	/** It waits for the heart of iron. The value is the time left, in seconds. */
	DOME_ARMED(Signal.ON),
	/** The giant is squeezed. The value is the time left, in seconds. */
	HOLE_SQUEEZED(Signal.ON),
	/** The hole fights. The value is the grip, out of a hundred. */
	HOLE_FIGHTS(Signal.BLOCKED),
	/** What a held hole is given against what it would take to light it, out of a hundred. */
	HOLE_APPETITE(Signal.ON),
	/** It is full, but too light, or too nervous: the value is its mass, or its stability out of a hundred. */
	QUASAR_TOO_LIGHT(Signal.ON),
	QUASAR_TOO_NERVOUS(Signal.ON),
	/** The value is the time left, in seconds: before the omen, before the light, and before it goes out. */
	QUASAR_SOON(Signal.BLOCKED),
	QUASAR_OMEN(Signal.BLOCKED),
	/** The value is what it gives, per tick. */
	QUASAR_BURNS(Signal.ON),
	QUASAR_FADES(Signal.ON),
	/** The value is the side that its jet leans towards. */
	QUASAR_LEANS(Signal.BLOCKED);

	private static final MachineStatus[] VALUES = values();

	private final Signal signal;

	MachineStatus(Signal signal) {
		this.signal = signal;
	}

	public Signal signal() {
		return signal;
	}

	/** Whether mixed gases are building up inside. */
	public boolean isUnderPressure() {
		return this == PRESSURE_RISING || this == PRESSURE_ALARM;
	}

	public static MachineStatus byIndex(int index) {
		return VALUES[Math.floorMod(index, VALUES.length)];
	}

	/** The number that goes with {@link #STAR_BURNING}: which star it is, and how steady. */
	public static int burning(StarState star) {
		return star.stage().ordinal() * 1_000 + (int) Math.round(star.stability() * 100);
	}

	public Component text(int value) {
		if (this == STAR_BURNING || this == DOME_HOLDS) {
			StarStage stage = StarStage.values()[Math.clamp(value / 1_000, 0, StarStage.values().length - 1)];
			return Component.translatable(key(), Component.translatable(stage.translationKey()), value % 1_000);
		}
		if (this == QUASAR_LEANS) {
			return Component.translatable(key(), Component.translatable("towards.protostar." + Math.floorMod(value, 8)));
		}
		return Component.translatable(this == GATE_OPEN && value == 0 ? key() + ".elsewhere" : key(), value);
	}

	public Component hint(int value) {
		return Component.translatable(key() + ".hint", value);
	}

	private String key() {
		return "status.protostar." + name().toLowerCase(Locale.ROOT);
	}
}
