package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import fr.vyral.protostar.Protostar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The drawing tools of the machines, for what is drawn in the world outside of any machine. */
public final class Shapes3D {
	/**
	 * Light added to what is behind it, without any texture. The game has the same one for its lightning, but that one hides
	 * what is drawn behind it afterwards.
	 */
	private static final RenderType LIGHT = RenderType.create("protostar_light", RenderSetup.builder(Shapes3D::lightPipeline).createRenderSetup());

	private Shapes3D() {
	}

	/**
	 * With the option "Improved transparency", the game draws what is see-through in three stages, each with its own pipeline.
	 * Without them it stops as soon as the light is drawn.
	 *
	 * @param stage null when the option is off
	 */
	private static RenderPipeline lightPipeline(@Nullable OitStage stage) {
		return RenderPipelines.dynamicPipeline(stage, "protostar_light", wanted -> RenderPipelines.finishDynamicPipeline(
				RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
						.withVertexShader("core/rendertype_lightning")
						.withFragmentShader("core/rendertype_lightning")
						.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
						.withPrimitiveTopology(PrimitiveTopology.QUADS)
						.withCull(false)
						.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)),
				"protostar_light", true, wanted, ordinary -> ordinary.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING)), staged -> staged.withShaderDefine("OIT_ADDITIVE"), null, null));
	}

	public static TextureAtlasSprite sprite(String name) {
		return Minecraft.getInstance().getAtlasManager().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Protostar.id("block/" + name)));
	}

	public static RenderType glow() {
		return MachineRenderer.glow();
	}

	public static RenderType cutout() {
		return MachineRenderer.cutout();
	}

	public static void box(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int light, int color) {
		MachineRenderer.box(pose, buffer, sprite, x1, y1, z1, x2, y2, z2, light, color);
	}

	public static void glowingBox(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int color) {
		MachineRenderer.glowingBox(pose, buffer, sprite, x1, y1, z1, x2, y2, z2, color);
	}

	/** A piece of a flat band of light between two points, each given with half of the width of the band. */
	public static void ribbon(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, Vec3 from, Vec3 fromSide, Vec3 to, Vec3 toSide, int color) {
		corner(pose, buffer, sprite, from.add(fromSide), color, 0, 0);
		corner(pose, buffer, sprite, from.subtract(fromSide), color, 0, 16);
		corner(pose, buffer, sprite, to.subtract(toSide), color, 16, 16);
		corner(pose, buffer, sprite, to.add(toSide), color, 16, 0);
	}

	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, Vec3 point, int color, float u, float v) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
				.setColor(color)
				.setUv(sprite.getU(u / 16), sprite.getV(v / 16))
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(pose, 0, 1, 0);
	}

	public static RenderType light() {
		return LIGHT;
	}

	/** A patch of light for {@link #light}, with a colour at each corner. */
	public static void lightQuad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, int colorA, Vec3 b, int colorB, Vec3 c, int colorC, Vec3 d, int colorD) {
		light(pose, buffer, a, colorA);
		light(pose, buffer, b, colorB);
		light(pose, buffer, c, colorC);
		light(pose, buffer, d, colorD);
	}

	private static void light(PoseStack.Pose pose, VertexConsumer buffer, Vec3 point, int color) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
