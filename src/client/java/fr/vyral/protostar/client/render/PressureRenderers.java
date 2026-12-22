package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.machine.CentrifugeBlockEntity;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.HosePumpBlockEntity;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.Visual;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluids;

/** The moving parts of the Pressure tier. */
final class PressureRenderers {
	private static final Visual.Level EMPTY = new Visual.Level(FluidVariant.blank(), 0);
	private static final int WATER_LIGHT = 10;

	private PressureRenderers() {
	}

	private static Visual.Level level(MachineRenderState state, int index) {
		return index < state.tanks.size() ? state.tanks.get(index) : EMPTY;
	}

	/** Liquids fill from the bottom. A gas fills all its space, and only gets denser. */
	private static void fill(SubmitNodeCollector collector, PoseStack pose, TextureAtlasSprite sprite, Visual.Level content, int light, float x1, float y1, float z1, float x2, float y2, float z2) {
		if (content.fill() <= 0) {
			return;
		}
		boolean liquid = content.fluid().isOf(Fluids.WATER) || content.fluid().isOf(Fluids.LAVA);
		int color = FluidColors.of(content.fluid());
		if (liquid) {
			float top = y1 + (y2 - y1) * content.fill();
			// Lava lights itself. Water keeps a faint light, so that a tank can still be read at night.
			int shade = content.fluid().isOf(Fluids.LAVA) ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.withBlock(light, Math.max(WATER_LIGHT, LightCoordsUtil.block(light)));
			collector.submitCustomGeometry(pose, MachineRenderer.cutout(), (matrix, buffer) -> MachineRenderer.box(matrix, buffer, sprite, x1, y1, z1, x2, top, z2, shade, color));
		} else {
			int misty = ARGB.color(0.25F + 0.7F * content.fill(), color);
			collector.submitCustomGeometry(pose, MachineRenderer.glow(), (matrix, buffer) -> MachineRenderer.glowingBox(matrix, buffer, sprite, x1, y1, z1, x2, y2, z2, misty));
		}
	}

	static final class Tank extends MachineRenderer<FluidTankBlockEntity> {
		private final TextureAtlasSprite swirl = sprite("gas");

		Tank(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			fill(collector, pose, swirl, level(state, 0), state.lightCoords, 2, 2.6F, 2, 14, 13.4F, 14);
		}
	}

	static final class Pump extends MachineRenderer<HosePumpBlockEntity> {
		private final TextureAtlasSprite hose = sprite("hose");
		private final TextureAtlasSprite brass = sprite("brass");

		Pump(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public boolean shouldRenderOffScreen() {
			return true;
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			float length = state.detail;
			// The drum gets thinner as the hose goes down, and turns with it.
			float radius = 3.2F - 1.4F * length / HosePumpBlockEntity.MAX_DEPTH;
			for (int pass = 0; pass < 2; pass++) {
				pose.pushPose();
				pose.translate(0, 8.3F / 16, 0.5F);
				pose.rotateDegrees(Axis.XP, length * 140 + pass * 45);
				collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
					PoseStack.Pose shifted = matrix.copy();
					shifted.translate(0, -0.5F, -0.5F);
					box(shifted, buffer, hose, 3.4F, 8 - radius, 8 - radius, 12.6F, 8 + radius, 8 + radius, state.lightCoords, WHITE);
				});
				pose.popPose();
			}
			if (length > 0) {
				float gulp = state.signal == Signal.ON ? Mth.sin(state.spin * 0.5F) * 0.12F : 0;
				collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
					for (int block = 0; block < Mth.ceil(length); block++) {
						float top = -16F * block;
						float bottom = -16F * Math.min(length, block + 1);
						PoseStack.Pose shifted = matrix.copy();
						shifted.translate(0, (top - 16) / 16, 0);
						box(shifted, buffer, hose, 7 - gulp, 16 - (top - bottom), 7 - gulp, 9 + gulp, 16, 9 + gulp, state.lightCoords, WHITE);
					}
					PoseStack.Pose head = matrix.copy();
					head.translate(0, -length - 0.2F, 0);
					box(head, buffer, brass, 6.4F, 0, 6.4F, 9.6F, 3.2F, 9.6F, state.lightCoords, WHITE);
				});
			}
		}
	}

	static final class Electrolyzer extends MachineRenderer<ElectrolyzerBlockEntity> {
		private final TextureAtlasSprite swirl = sprite("gas");

		Electrolyzer(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			Visual.Level water = level(state, ElectrolyzerBlockEntity.WATER);
			column(state, pose, collector, water, level(state, ElectrolyzerBlockEntity.HYDROGEN), 9, 2);
			column(state, pose, collector, water, level(state, ElectrolyzerBlockEntity.OXYGEN), 3, 1);
		}

		/** Water below, gas above, and twice as many bubbles on the hydrogen side. */
		private void column(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector, Visual.Level water, Visual.Level gas, float x, int bubbles) {
			float surface = 4.7F + (water.fill() > 0 ? 1 + 4.2F * water.fill() : 0);
			if (water.fill() > 0) {
				fill(collector, pose, swirl, new Visual.Level(water.fluid(), 1), state.lightCoords, x, 4.8F, 3.4F, x + 4, surface, 7.4F);
			}
			// Never on the same plane as the water or the brass caps: both would flicker.
			fill(collector, pose, swirl, gas, state.lightCoords, x, surface + 0.1F, 3.4F, x + 4, 11.7F, 7.4F);
			if (state.signal != Signal.ON || state.intensity < 0.05F || water.fill() <= 0) {
				return;
			}
			int color = ARGB.color(0.9F, x > 8 ? FluidColors.HYDROGEN : FluidColors.OXYGEN);
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> {
				for (int index = 0; index < bubbles * 4; index++) {
					float rise = Mth.frac(state.spin * 0.03F + index * 0.37F);
					float bx = x + 0.6F + Mth.frac(index * 0.618F + 0.2F) * 2.4F + Mth.sin(state.spin * 0.2F + index) * 0.15F;
					float by = 4.9F + (surface - 5.2F) * rise;
					glowingBox(matrix, buffer, swirl, bx, by, 3.25F, bx + 0.5F, by + 0.5F, 3.6F, color);
				}
			});
		}
	}

	static final class Centrifuge extends MachineRenderer<CentrifugeBlockEntity> {
		private final TextureAtlasSprite steel = sprite("steel");
		private final TextureAtlasSprite brass = sprite("brass");

		Centrifuge(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			boolean shaking = state.detail > 0 && state.intensity > 0.05F;
			float wobble = shaking ? Mth.sin(state.spin * 3.1F) * 0.35F * state.intensity : 0;
			float tilt = shaking ? Mth.sin(state.spin * 1.7F) * 5 * state.intensity : 0;
			pose.pushPose();
			pose.translate((8 + wobble) / 16, 0, (8 - wobble) / 16);
			pose.rotateDegrees(Axis.ZP, tilt);
			pose.rotateDegrees(Axis.YP, state.spin * (shaking ? 18 : 36));
			pose.translate(-0.5F, 0, -0.5F);
			collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
				box(matrix, buffer, brass, 7, 12.2F, 7, 9, 15.6F, 9, state.lightCoords, WHITE);
				box(matrix, buffer, steel, 1.4F, 14, 7.2F, 14.6F, 15, 8.8F, state.lightCoords, WHITE);
				for (float x : new float[] {1.2F, 11.4F}) {
					box(matrix, buffer, steel, x, 12.2F, 6.3F, x + 3.4F, 14.4F, 9.7F, state.lightCoords, WHITE);
					box(matrix, buffer, brass, x - 0.1F, 13.6F, 6.2F, x + 3.5F, 14.1F, 9.8F, state.lightCoords, WHITE);
				}
			});
			for (int arm = 0; arm < Math.min(2, state.items.size()); arm++) {
				if (!state.items.get(arm).isEmpty()) {
					pose.pushPose();
					pose.translate((arm == 0 ? 13.1F : 2.9F) / 16, 15.6F / 16, 0.5F);
					pose.rotateDegrees(Axis.YP, 90);
					pose.scale(0.26F, 0.26F, 0.26F);
					item(state.items.get(arm), pose, collector, state.lightCoords);
					pose.popPose();
				}
			}
			pose.popPose();
		}
	}
}
