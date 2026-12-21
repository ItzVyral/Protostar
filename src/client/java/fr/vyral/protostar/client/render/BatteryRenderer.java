package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.machine.BatteryBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** The column of light, whose height is the charge. */
final class BatteryRenderer extends MachineRenderer<BatteryBlockEntity> {
	private final TextureAtlasSprite energy = sprite("energy");

	BatteryRenderer(BlockEntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		if (state.fill > 0.005F) {
			float top = 3 + 10 * state.fill;
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) ->
					glowingBox(matrix, buffer, energy, 5, 3, 5, 11, top, 11, WHITE));
		}
	}
}
