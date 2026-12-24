package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.config.ProtostarConfig;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The two jets of a quasar: one leaves through the crown of the dome and never ends, the other one falls on the console, that drinks it. */
final class QuasarJets {
	private static final double SKY_LENGTH = 480;
	private static final double WIDE = 7;
	private static final double WIDE_BELOW = 1.8;
	/** From the anchor to where the console drinks. */
	private static final double CONSOLE = 1.6;
	private static final int BLUE = 0xFF8FC7FF;

	private QuasarJets() {
	}

	/** @param pixels how big the hole itself looks */
	static void draw(ClientStar star, long gameTime, float partialTick, float pixels, Vec3 camera, Frustum frustum, PoseStack pose, SubmitNodeCollector collector) {
		float strength = star.jets(partialTick) * (ProtostarConfig.get().animations() ? StarComfort.flashing(0.45F, 0.7F) : 0.45F);
		if (strength <= 0) {
			return;
		}
		Vec3 middle = star.centre(gameTime, partialTick);
		Vec3 axis = star.axis(partialTick);
		Vec3 top = middle.add(axis.scale(SKY_LENGTH));
		Vec3 low = middle.subtract(axis.scale((middle.y - star.view().anchor().getY() - CONSOLE) / Math.max(0.5, axis.y)));
		if (frustum.isVisible(new AABB(middle, top).inflate(WIDE))) {
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> PulsarBeams.beam(matrix, buffer, middle, top, camera, WIDE, BLUE, strength * PulsarBeams.near(camera, middle, top), 0, pixels));
		}
		if (frustum.isVisible(new AABB(middle, low).inflate(WIDE_BELOW))) {
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> PulsarBeams.beam(matrix, buffer, middle, low, camera, WIDE_BELOW, BLUE, strength * PulsarBeams.near(camera, middle, low), 0.8F, pixels));
		}
	}
}
