package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import fr.vyral.protostar.Protostar;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** How the stars are painted. Everything see-through also exists for the game's improved transparency, which draws it in three stages. */
public final class StarPipelines {
	/** Read by star.vsh. The names are the only ones that the game can write, whatever they hold here. */
	private static final VertexFormat FORMAT = VertexFormat.builder(0)
			.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
			.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
			.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
			.addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
			.addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
			.addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
			.addAttribute(DefaultVertexFormat.NORMAL_SEMANTIC_NAME, GpuFormat.RGBA8_SNORM)
			.addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
			.build();

	/** The ball itself: it hides what is behind it, clouds and sky included. */
	public static final RenderType SURFACE = RenderType.create("protostar_star", RenderSetup.nonOitBuilder(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(Protostar.id("pipeline/star"))
			.withVertexShader(Protostar.id("core/star"))
			.withFragmentShader(Protostar.id("core/star"))
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			// The interfaces are drawn upside down, where the front would look like the back.
			.withCull(false)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build()).createRenderSetup());

	public static final RenderType HALO = seeThrough("star_halo", BlendFunction.TRANSLUCENT, false, builder -> builder
			.withVertexShader(Protostar.id("core/star"))
			.withFragmentShader(Protostar.id("core/star_halo"))
			.withVertexBinding(0, FORMAT));

	public static final RenderType FLAMES = seeThrough("star_flames", BlendFunction.TRANSLUCENT, false, builder -> builder
			.withVertexShader(Protostar.id("core/star"))
			.withFragmentShader(Protostar.id("core/star_flare"))
			.withVertexBinding(0, FORMAT));

	/** The two jets of a quasar, and the glare around it. */
	public static final RenderType JET = seeThrough("star_jet", BlendFunction.LIGHTNING, true, builder -> builder
			.withVertexShader(Protostar.id("core/star_jet"))
			.withFragmentShader(Protostar.id("core/star_jet"))
			.withVertexBinding(0, FORMAT));

	/** A whole black hole on one square, for the interfaces. */
	public static final RenderType HOLE_PICTURE = RenderType.create("protostar_hole_picture", RenderSetup.nonOitBuilder(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(Protostar.id("pipeline/star_hole"))
			.withVertexShader(Protostar.id("core/star"))
			.withFragmentShader(Protostar.id("core/star_hole"))
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withCull(false)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build()).createRenderSetup());

	/** Plain light with a colour at each corner. Unlike that of the game's lightning, the fog of the distance never eats it. */
	public static final RenderType LIGHT = seeThrough("star_light", BlendFunction.LIGHTNING, true, builder -> builder
			.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR));

	/** Plain colours too, but laid over what is behind them: a red that stays red in full daylight. */
	public static final RenderType PAINT = seeThrough("star_paint", BlendFunction.TRANSLUCENT, false, builder -> builder
			.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR));

	private static final Identifier PUFF_NOISE = Protostar.id("textures/effect/puff_noise.png");

	/** The fire and the smoke of an explosion: balls painted on flat squares. They hide what is behind them, so their order does not matter. */
	private static final RenderType PUFFS = puffs("star_puffs", "star_puff", false);
	/** The same, painted from the front to the back without what is hidden. */
	private static final RenderType FRONT_PUFFS = puffs("star_front_puffs", "star_puff_front", false);

	/** The same for the hottest moments of the big ones, far from the ground: their balls are flat, and what they hide costs nothing. */
	public static final RenderType FLAT_PUFFS = puffs("star_flat_puffs", "star_puff", true);

	/** Vulkan always knows the newer language that {@link #FRONT_PUFFS} is written in. */
	public static RenderType puffs() {
		return RenderSystem.getDevice().getDeviceInfo().backendName().equals("Vulkan") ? FRONT_PUFFS : PUFFS;
	}

	private static RenderType puffs(String name, String shader, boolean flat) {
		RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(Protostar.id("pipeline/" + name))
				.withVertexShader(Protostar.id("core/star"))
				.withFragmentShader(Protostar.id("core/" + shader))
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withVertexBinding(0, FORMAT)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withCull(false)
				.withColorTargetState(ColorTargetState.DEFAULT)
				.withDepthStencilState(DepthStencilState.DEFAULT);
		return RenderType.create("protostar_" + name, RenderSetup.nonOitBuilder((flat ? builder.withShaderDefine("FLAT_PUFF") : builder).build())
				.withTexture("Sampler0", PUFF_NOISE, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)).createRenderSetup());
	}

	/** The ball of the simplified mode, painted corner by corner with a shader of the game. */
	public static final RenderType SIMPLE_SURFACE = RenderType.create("protostar_simple_star", RenderSetup.nonOitBuilder(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withLocation(Protostar.id("pipeline/simple_star"))
			.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			// The interfaces are drawn upside down, where the front would look like the back.
			.withCull(false)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build()).createRenderSetup());

	private StarPipelines() {
	}

	private static RenderType seeThrough(String name, BlendFunction blend, boolean additive, Function<RenderPipeline.Builder, RenderPipeline.Builder> shaders) {
		Map<Optional<OitStage>, RenderPipeline> pipelines = new ConcurrentHashMap<>();
		return RenderType.create("protostar_" + name, RenderSetup.builder(stage -> pipelines.computeIfAbsent(Optional.ofNullable(stage), key -> build(name, blend, additive, shaders, stage)))
				.createRenderSetup());
	}

	private static RenderPipeline build(String name, BlendFunction blend, boolean additive, Function<RenderPipeline.Builder, RenderPipeline.Builder> shaders, @Nullable OitStage stage) {
		RenderPipeline.Builder builder = shaders.apply(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET))
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withCull(false)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
		return RenderPipelines.finishDynamicPipeline(builder, "protostar_" + name, true, stage, plain -> plain.withColorTargetState(new ColorTargetState(blend)),
				improved -> {
					if (additive) {
						improved.withShaderDefine("OIT_ADDITIVE");
					}
				}, null, null);
	}
}
