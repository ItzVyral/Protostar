package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.LightBeams;
import fr.vyral.protostar.client.star.StarCues;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.star.Rhythm;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The eye of a stellar lens, turned between its star and its target, and the light that goes through it. */
public final class StarLensRenderer implements BlockEntityRenderer<StarLensBlockEntity, StarLensRenderer.State> {
	/** The middle of the eye, in pixels. */
	private static final float EYE = 10;
	private static final int FLASH = 9;

	public static final class State extends BlockEntityRenderState {
		private Vec3 eye = Vec3.ZERO;
		private @Nullable Vec3 star;
		private @Nullable Vec3 target;
		private float heat;
		private float glow;
		private float time;
		/** The flash of the beam of a pulsar as it passes, and whether the lens was ready for it. */
		private float flash;
		private boolean caught;
		private int tint;
	}

	public StarLensRenderer(BlockEntityRendererProvider.Context context) {
	}

	/** The beams go much further than the block. Whether they are in sight is checked below. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(StarLensBlockEntity lens, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(lens, state, partialTick, camera, breaking);
		state.eye = StarLensBlockEntity.eye(lens.getBlockPos());
		StarLensBlockEntity.Beams beams = lens.beams();
		ClientStar star = beams.star() == null ? null : ClientStars.at(beams.star());
		boolean shining = star != null && star.view().phase().alight() && !star.view().asleep();
		Vec3 middle = shining ? star.view().centre() : null;
		state.flash = 0;
		state.tint = shining ? star.view().tint() : StarTint.HEAT;
		if (shining && star.view().stage() == StarStage.PULSAR) {
			int period = star.view().period();
			long time = lens.getLevel().getGameTime();
			int since = Math.floorMod(-Rhythm.untilPass(time, star.view().motion().beat(), period, Rhythm.bearing(beams.star(), lens.getBlockPos())), period);
			state.flash = since < FLASH ? 1 - (since + partialTick) / (FLASH + 1) : 0;
			state.caught = lens.visual().status() == MachineStatus.PULSE_CAUGHT;
		}
		state.star = middle == null ? null : middle.add(state.eye.subtract(middle).normalize().scale(star.view().radius()));
		state.heat = shining ? star.view().heat() : 0.6F;
		BlockPos target = beams.target();
		state.target = target == null ? null : lens.getLevel().getBlockEntity(target) instanceof StarLensBlockEntity ? StarLensBlockEntity.eye(target) : Vec3.atCenterOf(target);
		state.glow = lens.shownIntensity(partialTick);
		state.time = ProtostarConfig.get().animations() ? lens.getLevel().getGameTime() % 24_000 + partialTick : 0;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		eye(state, pose, collector);
		int color = StarTint.of(state.tint, state.heat - 0.03F);
		// The light arrives thin, and leaves gathered.
		if (state.flash > 0) {
			Vec3 seen = state.eye.subtract(camera.pos);
			int light = state.caught ? 0xFFF1ECFF : StarTint.of(StarTint.PULSAR, 0.4F);
			float strength = state.flash * (state.caught ? 0.95F : 0.35F) * (StarCues.flashesAllowed() ? 1 : 0.5F);
			collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> StellarLight.glow(matrix, buffer, seen, state.caught ? 1.7 : 0.8, light, strength));
		}
		// The light of a pulsar comes in one blow: nothing links them in between.
		if (state.star != null && state.tint != StarTint.PULSAR && inSight(camera, state.star, state.eye)) {
			LightBeams.beam(collector, camera.pos, state.star, state.eye, 0.05F, color, 0.22F, state.time);
		}
		if (state.target != null && state.glow > 0.01F && inSight(camera, state.eye, state.target)) {
			LightBeams.beam(collector, camera.pos, state.eye, state.target, 0.045F + 0.03F * state.glow, color, 0.35F + 0.4F * state.glow, state.time);
		}
	}

	private static boolean inSight(CameraRenderState camera, Vec3 from, Vec3 to) {
		return camera.cullFrustum.isVisible(new AABB(from, to).inflate(0.5));
	}

	/** Looks at the star, and leans a little towards what it feeds. */
	private static void eye(State state, PoseStack pose, SubmitNodeCollector collector) {
		Vec3 look = state.star != null ? state.star.subtract(state.eye).normalize() : new Vec3(0, 0.6, 0.8);
		if (state.target != null) {
			look = look.add(state.target.subtract(state.eye).normalize().scale(0.35)).normalize();
		}
		float yaw = (float) Mth.atan2(look.x, look.z) * Mth.RAD_TO_DEG;
		float pitch = (float) Math.asin(Math.clamp(look.y, -1, 1)) * Mth.RAD_TO_DEG;
		TextureAtlasSprite brass = Shapes3D.sprite("brass");
		TextureAtlasSprite glass = Shapes3D.sprite("star_eye");
		TextureAtlasSprite winding = Shapes3D.sprite("core_winding");
		int light = state.lightCoords;
		pose.pushPose();
		pose.translate(0.5F, EYE / 16, 0.5F);
		pose.rotateDegrees(Axis.YP, yaw);
		pose.rotateDegrees(Axis.XP, -pitch);
		pose.translate(-0.5F, -0.5F, -0.5F);
		collector.submitCustomGeometry(pose, Shapes3D.cutout(), (matrix, buffer) -> {
			// A frame of eight sides, thick behind and thin in front.
			for (int side = 0; side < 4; side++) {
				PoseStack.Pose turned = matrix.copy();
				turned.translate(0.5F, 0.5F, 0.5F);
				turned.rotate(Axis.ZP.rotationDegrees(side * 90));
				turned.translate(-0.5F, -0.5F, -0.5F);
				Shapes3D.box(turned, buffer, brass, 5.5F, 13, 6.5F, 10.5F, 14.25F, 9.5F, light, -1);
				turned.translate(0.5F, 0.5F, 0.5F);
				turned.rotate(Axis.ZP.rotationDegrees(45));
				turned.translate(-0.5F, -0.5F, -0.5F);
				Shapes3D.box(turned, buffer, brass, 5.5F, 12.9F, 6.75F, 10.5F, 14.1F, 9.25F, light, -1);
			}
			Shapes3D.box(matrix, buffer, winding, 5.5F, 5.5F, 5, 10.5F, 10.5F, 6.75F, light, -1);
		});
		int tint = ARGB.linearLerp(Math.clamp(state.glow, 0F, 1F), 0xFFC9D3E0, StarTint.of(state.tint, state.heat + 0.15F));
		int shine = state.glow > 0.02F ? LightCoordsUtil.FULL_BRIGHT : light;
		collector.submitCustomGeometry(pose, Shapes3D.cutout(), (matrix, buffer) -> Shapes3D.box(matrix, buffer, glass, 3.5F, 3.5F, 7, 12.5F, 12.5F, 8.75F, shine, tint));
		pose.popPose();
	}
}
