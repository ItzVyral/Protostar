package fr.vyral.protostar.client.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.multiblock.PartLook;
import fr.vyral.protostar.multiblock.Blueprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** A multiblock in relief inside an interface, turning slowly or following the mouse. */
public final class BlueprintPicture extends PictureInPictureRenderer<BlueprintPicture.State> {
	/** Every layer at once. */
	static final int ALL_LAYERS = Integer.MIN_VALUE;
	private static final int CHOICE_MILLIS = 1_500;
	/** Beyond this, a plan is a ring: it has no corners. */
	private static final int WIDE = 8;

	/** @param layer the height of the layer shown alone above the faded ones, or {@link #ALL_LAYERS} */
	public record State(Blueprint plan, float yaw, float pitch, int layer, int x0, int y0, int x1, int y1, float scale, @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
			implements PictureInPictureRenderState {
	}

	/** Draws a plan in a rectangle of the screen. */
	static void draw(GuiGraphicsExtractor graphics, Blueprint plan, float yaw, float pitch, int layer, int x, int y, int width, int height) {
		float size;
		if (plan.reach() > WIDE) {
			// Wide but low: seen from this height, a ring leaves much room above and below it.
			float round = 2 * plan.reach() + 2;
			float tilt = Math.abs(pitch) * Mth.DEG_TO_RAD;
			size = Math.min(width / round, height / (round * Mth.sin(tilt) + (plan.top() - plan.bottom() + 2) * Mth.cos(tilt)));
		} else {
			// The widest view of the plan, corner to corner, must fit.
			size = Math.min(width, height) / (1.5F * (2 * plan.reach() + 1));
		}
		graphics.guiRenderState.addPicturesInPictureState(new State(plan, yaw, pitch, layer, x, y, x + width, y + height, size, null, new ScreenRectangle(x, y, width, height)));
	}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	@Override
	protected float getTranslateY(int height, int guiScale) {
		return height / 2F;
	}

	@Override
	protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_FLAT);
		pose.rotateDegrees(Axis.ZP, 180);
		pose.rotateDegrees(Axis.XP, -state.pitch);
		pose.rotateDegrees(Axis.YP, state.yaw);
		pose.translate(-0.5F, -0.5F - (state.plan.top() + state.plan.bottom()) / 2F, -0.5F);
		int turn = (int) (Util.getMillis() / CHOICE_MILLIS);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), (matrix, buffer) -> {
			for (Blueprint.Cell cell : state.plan.cells()) {
				boolean chosen = state.layer == ALL_LAYERS || cell.offset().getY() == state.layer;
				if (cell.part().empty() || state.layer != ALL_LAYERS && cell.offset().getY() > state.layer) {
					continue;
				}
				PoseStack.Pose place = matrix.copy();
				place.translate(cell.offset().getX(), cell.offset().getY(), cell.offset().getZ());
				QuadInstance instance = new QuadInstance();
				for (BakedQuad quad : PartLook.quads(PartLook.of(state.plan, cell, turn))) {
					// The same shades as in the world, whatever the angle of the picture.
					float shade = switch (quad.direction()) {
						case UP -> 1;
						case DOWN -> 0.5F;
						case NORTH, SOUTH -> 0.8F;
						case WEST, EAST -> 0.62F;
					};
					instance.setColor(ARGB.colorFromFloat(1, chosen ? shade : shade * 0.35F, chosen ? shade : shade * 0.38F, chosen ? shade : shade * 0.5F));
					buffer.putBakedQuad(place, quad, instance);
				}
			}
		});
	}

	@Override
	protected String getTextureLabel() {
		return "protostar blueprint";
	}
}
