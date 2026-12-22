package fr.vyral.protostar.gadget;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How hot a plasma lance is, kept with the item.
 *
 * @param heat   between 0 and 1. The hotter, the stronger
 * @param locked it went too far, and refuses to fire until it has cooled down
 */
public record LanceState(float heat, boolean locked) {
	public static final LanceState COLD = new LanceState(0, false);
	/** Seven seconds of fire. */
	public static final float RISE = 1F / 140;
	public static final float FALL = 1F / 100;
	/** A lance that locked itself works again below this. */
	public static final float UNLOCK = 0.35F;
	public static final Codec<LanceState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("heat", 0F).forGetter(LanceState::heat),
			Codec.BOOL.optionalFieldOf("locked", false).forGetter(LanceState::locked)
	).apply(instance, LanceState::new));

	/** After resting for some ticks. */
	public LanceState cooled(float ticks) {
		float left = Math.max(0, heat - FALL * ticks);
		return new LanceState(left, locked && left > UNLOCK);
	}

	/** From 1 for a cold lance to 2 for one about to lock. */
	public static float power(float heat) {
		return 1 + Math.clamp(heat, 0F, 1F);
	}
}
