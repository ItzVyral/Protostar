package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.client.render.StellarLight;
import fr.vyral.protostar.client.star.StarMesh;
import fr.vyral.protostar.client.star.StarPipelines;
import fr.vyral.protostar.client.star.StarRenderer;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A ball of glass with another place inside it, held by four claws. */
public final class GateRenderer implements BlockEntityRenderer<GateCoreBlockEntity, GateRenderer.State> {
	private static final int VIOLET = 0xFF9D86FF;
	private static final int UNKNOWN = 0xFF1C1440;
	/** From its middle, in radii of the ball. */
	private static final float REACH = 3.4F;
	private static final int TAIL = 14;

	public static final class State extends BlockEntityRenderState {
		private Vec3 middle = Vec3.ZERO;
		private float open;
		private float seconds;
		private ClientGates.@Nullable Window window;
	}

	public GateRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 128;
	}

	@Override
	public void extractRenderState(GateCoreBlockEntity gate, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(gate, state, partialTick, camera, breaking);
		state.middle = gate.middle();
		state.open = gate.shownIntensity(partialTick);
		state.seconds = ProtostarConfig.get().animations() ? (float) ((gate.getLevel().getGameTime() + partialTick) % 72_000) / 20 : 0;
		state.window = ClientGates.of(gate.getBlockPos());
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.open < 0.02F) {
			return;
		}
		Vec3 middle = state.middle.subtract(camera.pos);
		// It opens like a bubble: too big at first.
		float grown = state.open * (1 + 0.18F * Mth.sin(state.open * Mth.PI));
		float radius = (float) GateCoreBlockEntity.RADIUS * grown;
		if (!camera.cullFrustum.isVisible(new AABB(state.middle, state.middle).inflate(REACH * radius))) {
			return;
		}
		collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> threads(matrix, buffer, state, middle, radius));
		ClientGates.Window window = state.window;
		boolean lens = !StarRenderer.simplified() && LensPass.ready() && LensPass.add(new LensPass.Lens(LensPass.GATE, middle, REACH * radius, numbers -> {
			int sky = window == null ? 0 : window.sky();
			int fog = window == null ? 0 : window.fog();
			numbers.putVec4((float) middle.x, (float) middle.y, (float) middle.z, radius).putVec4(0, 1, 0, state.seconds).putVec4(state.open, window == null ? 0 : 1, HoleLook.comfort(), 0)
					.putVec4(0, 0, Math.min(1, state.open * 3), 0).putVec4(0, 0, 0, 0)
					.putVec4(ARGB.redFloat(sky), ARGB.greenFloat(sky), ARGB.blueFloat(sky), 1).putVec4(ARGB.redFloat(fog), ARGB.greenFloat(fog), ARGB.blueFloat(fog), 1);
		}, window == null ? null : window.view()));
		if (!lens) {
			collector.submitCustomGeometry(new PoseStack(), StarPipelines.SIMPLE_SURFACE, (matrix, buffer) -> ball(matrix, buffer, window, middle, radius));
			collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> StellarLight.glow(matrix, buffer, middle, radius * 1.7, VIOLET, 0.5F));
		}
	}

	/** From the tip of each claw to the ball, with a light that goes down. */
	private static void threads(PoseStack.Pose pose, VertexConsumer buffer, State state, Vec3 middle, float radius) {
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? -1 : 1;
			double z = (corner & 2) == 0 ? -1 : 1;
			Vec3 tip = middle.add(x * 1.42, 1.25, z * 1.42);
			Vec3 end = middle.add(new Vec3(x, 0.7, z).normalize().scale(radius));
			StellarLight.tail(pose, buffer, TAIL, step -> end.lerp(tip, step / (TAIL - 1.0)).add(0, 0.05 * Mth.sin(state.seconds * 5 + step), 0), 0.09, VIOLET, 0.75F * state.open);
			StellarLight.glow(pose, buffer, tip, 0.35, VIOLET, 0.6F * state.open);
		}
	}

	/** The same picture without any shader of ours: each tile takes the colour of what is on the other side of it. */
	private static void ball(PoseStack.Pose pose, VertexConsumer buffer, ClientGates.@Nullable Window window, Vec3 middle, float radius) {
		float[] corners = StarMesh.ball(12);
		for (int tile = 0; tile < corners.length; tile += 12) {
			Vec3 out = new Vec3(corners[tile] + corners[tile + 6], corners[tile + 1] + corners[tile + 7], corners[tile + 2] + corners[tile + 8]).normalize();
			Vec3 way = middle.add(out.scale(radius)).normalize();
			float rim = (float) Math.clamp(1 + out.dot(way), 0, 1);
			Vec3 seen = way.add(out.scale(1.6 * rim * rim)).normalize();
			int color = ARGB.linearLerp(0.6F * rim * rim * rim, window == null ? UNKNOWN : window.at(seen), VIOLET);
			for (int corner = 0; corner < 4; corner++) {
				int at = tile + corner * 3;
				buffer.addVertex(pose, (float) middle.x + corners[at] * radius, (float) middle.y + corners[at + 1] * radius, (float) middle.z + corners[at + 2] * radius).setColor(ARGB.opaque(color));
			}
		}
	}
}
