package fr.vyral.protostar.gadget;

import net.minecraft.world.phys.Vec3;

/**
 * The flight of the sail: the gliding of the game, and the light of a star that pushes. The client moves the player, the
 * server burns the energy: both read the same numbers here.
 */
public final class Sail {
	/** In blocks per tick, where the push leads. The air takes its share: 34 and 48 blocks per second in the end. */
	private static final double PUSHED = 1.9;
	private static final double SPRINTING = 2.7;
	private static final double GRIP = 0.08;
	/** Energy per tick. Gliding costs nothing. */
	public static final int USE = 250;
	public static final int SPRINT_USE = 750;
	/** Faster than this, in blocks per tick, the air breaks. */
	public static final double BANG = 2;
	/** Between two clicks on the key, in ticks. */
	public static final int DELAY = 5;

	private Sail() {
	}

	/** One tick of light in the sail, in the direction of the eyes. */
	public static Vec3 push(Vec3 speed, Vec3 look, boolean sprinting) {
		return speed.add(look.scale(sprinting ? SPRINTING : PUSHED).subtract(speed).scale(GRIP));
	}

	public static int use(boolean sprinting) {
		return sprinting ? SPRINT_USE : USE;
	}
}
