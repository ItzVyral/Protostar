package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.Signal;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** Embers, flames that grow with the heat, and two pistons that pump faster and faster. */
final class FireboxGeneratorRenderer extends MachineRenderer<FireboxGeneratorBlockEntity> {
	private final TextureAtlasSprite embers = sprite("ember_glow");
	private final TextureAtlasSprite flame = sprite("flame");
	private final TextureAtlasSprite steel = sprite("steel");
	private final TextureAtlasSprite brass = sprite("brass");

	FireboxGeneratorRenderer(BlockEntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		boolean burning = state.signal == Signal.ON;
		float heat = state.intensity;
		int full = LightCoordsUtil.FULL_BRIGHT;

		float left = piston(state.spin, 0);
		float right = piston(state.spin, 0.5F);
		collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
			for (int index = 0; index < 2; index++) {
				float x = index == 0 ? 2.75F : 6.75F;
				float lift = index == 0 ? left : right;
				box(matrix, buffer, steel, x + 0.5F, 14.2F, 11, x + 1.5F, 14.6F + lift, 12, state.lightCoords, WHITE);
				box(matrix, buffer, brass, x, 14.6F + lift, 10.5F, x + 2, 15.6F + lift, 12.5F, state.lightCoords, WHITE);
			}
		});
		if (burning) {
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> {
				float height = 2.6F + 2.6F * heat;
				flame(matrix, buffer, 6.8F, 3.2F, 12.8F, height, false);
				flame(matrix, buffer, 5F, 3F, 13, height * 0.8F, true);
				flame(matrix, buffer, 3.4F, 3.6F, 12.4F, height * 0.5F, false);
			});
		}

		float glow = burning ? 0.35F + 0.65F * heat : heat * 0.8F;
		if (glow > 0.02F) {
			int color = ARGB.white(glow);
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> {
				quad(matrix, buffer, embers, full, color, 0, 1, 0, 3, 4.25F, 2.5F, 13, 4.25F, 2.5F, 13, 4.25F, 8, 3, 4.25F, 8, 3, 2.5F, 13, 8);
				quad(matrix, buffer, embers, full, color, 0, 1, 0, 13, 4.2F, 2.45F, 3, 4.2F, 2.45F, 3, 3, 2.45F, 13, 3, 2.45F, 3, 11.8F, 13, 13);
			});
		}
	}

	/** Pistons rise fast and fall slowly, half a turn apart. */
	private static float piston(float spin, float phase) {
		float cycle = Mth.frac(spin * 0.06F + phase);
		float curve = cycle < 0.3F ? Mth.sin(cycle / 0.3F * Mth.HALF_PI) : Mth.cos((cycle - 0.3F) / 0.7F * Mth.HALF_PI);
		return spin == 0 ? 0 : curve * 1.4F;
	}

	private void flame(PoseStack.Pose pose, VertexConsumer buffer, float z, float x1, float x2, float height, boolean mirrored) {
		quad(pose, buffer, flame, LightCoordsUtil.FULL_BRIGHT, WHITE, 0, 1, 0, x2, 4 + height, z, x1, 4 + height, z, x1, 4, z, x2, 4, z,
				mirrored ? 16 : 0, 0, mirrored ? 0 : 16, 16);
	}
}
