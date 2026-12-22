package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Everything that lives in a chamber: the plasma, the ore it carries, and the glow of the parts around it. */
public final class PlasmaChamberRenderer implements BlockEntityRenderer<PlasmaChamberBlockEntity, PlasmaChamberRenderer.State> {
	private static final int MAGNETISM = 0x9D86FF;
	/** From this heat on, 9,000 K, the water of the jackets boils. */
	private static final float BOILING = 0.744F;
	/** The light of a window fades towards its sides: it is drawn in slices. */
	private static final int SLICES = 6;
	private final ItemModelResolver itemModels;

	public static final class State extends BlockEntityRenderState {
		private PlasmaShape.Look look = new PlasmaShape.Look(0, 0, 0, false);
		private boolean whole;
		private boolean animated;
		/** How many of the eight coils are lit. The last one may be on its way. */
		private float coils;
		private float burst;
		/** Seen from the middle of the core. */
		private Vec3 camera = Vec3.ZERO;
		private final List<BlockPos> radiators = new ArrayList<>();
		private final List<BlockPos> thermopiles = new ArrayList<>();
		private final List<ItemStackRenderState> items = new ArrayList<>();
	}

	public PlasmaChamberRenderer(BlockEntityRendererProvider.Context context) {
		itemModels = context.itemModelResolver();
	}

	/** The ring is wider than the block it belongs to. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}

	/** Nothing else asks: a chamber behind the back of the player would cost as much as one in front. */
	@Override
	public boolean shouldRender(PlasmaChamberBlockEntity chamber, Vec3 camera) {
		if (!BlockEntityRenderer.super.shouldRender(chamber, camera)) {
			return false;
		}
		// With the light of the windows. The wave and the column of an accident go further.
		AABB box = new AABB(chamber.getBlockPos()).inflate(4, 2, 4);
		if (PlasmaEffects.burst(chamber, 0) >= 0) {
			box = box.inflate(5, 9, 5);
		}
		return Minecraft.getInstance().gameRenderer.mainCamera().getCullFrustum().isVisible(box);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(PlasmaChamberBlockEntity chamber, State state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(chamber, state, partialTick, camera, breaking);
		Level level = chamber.getLevel();
		state.animated = ProtostarConfig.get().animations();
		float time = state.animated ? level.getGameTime() % 72_000 + partialTick : 0;
		float heat = chamber.shownIntensity(partialTick);
		float strain = Math.clamp(chamber.shownDetail(partialTick) / 4, 0F, 1F);
		boolean near = camera.closerThan(Vec3.atCenterOf(chamber.getBlockPos()), 28);
		state.whole = chamber.isWhole();
		state.camera = camera.subtract(Vec3.atCenterOf(chamber.getBlockPos()));
		// Without its walls the plasma goes out: it shrinks with its heat.
		state.look = new PlasmaShape.Look(time, heat, strain, state.animated && near);
		state.coils = state.whole ? Math.clamp(heat * 40, 0F, 8F) : 0;
		state.burst = PlasmaEffects.burst(chamber, partialTick);
		state.radiators.clear();
		state.thermopiles.clear();
		if (heat > 0.05F) {
			for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
				if (cell.part() == ChamberBlueprint.SOCKET) {
					BlockState socket = level.getBlockState(chamber.getBlockPos().offset(cell.offset()));
					if (socket.is(ModBlocks.RADIATOR)) {
						state.radiators.add(cell.offset());
					} else if (socket.is(ModBlocks.THERMOPILE)) {
						state.thermopiles.add(cell.offset());
					}
				}
			}
		}
		state.items.clear();
		int seed = (int) chamber.getBlockPos().asLong();
		for (ItemStack stack : chamber.visual().items()) {
			ItemStackRenderState item = new ItemStackRenderState();
			itemModels.updateForTopItem(item, stack, ItemDisplayContext.FIXED, level, null, seed++);
			state.items.add(item);
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		heart(state, pose, collector);
		if (state.burst >= 0) {
			pose.pushPose();
			pose.translate(0.5F, 0.5F, 0.5F);
			collector.submitCustomGeometry(pose, Shapes3D.light(), (matrix, buffer) -> wave(matrix, buffer, state.burst));
			pose.popPose();
		}
		coils(state, pose, collector);
		crown(state, pose, collector);
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		if (state.look.visible()) {
			plasma(state, pose, collector);
		}
		ores(state, pose, collector);
		pose.popPose();
	}

	// ---- The plasma

	/**
	 * Writes the quads so that they all face the camera: the game darkens the back of what it draws, and light has no
	 * dark side.
	 */
	private static PlasmaShape.Sink into(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, Vec3 camera) {
		float[] corners = new float[20];
		int[] colors = new int[4];
		int[] count = {0};
		float eyeX = (float) camera.x;
		float eyeY = (float) camera.y;
		float eyeZ = (float) camera.z;
		return (x, y, z, u, v, color) -> {
			int at = count[0] * 5;
			corners[at] = x;
			corners[at + 1] = y;
			corners[at + 2] = z;
			corners[at + 3] = sprite.getU(u / 16);
			corners[at + 4] = sprite.getV(v / 16);
			colors[count[0]++] = color;
			if (count[0] < 4) {
				return;
			}
			count[0] = 0;
			boolean front = facing(corners, eyeX, eyeY, eyeZ);
			for (int step = 0; step < 4; step++) {
				int corner = front ? step : 3 - step;
				at = corner * 5;
				buffer.addVertex(pose, corners[at], corners[at + 1], corners[at + 2]).setColor(colors[corner]).setUv(corners[at + 3], corners[at + 4])
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
			}
		};
	}

	/** Whether the corners turn against the clock, seen from the camera. */
	private static boolean facing(float[] corners, float x, float y, float z) {
		float ax = corners[10] - corners[0];
		float ay = corners[11] - corners[1];
		float az = corners[12] - corners[2];
		float bx = corners[15] - corners[5];
		float by = corners[16] - corners[6];
		float bz = corners[17] - corners[7];
		return (ay * bz - az * by) * (x - corners[0]) + (az * bx - ax * bz) * (y - corners[1]) + (ax * by - ay * bx) * (z - corners[2]) > 0;
	}

	private static void plasma(State state, PoseStack pose, SubmitNodeCollector collector) {
		PlasmaShape.Look look = state.look;
		TextureAtlasSprite plasma = Shapes3D.sprite("plasma");
		TextureAtlasSprite veil = Shapes3D.sprite("plasma_veil");
		TextureAtlasSprite line = Shapes3D.sprite("magnet_beam");
		collector.submitCustomGeometry(pose, Shapes3D.cutout(), (matrix, buffer) -> PlasmaShape.thread(look, into(matrix, buffer, plasma, state.camera)));
		collector.submitCustomGeometry(pose, Shapes3D.glow(), (matrix, buffer) -> {
			PlasmaShape.body(look, into(matrix, buffer, plasma, state.camera));
			PlasmaShape.veil(look, into(matrix, buffer, veil, state.camera));
			PlasmaShape.filaments(look, into(matrix, buffer, line, state.camera));
			if (look.strain() > 0.45F && look.fine()) {
				for (int arc = 0; arc < 4; arc++) {
					PlasmaShape.arc(look, into(matrix, buffer, line, state.camera), arc, arc * 1.7F + (int) (look.time() / 6 + arc) * 2.4F, arc % 2 == 0);
				}
			}
		});
		if (state.whole) {
			collector.submitCustomGeometry(pose, Shapes3D.light(), (matrix, buffer) -> glare(matrix, buffer, look));
		}
	}

	/** The light that falls out of the four windows. */
	private static void glare(PoseStack.Pose pose, VertexConsumer buffer, PlasmaShape.Look look) {
		float breath = 0.9F + 0.1F * Mth.sin(look.time() * 0.13F);
		float alpha = Math.clamp(0.26F * look.heat() * breath, 0F, 0.3F);
		int color = HeatColor.of(look.heat() - 0.05F);
		for (int side = 0; side < 4; side++) {
			float sin = Mth.sin(side * Mth.HALF_PI);
			float cos = Mth.cos(side * Mth.HALF_PI);
			for (int half = -1; half <= 1; half += 2) {
				for (int slice = 0; slice < SLICES; slice++) {
					float from = 2F * slice / SLICES - 1;
					float to = 2F * (slice + 1) / SLICES - 1;
					int gone = ARGB.color(0, color);
					Shapes3D.lightQuad(pose, buffer, beside(sin, cos, 1.45F * from, 0.36F * half, -2.01F), ARGB.color(alpha * (1 - from * from), color),
							beside(sin, cos, 1.45F * to, 0.36F * half, -2.01F), ARGB.color(alpha * (1 - to * to), color),
							beside(sin, cos, 2.2F * to, 1.05F * half, -3.7F), gone, beside(sin, cos, 2.2F * from, 1.05F * half, -3.7F), gone);
				}
			}
		}
	}

	private static Vec3 beside(float sin, float cos, float x, float y, float z) {
		return new Vec3(x * cos - z * sin, y, x * sin + z * cos);
	}

	/** The ring of the shock wave, from white to dark red as it cools, and the column of light that carries the panes away. */
	private static void wave(PoseStack.Pose pose, VertexConsumer buffer, float age) {
		float radius = 1.5F + 7 * (1 - (1 - age) * (1 - age));
		int color = ARGB.color(0.75F * (1 - age), HeatColor.of(1 - 0.7F * age));
		int gone = ARGB.color(0, color);
		int steps = 40;
		for (int step = 0; step < steps; step++) {
			float from = Mth.TWO_PI * step / steps;
			float to = Mth.TWO_PI * (step + 1) / steps;
			for (float inner : new float[] {radius - 1.1F, radius + 0.35F}) {
				Shapes3D.lightQuad(pose, buffer, around(from, radius), color, around(to, radius), color, around(to, inner), gone, around(from, inner), gone);
			}
		}
		column(pose, buffer, age);
	}

	private static void column(PoseStack.Pose pose, VertexConsumer buffer, float age) {
		float top = 0.5F + 9 * Math.min(1, age * 4);
		int gone = ARGB.color(0, HeatColor.of(0.75F - 0.4F * age));
		// A white core inside a wider golden light, each made of three crossed bands that fade towards their sides and their top.
		for (int layer = 0; layer < 2; layer++) {
			float half = (layer == 0 ? 0.4F : 1.25F) * (1 - age);
			int color = ARGB.color((layer == 0 ? 0.8F : 0.4F) * (1 - age), HeatColor.of((layer == 0 ? 1 : 0.8F) - 0.45F * age));
			for (int band = 0; band < 3; band++) {
				float angle = band * Mth.PI / 3;
				Vec3 side = around(angle, half);
				for (int way = -1; way <= 1; way += 2) {
					Vec3 edge = side.scale(way);
					Shapes3D.lightQuad(pose, buffer, new Vec3(0, 0.5, 0), color, edge.add(0, 0.5, 0), gone, edge.scale(1.6).add(0, top, 0), gone, new Vec3(0, top, 0), gone);
				}
			}
		}
	}

	private static Vec3 around(float angle, float radius) {
		return new Vec3(Mth.cos(angle) * radius, 0, Mth.sin(angle) * radius);
	}

	/** The four ores roll around the ring, and shiver as they melt. */
	private static void ores(State state, PoseStack pose, SubmitNodeCollector collector) {
		PlasmaShape.Look look = state.look;
		boolean floating = look.heat() > 0.2F && state.whole;
		int light = floating ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
		for (int lane = 0; lane < state.items.size(); lane++) {
			if (state.items.get(lane).isEmpty()) {
				continue;
			}
			float angle = lane * Mth.HALF_PI + (floating ? look.time() * 0.035F : 0.4F);
			float side = floating ? look.time() * 0.11F + lane * 1.9F : 0;
			float out = PlasmaShape.RADIUS + (floating ? 0.36F * Mth.cos(side) : 0);
			pose.pushPose();
			// Cold, they wait on the magnets.
			pose.translate(Mth.cos(angle) * out, floating ? 0.33F * Mth.sin(side) : -0.42F, Mth.sin(angle) * out);
			pose.rotateDegrees(Axis.YP, floating ? look.time() * 5 + lane * 40 : lane * 90);
			if (!floating) {
				pose.rotateDegrees(Axis.XP, 90);
			}
			float size = 0.3F * (floating ? 1 + 0.06F * Mth.sin(look.time() * 1.7F + lane) : 1);
			pose.scale(size, size, size);
			state.items.get(lane).submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	// ---- The parts

	/** The crystal in the middle of the column: violet when cold, then white-hot. */
	private static void heart(State state, PoseStack pose, SubmitNodeCollector collector) {
		TextureAtlasSprite crystal = Shapes3D.sprite("plasma_heart");
		TextureAtlasSprite fire = Shapes3D.sprite("plasma");
		float heat = state.look.heat();
		float half = 1.7F + 0.08F * Mth.sin(state.look.time() * 0.1F);
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.rotateDegrees(Axis.YP, state.look.time() * (1.5F + 7 * heat) % 360);
		pose.rotateDegrees(Axis.ZP, 45);
		pose.rotateDegrees(Axis.XP, 35.26F);
		pose.translate(-0.5F, -0.5F, -0.5F);
		collector.submitCustomGeometry(pose, Shapes3D.glow(), (matrix, buffer) -> {
			MachineRenderer.glowingBox(matrix, buffer, crystal, 8 - half, 8 - half, 8 - half, 8 + half, 8 + half, 8 + half, -1);
			if (heat > 0.05F) {
				float shell = half + 0.05F;
				MachineRenderer.glowingBox(matrix, buffer, fire, 8 - shell, 8 - shell, 8 - shell, 8 + shell, 8 + shell, 8 + shell, ARGB.color(Math.clamp(heat * 1.4F, 0F, 1F), HeatColor.of(heat + 0.1F)));
			}
		});
		pose.popPose();
	}

	/** The magnets light up one after the other, then redden under the plasma. */
	private static void coils(State state, PoseStack pose, SubmitNodeCollector collector) {
		if (state.coils <= 0) {
			return;
		}
		TextureAtlasSprite winding = Shapes3D.sprite("coil");
		TextureAtlasSprite light = Shapes3D.sprite("magnet_light");
		float heat = state.look.heat();
		int index = 0;
		// Around the core, in the order of the clock.
		for (int[] place : new int[][] {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}}) {
			float lit = Math.clamp(state.coils - index++, 0F, 1F);
			if (lit <= 0) {
				return;
			}
			int warm = ARGB.color(lit * Math.clamp(0.25F + heat, 0F, 0.95F), ARGB.linearLerp(Math.clamp(heat * 2.2F, 0F, 1F), 0xFF000000 | MAGNETISM, HeatColor.of(heat * 0.62F)));
			pose.pushPose();
			pose.translate(place[0], -1, place[1]);
			collector.submitCustomGeometry(pose, Shapes3D.glow(), (matrix, buffer) -> {
				MachineRenderer.glowingBox(matrix, buffer, winding, 2.95F, 13, 2.95F, 13.05F, 15.55F, 5.55F, warm);
				MachineRenderer.glowingBox(matrix, buffer, winding, 2.95F, 13, 10.45F, 13.05F, 15.55F, 13.05F, warm);
				MachineRenderer.glowingBox(matrix, buffer, winding, 2.95F, 13, 5.55F, 5.55F, 15.55F, 10.45F, warm);
				MachineRenderer.glowingBox(matrix, buffer, winding, 10.45F, 13, 5.55F, 13.05F, 15.55F, 10.45F, warm);
				MachineRenderer.glowingBox(matrix, buffer, light, 6.4F, 13, 6.4F, 9.6F, 14.35F, 9.6F, ARGB.color(lit, 0xFFFFFF));
			});
			pose.popPose();
		}
	}

	/** Copper that reddens in the radiators, and current that runs on the thermopiles. */
	private static void crown(State state, PoseStack pose, SubmitNodeCollector collector) {
		float heat = state.look.heat();
		TextureAtlasSprite copper = Shapes3D.sprite("coil");
		TextureAtlasSprite current = Shapes3D.sprite("thermopile_glow");
		int red = ARGB.color(Math.clamp(heat * 1.15F, 0F, 0.95F), HeatColor.of(heat * 0.62F));
		for (BlockPos place : state.radiators) {
			part(pose, collector, place, (matrix, buffer) -> MachineRenderer.glowingBox(matrix, buffer, copper, 4.95F, 0.6F, 4.95F, 11.05F, 14.4F, 11.05F, red));
		}
		float pulse = 0.75F + 0.25F * Mth.sin(state.look.time() * 0.3F);
		int hot = ARGB.color(Math.clamp(heat * 0.8F, 0F, 0.8F), HeatColor.of(heat * 0.55F));
		int bright = ARGB.color(Math.clamp(heat * 1.3F * pulse, 0F, 1F), 0xC4F7FF);
		for (BlockPos place : state.thermopiles) {
			part(pose, collector, place, (matrix, buffer) -> {
				MachineRenderer.glowingBox(matrix, buffer, copper, 0.45F, 0.05F, 0.45F, 15.55F, 2.05F, 15.55F, hot);
				MachineRenderer.glowingBox(matrix, buffer, current, 0.95F, 9.95F, 0.95F, 15.05F, 11, 15.05F, bright);
			});
		}
	}

	private static void part(PoseStack pose, SubmitNodeCollector collector, BlockPos place, SubmitNodeCollector.CustomGeometryRenderer geometry) {
		pose.pushPose();
		pose.translate(place.getX(), place.getY(), place.getZ());
		collector.submitCustomGeometry(pose, Shapes3D.glow(), geometry);
		pose.popPose();
	}

	static boolean boils(float heat) {
		return heat > BOILING;
	}
}
