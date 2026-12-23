package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.machine.BankBlock;
import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.Visual;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What is behind the glass of the tanks and batteries. Each block draws its own part, without any face towards those that it is joined to. */
final class BankRenderers {
	private static final int WATER_LIGHT = 10;

	private BankRenderers() {
	}

	private abstract static class Joined<T extends MachineBlockEntity> extends MachineRenderer<T> {
		private final TextureAtlasSprite steel = sprite("steel");
		/** How far the glass is from the edges of the block, in pixels. */
		private final float glass;

		Joined(BlockEntityRendererProvider.Context context, float glass) {
			super(context);
			this.glass = glass;
		}

		/** The sides are those of the world: nothing turns with the front of the machine. */
		@Override
		public void extractRenderState(T machine, MachineRenderState state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
			super.extractRenderState(machine, state, partialTick, camera, breaking);
			state.facing = Direction.NORTH;
			state.innerEdges.clear();
			BlockState own = machine.getBlockState();
			BlockState[] beside = new BlockState[6];
			for (Direction side : Direction.values()) {
				state.joined[side.ordinal()] = BankBlock.isJoined(own, side);
				beside[side.ordinal()] = state.joined[side.ordinal()] ? machine.getLevel().getBlockState(machine.getBlockPos().relative(side)) : null;
			}
			for (Direction first : Direction.values()) {
				for (Direction second : Direction.values()) {
					if (first.ordinal() < second.ordinal() && first.getAxis() != second.getAxis() && beside[first.ordinal()] != null && beside[second.ordinal()] != null && !BankBlock.isJoined(beside[first.ordinal()], second)) {
						state.innerEdges.add(new Direction[] {first, second});
					}
				}
			}
		}

		static float low(MachineRenderState state, Direction side, float alone) {
			return state.joined[side.ordinal()] ? 0 : alone;
		}

		static float high(MachineRenderState state, Direction side, float alone) {
			return state.joined[side.ordinal()] ? 16 : alone;
		}

		/** Where the group turns inwards, no block has a frame of its own: a thin post closes the glass. */
		final void frame(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			if (state.innerEdges.isEmpty()) {
				return;
			}
			collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> {
				for (Direction[] edge : state.innerEdges) {
					float[] from = {0, 0, 0};
					float[] to = {16, 16, 16};
					for (Direction side : edge) {
						int axis = side.getAxis().ordinal();
						// Between two floors, the glass ends at the block itself.
						float deep = side.getAxis() == Direction.Axis.Y ? 1.5F : glass + 0.4F;
						if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
							from[axis] = 16 - deep;
							to[axis] = 16.02F;
						} else {
							from[axis] = -0.02F;
							to[axis] = deep;
						}
					}
					box(matrix, buffer, steel, from[0], from[1], from[2], to[0], to[1], to[2], state.lightCoords, WHITE);
				}
			});
		}
	}

	static final class Tank extends Joined<FluidTankBlockEntity> {
		private final TextureAtlasSprite swirl = sprite("gas");

		Tank(BlockEntityRendererProvider.Context context) {
			super(context, 1.2F);
		}

		@Override
		public void extractRenderState(FluidTankBlockEntity tank, MachineRenderState state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
			super.extractRenderState(tank, state, partialTick, camera, breaking);
			state.fullAbove = state.joined[Direction.UP.ordinal()] && tank.getLevel().getBlockEntity(tank.getBlockPos().above()) instanceof FluidTankBlockEntity above
					&& !above.visual().tanks().isEmpty() && above.visual().tanks().getFirst().fill() > 0;
		}

		/** Liquids fill from the bottom, with one surface from edge to edge. A gas fills all its space, and only gets denser. */
		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			frame(state, pose, collector);
			Visual.Level content = state.tanks.isEmpty() ? null : state.tanks.getFirst();
			if (content == null || content.fill() <= 0) {
				return;
			}
			float x1 = low(state, Direction.WEST, 2);
			float y1 = low(state, Direction.DOWN, 2.6F);
			float z1 = low(state, Direction.NORTH, 2);
			float x2 = high(state, Direction.EAST, 14);
			float y2 = high(state, Direction.UP, 13.4F);
			float z2 = high(state, Direction.SOUTH, 14);
			int color = FluidColors.of(content.fluid());
			boolean[] hidden = state.joined.clone();
			if (FluidColors.isLiquid(content.fluid())) {
				float top = y1 + (y2 - y1) * content.fill();
				hidden[Direction.UP.ordinal()] = state.fullAbove && content.fill() >= 1;
				// Lava lights itself. Water keeps a faint light, so that a tank can still be read at night.
				int shade = content.fluid().isOf(Fluids.LAVA) ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.withBlock(state.lightCoords, Math.max(WATER_LIGHT, LightCoordsUtil.block(state.lightCoords)));
				collector.submitCustomGeometry(pose, cutout(), (matrix, buffer) -> openBox(matrix, buffer, swirl, x1, y1, z1, x2, top, z2, shade, color, false, hidden));
			} else {
				int misty = ARGB.color(0.25F + 0.7F * content.fill(), color);
				collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> openBox(matrix, buffer, swirl, x1, y1, z1, x2, y2, z2, 0, misty, true, hidden));
			}
		}
	}

	/** A wall of light, which fills like one glass however many batteries make it. */
	static final class Battery extends Joined<BatteryBlockEntity> {
		private final TextureAtlasSprite energy = sprite("energy");

		Battery(BlockEntityRendererProvider.Context context) {
			super(context, 4);
		}

		@Override
		void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector) {
			frame(state, pose, collector);
			float fill = Math.clamp(state.detail / BatteryBlockEntity.FULL_DETAIL, 0F, 1F);
			if (fill <= 0.005F) {
				return;
			}
			float x1 = low(state, Direction.WEST, 5);
			float y1 = low(state, Direction.DOWN, 3);
			float z1 = low(state, Direction.NORTH, 5);
			float x2 = high(state, Direction.EAST, 11);
			float z2 = high(state, Direction.SOUTH, 11);
			float top = y1 + (high(state, Direction.UP, 13) - y1) * fill;
			boolean[] hidden = state.joined.clone();
			hidden[Direction.UP.ordinal()] = state.joined[Direction.UP.ordinal()] && fill > 0.99F;
			collector.submitCustomGeometry(pose, glow(), (matrix, buffer) -> openBox(matrix, buffer, energy, x1, y1, z1, x2, top, z2, 0, WHITE, true, hidden));
		}
	}
}
