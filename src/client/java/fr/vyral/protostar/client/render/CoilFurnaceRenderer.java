package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.machine.CoilFurnaceBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;

/** Coils going from dark copper to glowing orange, over the three items laid on the rack. */
final class CoilFurnaceRenderer extends MachineRenderer<CoilFurnaceBlockEntity> {
	private static final float[] COILS = {2.6F, 5, 7.4F, 9.8F};
	private static final int COLD = 0xFFB0683F;
	/** Stops at orange: gold would look like brass, and white is kept for plasma and stars. */
	private static final float HOTTEST = 0.5F;
	private final TextureAtlasSprite coil = sprite("coil");

	CoilFurnaceRenderer(BlockEntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		float heat = state.intensity;
		collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
			for (float z : COILS) {
				box(matrix, buffer, coil, 2, 10.4F, z, 14, 11.8F, z + 1.4F, state.lightCoords, COLD);
			}
		});
		if (heat > 0.05F) {
			// The glow covers the cold metal little by little.
			int color = ARGB.color(Math.min(1, heat * 1.6F), HeatColor.of(heat * HOTTEST));
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> {
				for (float z : COILS) {
					glowingBox(matrix, buffer, coil, 1.98F, 10.38F, z - 0.02F, 14.02F, 11.82F, z + 1.42F, color);
				}
			});
		}

		// The first lane is on the left of someone facing the machine.
		int itemLight = LightCoordsUtil.addSmoothBlockEmission(state.lightCoords, heat * 0.8F);
		for (int lane = 0; lane < state.items.size(); lane++) {
			if (state.items.get(lane).isEmpty()) {
				continue;
			}
			pose.pushPose();
			pose.translate((11.8F - 3.8F * lane) / 16, 7.9F / 16, 4.4F / 16);
			pose.rotateDegrees(Axis.XP, 24);
			pose.scale(0.27F, 0.27F, 0.27F);
			item(state.items.get(lane), pose, collector, itemLight);
			pose.popPose();
		}
	}
}
