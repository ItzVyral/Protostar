package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.gadget.SuitClient;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.StarDropEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A knot of living fire: two cubes that turn inside each other, a glow, and a tail that says where it comes from. */
public final class StarDropRenderer extends EntityRenderer<StarDropEntity, StarDropRenderer.State> {
	private static final float MIDDLE = 0.25F;
	/** The corners of the light it sheds on the ground. */
	private static final int PUDDLE = 16;

	public static final class State extends EntityRenderState {
		private float warmth;
		private float time;
		private boolean landed;
		private final Vec3[] tail = new Vec3[StarDropEntity.TAIL + 1];
		private Vec3 place = Vec3.ZERO;
	}

	public StarDropRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(StarDropEntity drop, State state, float partialTick) {
		super.extractRenderState(drop, state, partialTick);
		state.warmth = drop.warmth(partialTick);
		state.landed = drop.onGround();
		state.time = ProtostarConfig.get().animations() ? drop.tickCount + partialTick + drop.getId() * 13 % 100 : 0;
		state.place = new Vec3(state.x, state.y, state.z);
		state.tail[0] = Vec3.ZERO;
		for (int step = 0; step < StarDropEntity.TAIL; step++) {
			Vec3 past = drop.tail()[step];
			state.tail[step + 1] = past == null ? null : past.subtract(state.place);
		}
	}

	/** Golden, orange, then a dull red. In its last seconds, it blinks. */
	static int color(float warmth, float time) {
		float heat = 0.18F + 0.5F * warmth;
		return HeatColor.of(warmth < 0.2F ? heat + 0.08F * Mth.sin(time * (1.4F - 4 * warmth)) : heat);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		TextureAtlasSprite fire = Shapes3D.sprite("star_glow");
		int color = color(state.warmth, state.time);
		int pale = ARGB.linearLerp(0.25F + 0.6F * state.warmth, color, 0xFFFFF7DC);
		float size = (0.8F + 0.2F * state.warmth) * (1 + 0.06F * Mth.sin(state.time * 0.35F));
		pose.pushPose();
		pose.translate(0, MIDDLE, 0);
		for (int layer = 0; layer < 2; layer++) {
			// A white heart, seen through a shell of thinner fire. The heart is solid: improved transparency would mix it with its shell.
			int shade = layer == 0 ? ARGB.color(150, color) : pale;
			float half = (layer == 0 ? 3 : 1.9F) * size;
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, state.time * (layer == 0 ? 5.1F : -7.7F));
			pose.rotateDegrees(Axis.XP, 35 + state.time * (layer == 0 ? 3.3F : 4.9F));
			pose.rotateDegrees(Axis.ZP, layer * 45);
			pose.translate(-0.5F, -0.5F, -0.5F);
			collector.submitCustomGeometry(pose, layer == 0 ? MachineRenderer.glow() : MachineRenderer.cutout(), (matrix, buffer) -> MachineRenderer.glowingBox(matrix, buffer, fire, 8 - half, 8 - half, 8 - half, 8 + half, 8 + half, 8 + half, shade));
			pose.popPose();
		}
		pose.popPose();
		// Its light is drawn from the camera, so that it always faces it.
		Vec3 seen = state.place.subtract(camera.pos).add(0, MIDDLE, 0);
		double far = 1 + Math.max(0, seen.length() - 12) / 30;
		// In front of the heart, which would hide it otherwise.
		Vec3 front = seen.scale(Math.max(0.1, 1 - 0.4 / Math.max(0.01, seen.length())));
		collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> {
			if (state.landed) {
				// The ground would cut a wide glow in two: most of its light lies on it instead.
				StellarLight.glow(matrix, buffer, front, 0.34 * far, pale, 0.45F + 0.4F * state.warmth);
				Vec3 ground = seen.add(0, 0.03 - MIDDLE, 0);
				StellarLight.ring(matrix, buffer, side -> ground, ARGB.color(0.5F * (0.4F + 0.6F * state.warmth), color),
						side -> ground.add(1.6 * Mth.cos(Mth.TWO_PI * side / PUDDLE), 0, 1.6 * Mth.sin(Mth.TWO_PI * side / PUDDLE)), ARGB.color(0, color), PUDDLE);
			} else {
				StellarLight.glow(matrix, buffer, front, (0.95 + 0.12 * Mth.sin(state.time * 0.23F)) * far * size, color, 0.45F + 0.4F * state.warmth);
				StellarLight.glow(matrix, buffer, front, 0.4 * far * size, pale, 0.7F * state.warmth);
			}
			StellarLight.tail(matrix, buffer, state.tail.length, step -> state.tail[step] == null ? null : state.tail[step].add(seen), 0.26 * Math.sqrt(far), color, 0.85F);
		});
		if (SuitClient.seesThroughWalls()) {
			collector.submitCustomGeometry(new PoseStack(), StellarPipelines.THROUGH_WALLS, (matrix, buffer) -> StellarLight.glow(matrix, buffer, seen, 0.32 * far, color, 0.6F));
		}
		super.submit(state, pose, collector, camera);
	}
}
