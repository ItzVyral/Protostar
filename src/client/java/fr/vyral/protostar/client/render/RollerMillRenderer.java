package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.machine.Signal;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;

/** Two ribbed rollers turning towards each other, the item shaking between them, and the dust piling up below. */
final class RollerMillRenderer extends MachineRenderer<RollerMillBlockEntity> {
	private static final float DEGREES = 18;
	private static final float HALF = 2.25F;
	private final TextureAtlasSprite roller = sprite("mill_roller");

	RollerMillRenderer(BlockEntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		roller(state, pose, collector, 4.75F, state.spin * DEGREES);
		roller(state, pose, collector, 11.25F, -state.spin * DEGREES + 22.5F);
		if (state.items.size() == 2) {
			crushedItem(state, pose, collector);
			dust(state, pose, collector);
		}
	}

	private static void crushedItem(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		if (state.items.getFirst().isEmpty()) {
			return;
		}
		boolean crushing = state.signal == Signal.ON && state.intensity > 0.05F;
		float sink = crushing ? Mth.frac(state.spin * 0.025F) : 0;
		float shake = crushing ? Mth.sin(state.spin * 2.3F) * 0.3F * state.intensity : 0;
		pose.pushPose();
		pose.translate((8 + shake) / 16, (15.4F - 1.6F * sink) / 16, 0.5F);
		pose.rotateDegrees(Axis.YP, 90 + shake * 14);
		pose.scale(0.42F, 0.42F, 0.42F);
		item(state.items.getFirst(), pose, collector, state.lightCoords);
		pose.popPose();
	}

	/** Three small heaps in the chute, as long as the machine holds finished dust. */
	private static void dust(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		if (state.items.getLast().isEmpty()) {
			return;
		}
		for (int heap = 0; heap < 3; heap++) {
			pose.pushPose();
			pose.translate((5.6F + heap * 2.4F) / 16, 4.7F / 16, (0.9F + heap % 2 * 0.15F) / 16);
			pose.scale(0.24F, 0.24F, 0.24F);
			item(state.items.getLast(), pose, collector, state.lightCoords);
			pose.popPose();
		}
	}

	/** Two crossed boxes make an eight-sided roller. */
	private void roller(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector, float z, float angle) {
		pose.pushPose();
		pose.translate(0, 12.25F / 16, z / 16);
		pose.rotateDegrees(Axis.XP, angle);
		for (int pass = 0; pass < 2; pass++) {
			collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
				PoseStack.Pose shifted = matrix.copy();
				shifted.translate(0, -0.5F, -0.5F);
				box(shifted, buffer, roller, 3, 8 - HALF, 8 - HALF, 13, 8 + HALF, 8 + HALF, state.lightCoords, WHITE);
			});
			pose.rotateDegrees(Axis.XP, 45);
		}
		pose.popPose();
	}
}
