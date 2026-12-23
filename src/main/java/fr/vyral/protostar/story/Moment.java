package fr.vyral.protostar.story;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The moments worth keeping. The name written in the saves is {@link #id}: new ones may be added anywhere. */
public enum Moment {
	ARRIVAL("arrival", null),
	GENERATOR("generator", "firebox_hot"),
	DOUBLED("doubled", "ore_milled"),
	FLIGHT("flight", "first_flight"),
	CREEPER("creeper", "creeper_thrown"),
	DEATH("death", null),
	IGNITION("ignition", "star_lit"),
	NIGHT("night", null),
	EXPLOSION("explosion", "star_burst"),
	GIANT("giant", "stage_blue_giant"),
	HOLE("hole", "stage_black_hole"),
	GATE("gate", "gate_crossed");

	private static final Map<String, Moment> BY_EVENT = new HashMap<>();

	static {
		for (Moment moment : values()) {
			if (moment.event != null) {
				BY_EVENT.put(moment.event, moment);
			}
		}
	}

	private final String id;
	private final @Nullable String event;

	Moment(String id, @Nullable String event) {
		this.id = id;
		this.event = event;
	}

	public String id() {
		return id;
	}

	static @Nullable Moment of(String event) {
		return BY_EVENT.get(event);
	}

	static @Nullable Moment byId(String id) {
		for (Moment moment : values()) {
			if (moment.id.equals(id)) {
				return moment;
			}
		}
		return null;
	}
}
