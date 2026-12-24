package fr.vyral.protostar.client.dome;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.LightBeams;
import fr.vyral.protostar.client.star.StarPipelines;
import fr.vyral.protostar.client.star.StarRenderer;
import fr.vyral.protostar.client.star.StarShow;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.DomeView;
import fr.vyral.protostar.dome.DomeWalk;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws the domes. Their walls are written once in the memory of the graphics card, and drawn in one go with the solid blocks of the
 * land: what is see-through, like the glow of a star, then comes over them as it should. Halos and beams are drawn with those of the stars.
 */
public final class DomeRenderer {
	/** More than that in one picture are not drawn. */
	private static final int MOST = 4;
	/** What dome.glsl reads for each of them, with the step that every graphics card accepts. */
	private static final int SLICE = 1_024;
	private static final double SEEN = 1_400;

	private static final VertexFormat FORMAT = VertexFormat.builder(0)
			.addAttribute("Place", GpuFormat.RGB32_FLOAT)
			.addAttribute("Before", GpuFormat.RGB32_FLOAT)
			.addAttribute("Facing", GpuFormat.RGBA8_SNORM)
			.addAttribute("Sheet", GpuFormat.RG32_FLOAT)
			.addAttribute("Kind", GpuFormat.RGBA8_UINT)
			.addAttribute("Baked", GpuFormat.RGBA8_UNORM)
			.build();

	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withLocation(Protostar.id("pipeline/dome"))
			.withVertexShader(Protostar.id("core/dome"))
			.withFragmentShader(Protostar.id("core/dome"))
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayout.builder().withUniform("Dome", UniformType.UNIFORM_BUFFER).build())
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build();

	private static @Nullable GpuBuffer corners;
	private static @Nullable GpuBuffer order;
	private static int frame;
	private static int shutters;
	private static @Nullable MappableRingBuffer numbers;
	/** For this picture: whether each dome shows its shutters. */
	private static final List<Boolean> SHOWN = new ArrayList<>();
	private static boolean broken;

	private DomeRenderer() {
	}

	public static void initialize() {
		LevelRenderEvents.COLLECT_SUBMITS.register(DomeRenderer::prepare);
	}

	/** How many domes were drawn in the last picture, for the tests. */
	public static int drawn() {
		return SHOWN.size();
	}

	private static void upload() {
		DomeMesh.Built built = DomeMesh.build();
		corners = RenderSystem.getDevice().createBuffer(() -> "Protostar dome", GpuBuffer.USAGE_VERTEX, built.data());
		int quads = built.corners() / 4;
		ByteBuffer indexes = ByteBuffer.allocateDirect(quads * 6 * 4).order(ByteOrder.nativeOrder());
		for (int quad = 0; quad < quads; quad++) {
			for (int corner : new int[] {0, 1, 2, 2, 3, 0}) {
				indexes.putInt(quad * 4 + corner);
			}
		}
		order = RenderSystem.getDevice().createBuffer(() -> "Protostar dome order", GpuBuffer.USAGE_INDEX, indexes.flip());
		frame = built.shutters() / 4 * 6;
		shutters = quads * 6 - frame;
		numbers = new MappableRingBuffer(() -> "Protostar dome numbers", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, MOST * SLICE);
		Protostar.LOGGER.debug("A dome has {} walls", quads);
	}

	private static void prepare(LevelSubmitContext context) {
		SHOWN.clear();
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || ClientDomes.all().isEmpty() || broken) {
			return;
		}
		CameraRenderState camera = context.levelState().cameraRenderState;
		float partialTick = context.levelState().worldPartialTicks;
		List<ClientDome> seen = new ArrayList<>();
		for (ClientDome dome : ClientDomes.all()) {
			Vec3 middle = DomeShape.middle(dome.view().anchor());
			double distance = middle.distanceTo(camera.pos);
			if (seen.size() < MOST && distance < SEEN && (distance > camera.depthFar * 0.6 || camera.cullFrustum.isVisible(new AABB(middle, middle).inflate(64, 8, 64).expandTowards(0, 108, 0)))) {
				seen.add(dome);
				lights(dome, camera, partialTick, context.poseStack(), context.submitNodeCollector());
			}
		}
		if (seen.isEmpty()) {
			return;
		}
		try {
			if (corners == null) {
				upload();
			}
			numbers.rotate();
			try (GpuBufferSlice.MappedView view = numbers.currentBuffer().map(false, true)) {
				for (int index = 0; index < seen.size(); index++) {
					write(Std140Builder.intoBuffer(view.data().slice(index * SLICE, SLICE).order(ByteOrder.nativeOrder())), seen.get(index), camera, client.gameRenderer.gameRenderState().lightmapRenderState, partialTick);
					SHOWN.add(seen.get(index).closed(partialTick) > 0);
				}
			}
		} catch (RuntimeException exception) {
			giveUp(exception);
		}
	}

	private static void giveUp(@Nullable RuntimeException exception) {
		broken = true;
		SHOWN.clear();
		Protostar.LOGGER.error("The domes cannot be drawn on this computer", exception);
	}

	/** Called by the game itself, once the solid blocks are painted. */
	public static void draw(RenderPass pass) {
		if (SHOWN.isEmpty() || broken) {
			return;
		}
		try {
			CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE, pass.activeSubpass());
			if (pipeline == null) {
				giveUp(null);
				return;
			}
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setVertexBuffer(0, corners.slice());
			pass.setIndexBuffer(order, IndexType.INT);
			for (int index = 0; index < SHOWN.size(); index++) {
				pass.setUniform("Dome", numbers.currentBuffer().slice((long) index * SLICE, SLICE));
				pass.drawIndexed(SHOWN.get(index) ? frame + shutters : frame, 1, 0, 0, 0);
			}
		} catch (RuntimeException exception) {
			giveUp(exception);
		}
	}

	// ---- The numbers

	/** The colour of what hangs there, the brightest of its three parts at 1. */
	static Vector3f colorOf(StarShow show) {
		int heat = show.kind() == StarTint.HOLE ? ARGB.linearLerp(0.35F, StarTint.of(StarTint.HOLE, 0.5F), 0xFFFFDB7D) : StarTint.of(show.kind(), Math.max(0.2F, show.heat()));
		Vector3f color = new Vector3f(ARGB.redFloat(heat), ARGB.greenFloat(heat), ARGB.blueFloat(heat));
		return color.div(Math.max(0.2F, Math.max(color.x, Math.max(color.y, color.z))));
	}

	private static final Vector3f BLAZE = new Vector3f(0.72F, 0.87F, 1);

	/** The same under a quasar: blue white, and it floods everything. */
	static Vector3f colorOf(StarShow show, float quasar) {
		return colorOf(show).lerp(BLAZE, quasar);
	}

	static float strengthOf(StarShow show, float quasar) {
		return strengthOf(show) + 1.3F * quasar;
	}

	static float strengthOf(StarShow show) {
		return Math.min(1.6F, show.kind() == StarTint.HOLE ? 1.25F * show.open() * (0.35F + 0.65F * show.heat()) : show.light());
	}

	/** Blue white, amber when what is held slips away, red when nothing holds it any more. */
	static Vector3f stripColor(ClientDome dome, float partialTick) {
		ClientStar star = dome.star();
		Vector3f calm = new Vector3f(0.62F, 0.86F, 1);
		if (star == null) {
			return calm;
		}
		float stability = star.stability(partialTick);
		float amber = Math.clamp((0.5F - stability) / 0.25F, 0F, 1F);
		float red = Math.clamp((0.22F - stability) / 0.2F, 0F, 1F);
		return calm.lerp(new Vector3f(1, 0.66F, 0.22F), amber).lerp(new Vector3f(1, 0.2F, 0.12F), red);
	}

	private static void write(Std140Builder numbers, ClientDome dome, CameraRenderState camera, LightmapRenderState lightmap, float partialTick) {
		DomeView view = dome.view();
		double time = dome.time(partialTick);
		Vec3 middle = DomeShape.middle(view.anchor()).subtract(camera.pos);
		// Past the end of the picture it is drawn closer and smaller, as the stars are.
		double furthest = camera.depthFar * 0.9;
		double farEdge = middle.length() + 125;
		float smaller = (float) Math.min(1, furthest / farEdge);
		float closed = dome.closed(partialTick);
		float crown = 1;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			crown = Math.min(crown, view.rib(side, time));
		}
		crown = Math.clamp((crown - 0.9F) * 10, 0, 1);
		StarShow show = dome.show(partialTick);
		Vec3 star = dome.target(partialTick);
		Vector3f color = show == null ? new Vector3f(1, 1, 1) : colorOf(show, dome.quasar(partialTick));
		float strength = show == null ? 0 : strengthOf(show, dome.quasar(partialTick));
		Vector3f sky = new Vector3f(lightmap.skyLightColor).mul(lightmap.skyFactor).add(new Vector3f(lightmap.ambientColor).mul(0.08F));
		Vector3f strip = stripColor(dome, partialTick);
		float light = dome.light.at(partialTick);
		numbers.putMat4f(camera.viewRotationMatrix)
				.putVec4((float) middle.x, (float) middle.y, (float) middle.z, smaller)
				.putVec4((float) (time % 72_000 / 20), closed, crown, light)
				.putVec4(dome.capLow.at(partialTick), dome.capTurn.at(partialTick), dome.flower.at(partialTick), dome.flowerTurn.at(partialTick))
				.putVec4((float) star.x, (float) star.y, (float) star.z, show == null ? 1 : Math.max(1, show.radius()))
				.putVec4(color.x, color.y, color.z, strength)
				.putVec4(sky.x, sky.y, sky.z, 0)
				.putVec4(0.105F, 0.12F, 0.175F, 0.0085F)
				.putVec4(strip.x, strip.y, strip.z, 1);
		// Beyond 1, what has just come out cools down.
		eight(numbers, side -> dome.torn(side, partialTick) > 0 ? 1.35F : view.rib(side, time) < 1 ? view.rib(side, time) : (float) Math.min(1.35, (time - view.ribs().get(side)) / DomeShape.UNFOLDING));
		eight(numbers, side -> view.shut(side, time));
		eight(numbers, side -> dome.torn(side, partialTick) > 0 ? 1 : view.cannon(side, time));
		eight(numbers, side -> view.rib(side, time) < 1 ? 0 : (float) Math.clamp((time - view.ribs().get(side) - DomeShape.UNFOLDING) / 60, 0, 1));
		for (int side = 0; side < DomeShape.SIDES; side++) {
			float[] aim = dome.aim(side, partialTick);
			numbers.putVec4(aim[0], aim[1], dome.draw[side].at(partialTick), dome.heat[side].at(partialTick));
		}
		eight(numbers, side -> dome.power[side].at(partialTick));
		eight(numbers, side -> dome.alert[side].at(partialTick));
		eight(numbers, side -> dome.torn(side, partialTick));
	}

	private interface Each {
		float of(int side);
	}

	private static void eight(Std140Builder numbers, Each each) {
		numbers.putVec4(each.of(0), each.of(1), each.of(2), each.of(3)).putVec4(each.of(4), each.of(5), each.of(6), each.of(7));
	}

	// ---- What only shines

	private static final List<List<Vec3>> STRIPS = new ArrayList<>();
	private static final int CYAN = 0xFF5FF2E8;

	private static void lights(ClientDome dome, CameraRenderState camera, float partialTick, PoseStack pose, SubmitNodeCollector collector) {
		if (STRIPS.isEmpty()) {
			for (int side = 0; side < DomeShape.SIDES; side++) {
				STRIPS.add(DomeMesh.strip(side));
			}
		}
		DomeView view = dome.view();
		Vec3 middle = DomeShape.middle(view.anchor());
		double distance = middle.distanceTo(camera.pos);
		if (distance > camera.depthFar * 0.85) {
			return;
		}
		double time = dome.time(partialTick);
		Vec3 eye = camera.pos.subtract(middle);
		float light = dome.light.at(partialTick);
		float closed = dome.closed(partialTick);
		Vector3f strip = stripColor(dome, partialTick);
		int color = ARGB.colorFromFloat(1, strip.x, strip.y, strip.z);
		if (light > 0.01F) {
			float strength = light * (0.2F + 0.2F * closed);
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> {
				for (int side = 0; side < DomeShape.SIDES; side++) {
					List<Vec3> points = STRIPS.get(side);
					int shown = (int) (view.rib(side, time) * (points.size() - 1));
					for (int piece = 0; piece < shown; piece++) {
						halo(matrix, buffer, points.get(piece).subtract(eye), points.get(piece + 1).subtract(eye), 2.6, color, strength);
						halo(matrix, buffer, points.get(piece).subtract(eye), points.get(piece + 1).subtract(eye), 0.9, color, strength * 1.5F);
					}
				}
			});
			for (int sector : DomeWalk.LIFTS) {
				if (view.rib(sector, time) >= 1 && view.rib((sector + 1) % DomeShape.SIDES, time) >= 1) {
					Vec3 foot = middle.add(DomeShape.at(DomeWalk.angleOfSector(sector), DomeWalk.LIFT_AWAY, 0.1));
					LightBeams.beam(collector, camera.pos, foot, foot.add(0, DomeShape.RINGS[2][0] + 2.5, 0), 0.75F, CYAN, 0.10F * light, (float) -(time % 72_000) * 2);
				}
			}
		}
		ClientStar star = dome.star();
		StarShow show = dome.show(partialTick);
		if (star == null || show == null || show.radius() <= 0) {
			return;
		}
		Vec3 target = dome.target(partialTick);
		boolean hole = star.view().stage() == StarStage.BLACK_HOLE;
		ClientFights.ClientFight fight = ClientFights.at(dome.view().anchor());
		for (int side = 0; side < DomeShape.SIDES; side++) {
			float power = dome.power[side].at(partialTick);
			float shining = Math.clamp((power - 0.7F) / 0.3F, 0, 1);
			if (shining <= 0) {
				continue;
			}
			Vec3 mouth = dome.mouth(side, partialTick);
			Vec3 way = target.subtract(mouth).normalize();
			// It ends just inside of what it holds. Around a hole, the bent light shows it only up to the edge of the shadow.
			Vec3 end = target.subtract(way.scale(show.radius() * (hole ? 0.05 : 0.97)));
			float heat = dome.heat[side].at(partialTick);
			int beam = ARGB.linearLerp(Math.clamp(heat * 1.4F, 0, 1), CYAN, 0xFFFFE2B8);
			// Those that somebody pushes with are twice as thick, and beat.
			float push = fight == null ? 0 : fight.pushing[side].at(partialTick);
			float beat = 0.9F + 0.1F * Mth.sin((float) (time % 72_000) * 0.35F + side) + 0.35F * push * (1 + 0.3F * Mth.sin((float) (time % 72_000) * 0.9F));
			LightBeams.beam(collector, camera.pos, middle.add(mouth), middle.add(end), 0.42F * (1 + 1.1F * push), beam, Math.min(1, 0.8F * shining * beat), (float) (time % 72_000) * 6);
			LightBeams.beam(collector, camera.pos, middle.add(mouth), middle.add(end), 0.17F * (1 + 1.4F * push), 0xFFFFFFFF, shining, 0);
			Vec3 flare = mouth.subtract(eye);
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> flare(matrix, buffer, flare, 2.4 * beat, beam, 0.55F * shining));
			for (double ring : new double[] {0, 1.55}) {
				Vec3 lamp = DomeShape.cannon(side).add(way.scale(ring)).subtract(eye);
				collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> flare(matrix, buffer, lamp, 3.6, beam, 0.16F * shining));
			}
			if (hole) {
				continue;
			}
			Vec3 touch = end.subtract(eye);
			collector.submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> flare(matrix, buffer, touch, 3.2 * beat, beam, 0.45F * shining));
		}
	}

	/** A soft band around a line, turned to the camera. */
	private static void halo(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 from, Vec3 to, double wide, int color, float strength) {
		Vec3 aside = to.subtract(from).cross(from).normalize().scale(wide);
		int bright = ARGB.color(strength, color);
		int gone = ARGB.color(0, color);
		StarRenderer.quad(pose, buffer, from, bright, to, bright, to.add(aside), gone, from.add(aside), gone);
		StarRenderer.quad(pose, buffer, from, bright, to, bright, to.subtract(aside), gone, from.subtract(aside), gone);
	}

	/** A round glow that always faces the camera. */
	private static void flare(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 at, double wide, int color, float strength) {
		Vec3 aside = at.cross(new Vec3(0, 1, 0)).normalize().scale(wide);
		Vec3 up = aside.cross(at).normalize().scale(wide);
		int bright = ARGB.color(strength, color);
		int gone = ARGB.color(0, color);
		int pieces = 12;
		for (int piece = 0; piece < pieces; piece += 2) {
			Vec3[] edge = new Vec3[3];
			for (int point = 0; point < 3; point++) {
				double angle = 2 * Math.PI * (piece + point) / pieces;
				edge[point] = at.add(aside.scale(Math.cos(angle))).add(up.scale(Math.sin(angle)));
			}
			StarRenderer.quad(pose, buffer, at, bright, edge[0], gone, edge[1], gone, edge[2], gone);
		}
	}
}
