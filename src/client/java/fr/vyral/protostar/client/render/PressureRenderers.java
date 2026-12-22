package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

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
		private final TextureAtlasSprite coil = sprite("hose_coil");
		private final TextureAtlasSprite brass = sprite("brass");

		Pump(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		public boolean shouldRenderOffScreen() {
			return true;
		}

		/** The hose goes down into the dark: each block of it takes the light found there, not the light of the pump. */
		@Override
		public void extractRenderState(HosePumpBlockEntity pump, MachineRenderState state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
			super.extractRenderState(pump, state, partialTick, camera, breaking);
			state.depthLights = new int[Mth.ceil(state.detail)];
			for (int block = 0; block < state.depthLights.length; block++) {
				state.depthLights[block] = LightCoordsUtil.getLightCoords(pump.getLevel(), pump.getBlockPos().below(block + 1));
			}
		}

		/** Two opposite sides of an octagon lying along the x axis. */
		private static void side(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float x2, float radius, int light) {
			float half = radius * 0.414F;
			box(pose, buffer, sprite, x1, 8 - radius, 8 - half, x2, 8 + radius, 8 + half, light, WHITE);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			float length = state.detail;
			// The coil of hose gets thinner as it goes down, and turns with it. Two brass plates hold it.
			float radius = 3.2F - 1.2F * length / HosePumpBlockEntity.MAX_DEPTH;
			for (int pass = 0; pass < 4; pass++) {
				pose.pushPose();
				pose.translate(0, 8.3F / 16, 0.5F);
				pose.rotateDegrees(Axis.XP, length * 140 + pass * 45);
				// The ends of the four passes are not on the same plane: they would flicker.
				float end = 0.02F * pass;
				collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
					PoseStack.Pose shifted = matrix.copy();
					shifted.translate(0, -0.5F, -0.5F);
					side(shifted, buffer, coil, 4, 12, radius, state.lightCoords);
					side(shifted, buffer, brass, 3.4F + end, 4.2F - end, 3.7F, state.lightCoords);
					side(shifted, buffer, brass, 11.8F + end, 12.6F - end, 3.7F, state.lightCoords);
				});
				pose.popPose();
			}
			// From the coil to the hole in the floor.
			collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> box(matrix, buffer, hose, 7, 4, 7, 9, 8, 9, state.lightCoords, WHITE));
			if (length > 0) {
				float gulp = state.signal == Signal.ON ? Mth.sin(state.spin * 0.5F) * 0.12F : 0;
				collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
					for (int block = 0; block < Mth.ceil(length); block++) {
						float top = -16F * block;
						float bottom = -16F * Math.min(length, block + 1);
						PoseStack.Pose shifted = matrix.copy();
						shifted.translate(0, (top - 16) / 16, 0);
						box(shifted, buffer, hose, 7 - gulp, 16 - (top - bottom), 7 - gulp, 9 + gulp, 16, 9 + gulp, state.depthLights[block], WHITE);
					}
					PoseStack.Pose head = matrix.copy();
					head.translate(0, -length - 0.2F, 0);
					box(head, buffer, brass, 6.4F, 0, 6.4F, 9.6F, 3.2F, 9.6F, state.depthLights[Mth.ceil(length) - 1], WHITE);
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
			float surface = 4.7F + (water.fill() > 0 ? 1 + 5.7F * water.fill() : 0);
			if (water.fill() > 0) {
				fill(collector, pose, swirl, new Visual.Level(water.fluid(), 1), state.lightCoords, x, 4.8F, 3.4F, x + 4, surface, 7.4F);
			}
			// Never on the same plane as the water or the brass caps: both would flicker.
			// The gas is always well coloured: it is the sign by which this machine is known from afar.
			fill(collector, pose, swirl, gas.fill() > 0 ? new Visual.Level(gas.fluid(), 0.6F + 0.4F * gas.fill()) : gas, state.lightCoords, x, surface + 0.1F, 3.4F, x + 4, 15.2F, 7.4F);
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
		private static final float AXLE = 12.2F;
		private final TextureAtlasSprite steel = sprite("polished");
		private final TextureAtlasSprite brass = sprite("brass");

		Centrifuge(BlockEntityRendererProvider.Context context) {
			super(context);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			boolean shaking = state.detail > 0 && state.intensity > 0.05F;
			float wobble = shaking ? Mth.sin(state.spin * 3.1F) * 0.35F * state.intensity : 0;
			float tilt = shaking ? Mth.sin(state.spin * 1.7F) * 3 * state.intensity : 0;
			pose.pushPose();
			// Tilts around the top of its axle, so that the buckets never dip into the brackets.
			pose.translate((8 + wobble) / 16, AXLE / 16, (8 - wobble) / 16);
			pose.rotateDegrees(Axis.ZP, tilt);
			pose.rotateDegrees(Axis.YP, state.spin * (shaking ? 18 : 36));
			pose.translate(-0.5F, -AXLE / 16, -0.5F);
			collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
				box(matrix, buffer, brass, 7, 12, 7, 9, 15.6F, 9, state.lightCoords, WHITE);
				box(matrix, buffer, steel, 5.4F, 13.4F, 7.2F, 10.6F, 14.4F, 8.8F, state.lightCoords, WHITE);
				bucket(matrix, buffer, 1, state.lightCoords);
				bucket(matrix, buffer, 10.6F, state.lightCoords);
			});
			for (int arm = 0; arm < Math.min(2, state.items.size()); arm++) {
				if (!state.items.get(arm).isEmpty()) {
					pose.pushPose();
					// Two pieces of ore make a small heap, which is never seen edge-on.
					pose.translate((arm == 0 ? 12.8F : 3.2F) / 16, 14.3F / 16, 0.5F);
					for (int piece = 0; piece < 2; piece++) {
						pose.pushPose();
						pose.rotateDegrees(Axis.YP, piece * 90);
						pose.rotateDegrees(Axis.XP, 66);
						pose.scale(0.19F, 0.19F, 0.19F);
						item(state.items.get(arm), pose, collector, state.lightCoords);
						pose.popPose();
					}
					pose.popPose();
				}
			}
			pose.popPose();
		}

		/** An open bucket with a brass rim. Four walls and a floor, so that its content is seen from above. */
		private void bucket(PoseStack.Pose pose, VertexConsumer buffer, float x, int light) {
			box(pose, buffer, steel, x, 12.6F, 5.8F, x + 4.4F, 13.2F, 10.2F, light, WHITE);
			for (boolean rim : new boolean[] {false, true}) {
				TextureAtlasSprite sprite = rim ? brass : steel;
				float bottom = rim ? 14 : 13.2F;
				float top = rim ? 14.8F : 14;
				box(pose, buffer, sprite, x, bottom, 5.8F, x + 0.6F, top, 10.2F, light, WHITE);
				box(pose, buffer, sprite, x + 3.8F, bottom, 5.8F, x + 4.4F, top, 10.2F, light, WHITE);
				box(pose, buffer, sprite, x + 0.6F, bottom, 5.8F, x + 3.8F, top, 6.4F, light, WHITE);
				box(pose, buffer, sprite, x + 0.6F, bottom, 9.6F, x + 3.8F, top, 10.2F, light, WHITE);
			}
		}
	}
}
