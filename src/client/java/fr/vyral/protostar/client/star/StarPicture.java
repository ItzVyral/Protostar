package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.vyral.protostar.client.lens.HoleLook;
import fr.vyral.protostar.client.lens.HoleRenderer;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A living star inside an interface: the very same one as in the sky. */
public final class StarPicture extends PictureInPictureRenderer<StarPicture.State> {
	/** Far enough for all the rays to be almost parallel, and still inside the picture. */
	private static final float FAR = -800;
	/** The axis of the disc of a hole, seen from the front. The interfaces are drawn upside down. */
	private static final Vec3 FACE = new Vec3(0.28, -0.93, 0.24).normalize();
	/** Leans well enough in the simplified look. */
	private static final int FLAT_SEED = 250;

	/** @param radius in pixels of the interface */
	public record State(StarLook look, float radius, float glow, int x0, int y0, int x1, int y1, float scale, @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
	}

	public static void draw(GuiGraphicsExtractor graphics, StarLook look, float radius, float glow, int x, int y, int width, int height) {
		graphics.guiRenderState.addPicturesInPictureState(new State(look, radius, glow, x, y, x + width, y + height, 1, null, new ScreenRectangle(x, y, width, height)));
	}

	/** The look of a star that the player knows, wherever it is. */
	public static StarLook look(StarView star) {
		float seconds = Util.getMillis() % (long) (StarLook.LOOP * 1_000) / 1_000F;
		return new StarLook(seconds, star.heat(), Math.clamp((0.35F - star.stability()) / 0.35F, 0F, 1F), star.seed(), 0, 0, Vec3.ZERO, star.tint());
	}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	@Override
	protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
		// The picture is measured in real pixels, and the star is placed by hand: its shader must know where the eye is.
		float zoom = pose.last().pose().m00();
		Vec3 middle = new Vec3((state.x1 - state.x0) * zoom / 2, (state.y1 - state.y0) * zoom / 2, FAR);
		float radius = state.radius * zoom;
		PoseStack plain = new PoseStack();
		if (state.look.kind() == StarTint.HOLE) {
			// Its disc needs the room that the glow of a star takes.
			float shadow = radius * 0.55F;
			StarLook tilted = new StarLook(state.look.time(), state.look.heat(), state.look.strain(), state.look.seed(), 0, 0, FACE, StarTint.HOLE);
			if (!StarRenderer.simplified()) {
				collector.submitCustomGeometry(plain, StarPipelines.HOLE_PICTURE, (matrix, buffer) -> StarMesh.hole(matrix, buffer, tilted, middle, shadow));
			} else {
				HoleRenderer.draw(new HoleLook(shadow, state.look.heat(), 1, 1, state.look.strain(), state.look.time(), FLAT_SEED, 0, 1), middle, shadow, true, plain, collector);
			}
			return;
		}
		if (StarRenderer.simplified()) {
			collector.submitCustomGeometry(plain, StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> SimpleStar.surface(matrix, buffer, state.look, middle, radius));
			collector.submitCustomGeometry(plain, StarPipelines.LIGHT, (matrix, buffer) -> SimpleStar.halo(matrix, buffer, state.look, middle, radius, 1, state.glow, 0.7F, 0));
			return;
		}
		float grains = StarMesh.pixels(Math.min(6, radius));
		collector.submitCustomGeometry(plain, StarPipelines.SURFACE, (matrix, buffer) -> StarMesh.surface(matrix, buffer, state.look, middle, radius, 12, grains));
		collector.submitCustomGeometry(plain, StarPipelines.HALO, (matrix, buffer) -> StarMesh.halo(matrix, buffer, state.look, middle, radius, 1, state.glow, 0.7F, 0, grains));
		collector.submitCustomGeometry(plain, StarPipelines.FLAMES, (matrix, buffer) -> StarMesh.flames(matrix, buffer, state.look, middle, radius, 4, grains));
	}

	@Override
	protected String getTextureLabel() {
		return "protostar star";
	}
}
