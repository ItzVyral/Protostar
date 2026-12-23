package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.recipe.ForgingRecipe;
import java.util.ArrayList;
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
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The pieces over the claws of a forge, that already turn like small planets, then the same ones around the real star. */
public final class StarForgeRenderer implements BlockEntityRenderer<StarForgeBlockEntity, StarForgeRenderer.State> {
	private static final int TAIL = 18;
	private final ItemModelResolver models;

	public static final class State extends BlockEntityRenderState {
		private final List<ItemStackRenderState> pieces = new ArrayList<>();
		private @Nullable ItemStackRenderState result;
		private float time;
		private double now;
		private @Nullable ForgeFlight flight;
		private Vec3 origin = Vec3.ZERO;
	}

	public StarForgeRenderer(BlockEntityRendererProvider.Context context) {
		models = context.itemModelResolver();
	}

	/** What it throws goes much further than the block. Whether it is in sight is checked below. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 128;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(StarForgeBlockEntity forge, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(forge, state, partialTick, camera, breaking);
		state.origin = Vec3.atLowerCornerOf(forge.getBlockPos());
		state.now = forge.getLevel().getGameTime() + partialTick;
		state.time = ProtostarConfig.get().animations() ? (float) (state.now % 24_000) : 0;
		state.flight = ForgeFlight.of(forge.getBlockPos(), forge.flight());
		state.pieces.clear();
		state.result = null;
		List<ItemStack> items = forge.visual().items();
		int seed = (int) forge.getBlockPos().asLong();
		for (int index = 0; index < items.size(); index++) {
			if (items.get(index).isEmpty()) {
				continue;
			}
			ItemStackRenderState item = new ItemStackRenderState();
			models.updateForTopItem(item, items.get(index), ItemDisplayContext.FIXED, forge.getLevel(), null, seed + index);
			if (index < ForgingRecipe.SLOTS) {
				state.pieces.add(item);
			} else {
				state.result = item;
			}
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.result != null) {
			item(state.result, pose, collector, 0.5, 0.72 + 0.03 * Mth.sin(state.time * 0.08F), 0.5, state.time * 1.5F, 0.42F, state.lightCoords);
		}
		if (state.flight == null) {
			cluster(state, pose, collector, new Vec3(0.5, 1.12, 0.5), 0.26, 1.2F, 0.36F, state.lightCoords);
			return;
		}
		Vec3 place = state.flight.place(state.now);
		Vec3 seen = place.subtract(camera.pos);
		// Seen from the ground, they are far away: they grow a little, so that one can still tell what flies.
		double far = 1 + Math.max(0, seen.length() - 16) / 40;
		if (!camera.cullFrustum.isVisible(new AABB(place, state.flight.place(state.now - TAIL * 1.2)).inflate(4 * far))) {
			return;
		}
		float heat = state.flight.heat(state.now);
		boolean ready = heat >= 1;
		// Dull red at first, then white. Ready, it beats like a small sun.
		int color = ready ? ARGB.linearLerp(0.5F + 0.5F * Mth.sin(state.time * 0.5F), 0xFFFFC65A, 0xFFFFF7DC) : HeatColor.of(0.3F + 0.55F * heat);
		Vec3 local = place.subtract(state.origin);
		cluster(state, pose, collector, local, 0.87 * far, 9, (float) (0.87 * far), LightCoordsUtil.FULL_BRIGHT);
		collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> {
			StellarLight.glow(matrix, buffer, seen, (ready ? 2.4 : 1.7) * far, color, state.flight.falling() ? 0.95F : 0.55F + 0.3F * heat);
			StellarLight.tail(matrix, buffer, TAIL, step -> state.flight.place(state.now - step * 1.2).subtract(camera.pos), (state.flight.falling() ? 0.95 : 0.6) * Math.sqrt(far), color, 0.85F);
		});
	}

	/** Up to four pieces that turn around each other. */
	private static void cluster(State state, PoseStack pose, SubmitNodeCollector collector, Vec3 middle, double reach, float speed, float size, int light) {
		int count = state.pieces.size();
		for (int index = 0; index < count; index++) {
			double angle = Mth.TWO_PI * index / count + state.time * speed * Mth.DEG_TO_RAD;
			double away = count == 1 ? 0 : reach;
			item(state.pieces.get(index), pose, collector, middle.x + Math.cos(angle) * away, middle.y + 0.035 * Mth.sin(state.time * 0.1F + index * 2), middle.z + Math.sin(angle) * away,
					(float) (90 - Math.toDegrees(angle)), size, light);
		}
	}

	private static void item(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector collector, double x, double y, double z, float turn, float size, int light) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.rotateDegrees(Axis.YP, turn);
		pose.scale(size, size, size);
		item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
		pose.popPose();
	}
}
