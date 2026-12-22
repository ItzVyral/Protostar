package fr.vyral.protostar.machine;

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
	GATHERING(Signal.ON);

	private static final MachineStatus[] VALUES = values();

	private final Signal signal;

	MachineStatus(Signal signal) {
		this.signal = signal;
	}

	public Signal signal() {
		return signal;
	}

	public static MachineStatus byIndex(int index) {
		return VALUES[Math.floorMod(index, VALUES.length)];
	}

	public Component text(int value) {
		return Component.translatable(key(), value);
	}

	public Component hint(int value) {
		return Component.translatable(key() + ".hint", value);
	}

	private String key() {
		return "status.protostar." + name().toLowerCase(Locale.ROOT);
	}
}
