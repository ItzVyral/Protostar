package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.buffers.Std140Builder;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.HoleShape;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;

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
 * @param white  whether it gives instead of taking: its middle shines, and its disc is pale
 * @param held   whether a dome stands around it: the walls of a hall must stay walls, so the light only bends close to it
 */
public record HoleLook(float radius, float heat, float open, float bend, float strain, float time, int seed, int trace, float shown, boolean white, boolean held) {
	public HoleLook(float radius, float heat, float open, float bend, float strain, float time, int seed, int trace, float shown) {
		this(radius, heat, open, bend, strain, time, seed, trace, shown, false, false);
	}

	public HoleLook(float radius, float heat, float open, float bend, float strain, float time, int seed, int trace, float shown, boolean white) {
		this(radius, heat, open, bend, strain, time, seed, trace, shown, white, false);
	}

	/** The shadow looks this much bigger than the horizon that every length of hole.glsl is measured with. */
	private static final float SHADOW = 2.6F;
	private static final float FAR = 12;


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
		Vec3 axis = HoleShape.axis(seed);
		numbers.putVec4((float) middle.x, (float) middle.y, (float) middle.z, radius / SHADOW)
				.putVec4((float) axis.x, (float) axis.y, (float) axis.z, time)
				.putVec4(heat, open, bend * comfort(), strain)
				.putVec4(steps, Math.floorMod(seed, 1_000) / 10F, shown, white ? 1 : 0)
				.putVec4(ARGB.redFloat(trace), ARGB.greenFloat(trace), ARGB.blueFloat(trace), ARGB.alphaFloat(trace))
				.putVec4(held ? 1 : 0, 0, 0, 0).putVec4(0, 0, 0, 0);
	}
}
