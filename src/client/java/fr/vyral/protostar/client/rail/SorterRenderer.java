package fr.vyral.protostar.client.rail;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.rail.SorterBlockEntity;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Two rings turning around the way of the items, and above them the example the sorter is looking for. */
public final class SorterRenderer implements BlockEntityRenderer<SorterBlockEntity, SorterRenderer.State> {
	/** How long each example is shown, in ticks. */
	private static final int TURN = 50;
	private final ItemModelResolver itemModels;

	public static final class State extends BlockEntityRenderState {
		private final ItemStackRenderState example = new ItemStackRenderState();
		private float time;
	}

	public SorterRenderer(BlockEntityRendererProvider.Context context) {
		itemModels = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SorterBlockEntity sorter, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(sorter, state, partialTick, camera, breaking);
		state.time = ProtostarConfig.get().animations() ? sorter.getLevel().getGameTime() % 72000 + partialTick : 0;
		List<ItemStack> examples = sorter.samples().stream().filter(stack -> !stack.isEmpty()).toList();
		// It floats above the sorter: a rail or a chest in that place would hide half of it.
		boolean hidden = examples.isEmpty() || !sorter.getLevel().getBlockState(sorter.getBlockPos().above()).isAir();
		ItemStack shown = hidden ? ItemStack.EMPTY : examples.get((int) (state.time / TURN) % examples.size());
		itemModels.updateForTopItem(state.example, shown, ItemDisplayContext.GROUND, sorter.getLevel(), null, 0);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		TextureAtlasSprite light = Shapes3D.sprite("magnet_light");
		TextureAtlasSprite crystal = Shapes3D.sprite("resonance_crystal");
		for (int ring = 0; ring < 2; ring++) {
			float half = ring == 0 ? 3.9F : 3.1F;
			pose.pushPose();
			pose.translate(0.5F, 0.5F, 0.5F);
			pose.rotateDegrees(ring == 0 ? Axis.YP : Axis.XP, state.time * (ring == 0 ? 2.2F : -1.7F));
			pose.rotateDegrees(Axis.ZP, 45);
			pose.translate(-0.5F, -0.5F, -0.5F);
			collector.submitCustomGeometry(pose, Shapes3D.glow(), (matrix, buffer) -> ring(matrix, buffer, light, half));
			collector.submitCustomGeometry(pose, Shapes3D.cutout(), (matrix, buffer) -> shards(matrix, buffer, crystal, half));
			pose.popPose();
		}
		if (!state.example.isEmpty()) {
			pose.pushPose();
			pose.translate(0.5F, 1.12F + 0.03F * Mth.sin(state.time * 0.08F), 0.5F);
			pose.rotateDegrees(Axis.YP, state.time * 2 % 360);
			pose.scale(0.75F, 0.75F, 0.75F);
			state.example.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite light, float half) {
		float low = 8 - half;
		float high = 8 + half;
		Shapes3D.glowingBox(pose, buffer, light, low, high - 0.8F, 7.6F, high, high, 8.4F, -1);
		Shapes3D.glowingBox(pose, buffer, light, low, low, 7.6F, high, low + 0.8F, 8.4F, -1);
		Shapes3D.glowingBox(pose, buffer, light, low, low + 0.8F, 7.6F, low + 0.8F, high - 0.8F, 8.4F, -1);
		Shapes3D.glowingBox(pose, buffer, light, high - 0.8F, low + 0.8F, 7.6F, high, high - 0.8F, 8.4F, -1);
	}

	/** A crystal at each corner of the ring. */
	private static void shards(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite crystal, float half) {
		for (int corner = 0; corner < 4; corner++) {
			float x = (corner & 1) == 0 ? 8 - half : 8 + half - 0.8F;
			float y = (corner & 2) == 0 ? 8 - half : 8 + half - 0.8F;
			Shapes3D.box(pose, buffer, crystal, x - 0.5F, y - 0.5F, 7.1F, x + 1.3F, y + 1.3F, 8.9F, LightCoordsUtil.FULL_BRIGHT, -1);
		}
	}
}
