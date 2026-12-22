package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;

/** Light that nothing hides, for the eyes of the stellar helmet. */
public final class StellarPipelines {
	public static final RenderType THROUGH_WALLS = RenderType.create("protostar_through_walls", RenderSetup.builder(StellarPipelines::pipeline).createRenderSetup());

	private StellarPipelines() {
	}

	private static RenderPipeline pipeline(@Nullable OitStage stage) {
		return RenderPipelines.dynamicPipeline(stage, "protostar_through_walls", wanted -> RenderPipelines.finishDynamicPipeline(
				RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
						.withVertexShader("core/position_color")
						.withFragmentShader("core/position_color")
						.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
						.withPrimitiveTopology(PrimitiveTopology.QUADS)
						.withCull(false)
						.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)),
				"protostar_through_walls", true, wanted, ordinary -> ordinary.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING)), staged -> staged.withShaderDefine("OIT_ADDITIVE"), null, null));
	}
}
