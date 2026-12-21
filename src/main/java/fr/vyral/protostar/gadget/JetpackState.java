package fr.vyral.protostar.gadget;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** What a jetpack holds: hydrogen in droplets, and what it is doing, so that other players see its flames. */
public record JetpackState(long fuel, boolean hovering, boolean thrusting) {
	public static final JetpackState EMPTY = new JetpackState(0, false, false);
	public static final Codec<JetpackState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.optionalFieldOf("fuel", 0L).forGetter(JetpackState::fuel),
			Codec.BOOL.optionalFieldOf("hovering", false).forGetter(JetpackState::hovering),
			Codec.BOOL.optionalFieldOf("thrusting", false).forGetter(JetpackState::thrusting)
	).apply(instance, JetpackState::new));

	public JetpackState withFuel(long amount) {
		return new JetpackState(Math.clamp(amount, 0, JetpackItem.CAPACITY), hovering, thrusting);
	}

	public JetpackState withHovering(boolean enabled) {
		return new JetpackState(fuel, enabled, thrusting);
	}

	public JetpackState withThrusting(boolean active) {
		return new JetpackState(fuel, hovering, active);
	}

	public float ratio() {
		return (float) fuel / JetpackItem.CAPACITY;
	}
}
