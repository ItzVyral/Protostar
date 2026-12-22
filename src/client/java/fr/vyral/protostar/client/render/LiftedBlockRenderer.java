package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** A block hanging in the air: it leans back when it is carried around, and turns smoothly. */
public final class LiftedBlockRenderer extends EntityRenderer<LiftedBlockEntity, LiftedBlockRenderer.State> {
	private static final BlockDisplayContext CONTEXT = BlockDisplayContext.create();
	private static final float LEAN = 38;
	private final BlockModelResolver models;

	public static final class State extends EntityRenderState {
		private final BlockModelRenderState model = new BlockModelRenderState();
		private float turn;
		private Vec3 lean = Vec3.ZERO;
	}

	public LiftedBlockRenderer(EntityRendererProvider.Context context) {
		super(context);
		models = context.getBlockModelResolver();
		shadowRadius = 0.5F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(LiftedBlockEntity block, State state, float partialTick) {
		super.extractRenderState(block, state, partialTick);
		models.update(state.model, block.state(), CONTEXT);
		boolean animated = ProtostarConfig.get().animations();
		state.turn = animated ? block.turnLeft(partialTick) : 0;
		state.lean = animated ? block.lean(partialTick) : Vec3.ZERO;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, 0.5F, 0);
		pose.rotateDegrees(Axis.XP, (float) Math.clamp(state.lean.z * -LEAN, -28, 28));
		pose.rotateDegrees(Axis.ZP, (float) Math.clamp(state.lean.x * LEAN, -28, 28));
		// The state has already turned: come from where it was.
		pose.rotateDegrees(Axis.YP, state.turn * 90);
		pose.translate(-0.5F, -0.5F, -0.5F);
		state.model.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
