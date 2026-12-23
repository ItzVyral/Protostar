package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.client.star.StarPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

/** Draws a black hole: with bent light when the computer and the player agree, or plain. */
public final class HoleRenderer {
	private HoleRenderer() {
	}

	/**
	 * @param middle from the camera
	 * @param pixels how big its shadow is on the screen
	 */
	public static void draw(HoleLook look, Vec3 middle, float pixels, boolean simple, PoseStack pose, SubmitNodeCollector collector) {
		if (look.radius() <= 0 || look.shown() <= 0) {
			return;
		}
		if (!simple && LensPass.ready() && LensPass.add(new LensPass.Lens(LensPass.HOLE, middle, look.reach(), numbers -> look.write(numbers, middle, steps(pixels)), DiscPicture.view()))) {
			return;
		}
		collector.submitCustomGeometry(pose, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> SimpleHole.shadow(matrix, buffer, look, middle));
		collector.submitCustomGeometry(pose, StarPipelines.PAINT, (matrix, buffer) -> SimpleHole.disc(matrix, buffer, look, middle));
		collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> SimpleHole.arches(matrix, buffer, look, middle));
	}

	/** The light is followed more closely when the hole is big, but not when it fills the whole screen. */
	private static int steps(float pixels) {
		return pixels >= 300 ? 24 : pixels >= 150 ? 28 : pixels >= 60 ? 26 : 18;
	}
}
