package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.buffers.Std140Builder;
import fr.vyral.protostar.config.ProtostarConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How a black hole looks right now. The shaders read exactly this.
 *
 * @param radius of its shadow, in blocks
 * @param heat   of its disc, between 0 and 1. A cold disc is not seen at all
 * @param open   how much of the disc is lit, from the inside out, between 0 and 1
 * @param bend   how much it bends the light, between 0 and 1
 * @param strain how much the disc trembles, between 0 and 1
 * @param time   in seconds
 * @param trace  the colour left by what it swallowed last. Its alpha is what remains of it
 * @param shown  how much of it is there at all, between 0 and 1
 */
public record HoleLook(float radius, float heat, float open, float bend, float strain, float time, int seed, int trace, float shown) {
	/** The disc, as parts of the radius of the shadow. */
	public static final float DISC_INNER = 1.154F;
	public static final float DISC_OUTER = 2.808F;
	/** The shadow looks this much bigger than the horizon that every length of hole.glsl is measured with. */
	private static final float SHADOW = 2.6F;
	private static final float FAR = 12;
	private static final double TILT = Math.toRadians(22);

	/** Which way the disc leans. Every hole has its own. */
	public static Vec3 axis(int seed) {
		double way = Math.floorMod(seed, 1_000) / 1_000.0 * Mth.TWO_PI;
		return new Vec3(Math.sin(TILT) * Math.cos(way), Math.cos(TILT), Math.sin(TILT) * Math.sin(way));
	}

	/** A place on the disc, from its middle. The disc turns the way that the angle grows. */
	public static Vec3 onDisc(int seed, double angle, double away) {
		Vec3 axis = axis(seed);
		Vec3 east = axis.cross(new Vec3(1, 0, 0)).normalize();
		Vec3 north = axis.cross(east);
		return east.scale(Math.cos(angle) * away).add(north.scale(Math.sin(angle) * away));
	}

	/** What the player wants to bear, with the setting of the game for everything that distorts the picture. */
	public static float comfort() {
		return ProtostarConfig.get().starBending() * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
	}

	/** How far from the middle the light is bent. */
	float reach() {
		return radius / SHADOW * FAR;
	}

	/** Everything that follows the matrix in lens.glsl. */
	void write(Std140Builder numbers, Vec3 middle, int steps) {
		Vec3 axis = axis(seed);
		numbers.putVec4((float) middle.x, (float) middle.y, (float) middle.z, radius / SHADOW)
				.putVec4((float) axis.x, (float) axis.y, (float) axis.z, time)
				.putVec4(heat, open, bend * comfort(), strain)
				.putVec4(steps, Math.floorMod(seed, 1_000) / 10F, shown, 0)
				.putVec4(ARGB.redFloat(trace), ARGB.greenFloat(trace), ARGB.blueFloat(trace), ARGB.alphaFloat(trace))
				.putVec4(0, 0, 0, 0).putVec4(0, 0, 0, 0);
	}
}
