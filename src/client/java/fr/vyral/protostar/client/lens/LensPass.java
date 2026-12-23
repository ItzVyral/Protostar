package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import fr.vyral.protostar.Protostar;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * What bends the light. The whole picture of the world is copied once, then each hole and each gate paints itself over it,
 * reading the copy where its own light really comes from.
 *
 * <p>Nothing here may stop the game: whatever goes wrong, the simplified look takes over until the next start.
 */
public final class LensPass {
	/** More than that in one picture are drawn simplified. */
	private static final int MOST = 8;
	/** What lens.glsl reads for each of them, with the step that every graphics card accepts. */
	private static final int SLICE = 256;

	/**
	 * @param middle  from the camera, along the axes of the world
	 * @param reach   how far from its middle it touches the picture, in blocks
	 * @param numbers writes what follows the matrix in lens.glsl
	 * @param picture the streaks of a disc, or what is on the other side of a gate. Null when nobody knows
	 */
	public record Lens(RenderPipeline pipeline, Vec3 middle, double reach, Consumer<Std140Builder> numbers, @Nullable GpuTextureView picture) {
	}

	public static final RenderPipeline HOLE = pipeline("hole");
	public static final RenderPipeline GATE = pipeline("gate");

	private static final List<Lens> LENSES = new ArrayList<>();
	private static @Nullable TextureTarget copy;
	private static @Nullable MappableRingBuffer numbers;
	private static boolean hooked;
	private static boolean broken;

	private LensPass() {
	}

	private static RenderPipeline pipeline(String name) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(Protostar.id("pipeline/" + name))
				.withVertexShader(Protostar.id("core/lens"))
				.withFragmentShader(Protostar.id("core/" + name))
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayout.builder().withUniform("Lens", UniformType.UNIFORM_BUFFER).withUniform("SceneSampler", UniformType.COMBINED_IMAGE_SAMPLER)
						.withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER).withUniform("PictureSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withColorTargetState(ColorTargetState.DEFAULT)
				.build();
	}

	/** Before anything else that draws: the lenses of the last picture are forgotten, even when it was never shown. */
	public static void initialize() {
		LevelExtractionEvents.END_EXTRACTION.register(context -> LENSES.clear());
	}

	/** Whether the light can be bent on this computer. */
	public static boolean ready() {
		return hooked && !broken;
	}

	/** @return false when there are too many of them already */
	public static boolean add(Lens lens) {
		return LENSES.size() < MOST && LENSES.add(lens);
	}

	/** Called by the game itself, once the world is painted and before the hand of the player. */
	public static void draw() {
		if (broken) {
			return;
		}
		try {
			if (!hooked) {
				hooked = true;
				// Now, and not at the very moment when a hole opens.
				if (RenderSystem.getCompiledPipelineNullable(HOLE, RenderPassLayouts.COLOR_ONLY.subpass(0)) == null || RenderSystem.getCompiledPipelineNullable(GATE, RenderPassLayouts.COLOR_ONLY.subpass(0)) == null) {
					giveUp(null);
				}
			}
			if (!LENSES.isEmpty() && !broken) {
				paint(LENSES);
			}
		} catch (RuntimeException exception) {
			giveUp(exception);
		}
		LENSES.clear();
	}

	private static void giveUp(@Nullable RuntimeException exception) {
		broken = true;
		Protostar.LOGGER.warn("The light cannot be bent here: black holes and gates are drawn simplified", exception);
	}

	private static void paint(List<Lens> lenses) {
		Minecraft client = Minecraft.getInstance();
		RenderTarget main = client.gameRenderer.mainRenderTarget();
		if (copy == null || copy.width != main.width || copy.height != main.height) {
			if (copy != null) {
				copy.destroyBuffers();
			}
			copy = new TextureTarget("Protostar lens", main.width, main.height, GpuFormat.RGBA8_UNORM, null);
		}
		copy.copyColorFrom(main);
		// From the farthest to the nearest: each one bends what is behind it.
		lenses.sort(Comparator.comparingDouble((Lens lens) -> lens.middle.lengthSqr()).reversed());
		if (numbers == null) {
			numbers = new MappableRingBuffer(() -> "Protostar lenses", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, MOST * SLICE);
		}
		CameraRenderState camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		GpuBuffer buffer = numbers.currentBuffer();
		try (GpuBufferSlice.MappedView view = buffer.map(false, true)) {
			for (int index = 0; index < lenses.size(); index++) {
				Std140Builder builder = Std140Builder.intoBuffer(view.data().slice(index * SLICE, SLICE).order(ByteOrder.nativeOrder()));
				lenses.get(index).numbers.accept(builder.putMat4f(camera.viewRotationMatrix));
			}
		}
		Matrix4f toScreen = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
		// What has been painted since the picture was copied.
		List<int[]> painted = new ArrayList<>();
		RenderPass pass = open(main);
		try {
			for (int index = 0; index < lenses.size(); index++) {
				Lens lens = lenses.get(index);
				int[] box = box(toScreen, lens, main.width, main.height);
				if (box[2] <= 0 || box[3] <= 0) {
					continue;
				}
				if (painted.stream().anyMatch(under -> overlap(under, box))) {
					// The one that comes over another must see it: a new copy, which no pass may be open for.
					pass.close();
					copy.copyColorFrom(main);
					painted.clear();
					pass = open(main);
				}
				painted.add(box);
				CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(lens.pipeline, pass.activeSubpass());
				if (pipeline == null) {
					giveUp(null);
					break;
				}
				pass.setPipeline(pipeline);
				pass.setUniform("SceneSampler", copy.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				pass.setUniform("DepthSampler", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				pass.setUniform("PictureSampler", lens.picture == null ? copy.getColorTextureView() : lens.picture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				pass.setUniform("Lens", buffer.slice(index * SLICE, SLICE));
				pass.enableScissor(box[0], box[1], box[2], box[3]);
				pass.draw(3, 1, 0, 0);
			}
			pass.disableScissor();
		} finally {
			pass.close();
		}
		numbers.rotate();
	}

	private static RenderPass open(RenderTarget main) {
		RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Protostar lenses", RenderPassLayouts.COLOR_ONLY, main.getColorTextureView());
		RenderSystem.bindDefaultUniforms(pass);
		return pass;
	}

	private static boolean overlap(int[] one, int[] other) {
		return one[0] < other[0] + other[2] && other[0] < one[0] + one[2] && one[1] < other[1] + other[3] && other[1] < one[1] + one[3];
	}

	/** The part of the picture that a lens can touch: x, y, width and height, from the bottom left. */
	private static int[] box(Matrix4f toScreen, Lens lens, int width, int height) {
		float left = 1;
		float right = -1;
		float bottom = 1;
		float top = -1;
		for (int corner = 0; corner < 8; corner++) {
			Vector4f place = toScreen.transform(new Vector4f((float) (lens.middle.x + (corner & 1) * 2 * lens.reach - lens.reach), (float) (lens.middle.y + (corner >> 1 & 1) * 2 * lens.reach - lens.reach),
					(float) (lens.middle.z + (corner >> 2) * 2 * lens.reach - lens.reach), 1));
			if (place.w < 0.05F) {
				return new int[] {0, 0, width, height};
			}
			left = Math.min(left, place.x / place.w);
			right = Math.max(right, place.x / place.w);
			bottom = Math.min(bottom, place.y / place.w);
			top = Math.max(top, place.y / place.w);
		}
		// A little more: the steps of the player shake the picture, and this box does not know them.
		int x = Math.max(0, (int) ((left - 0.05F + 1) / 2 * width));
		int y = Math.max(0, (int) ((bottom - 0.05F + 1) / 2 * height));
		return new int[] {x, y, Math.min(width, (int) ((right + 0.05F + 1) / 2 * width)) - x, Math.min(height, (int) ((top + 0.05F + 1) / 2 * height)) - y};
	}
}
