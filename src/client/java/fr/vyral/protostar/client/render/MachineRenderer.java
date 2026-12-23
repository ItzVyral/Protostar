package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws the moving parts of a machine, as if it always faced north.
 * Coordinates are in pixels and textures are projected exactly like in the block models.
 */
abstract class MachineRenderer<T extends MachineBlockEntity> implements BlockEntityRenderer<T, MachineRenderState> {
	static final int WHITE = 0xFFFFFFFF;

	private final BlockEntityRendererProvider.Context context;
	private final ItemModelResolver itemModels;

	MachineRenderer(BlockEntityRendererProvider.Context context) {
		this.context = context;
		this.itemModels = context.itemModelResolver();
	}

	final TextureAtlasSprite sprite(String name) {
		return context.sprites().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Protostar.id("block/" + name)));
	}

	static RenderType cutout() {
		return RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);
	}

	/** Ignores the light around, and lets alpha through. */
	static RenderType glow() {
		return RenderTypes.entityTranslucentEmissive(TextureAtlas.LOCATION_BLOCKS);
	}

	@Override
	public MachineRenderState createRenderState() {
		return new MachineRenderState();
	}

	@Override
	public void extractRenderState(T machine, MachineRenderState state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(machine, state, partialTick, camera, breaking);
		state.facing = machine.getBlockState().getValue(MachineBlock.FACING);
		state.signal = machine.getBlockState().getValue(MachineBlock.SIGNAL);
		state.intensity = machine.shownIntensity(partialTick);
		state.fill = machine.shownFill(partialTick);
		state.spin = ProtostarConfig.get().animations() ? machine.spin(partialTick) : 0;
		state.tanks = machine.visual().tanks();
		state.detail = machine.shownDetail(partialTick);
		state.status = machine.visual().status();
		state.items.clear();
		int seed = (int) machine.getBlockPos().asLong();
		for (ItemStack stack : machine.visual().items()) {
			ItemStackRenderState item = new ItemStackRenderState();
			itemModels.updateForTopItem(item, stack, ItemDisplayContext.FIXED, machine.getLevel(), null, seed++);
			state.items.add(item);
		}
	}

	@Override
	public final void submit(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		state.towardsCamera.set(camera.orientation).rotateLocalY((state.facing.toYRot() - 180) * Mth.DEG_TO_RAD);
		pose.pushPose();
		pose.translate(0.5F, 0, 0.5F);
		pose.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
		pose.translate(-0.5F, 0, -0.5F);
		draw(state, pose, collector);
		pose.popPose();
	}

	abstract void draw(MachineRenderState state, PoseStack pose, SubmitNodeCollector collector);

	static void item(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector collector, int light) {
		item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
	}

	/** A box in pixels, whose faces show the part of the texture found at their own position. */
	static void box(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int light, int color) {
		quad(pose, buffer, sprite, light, color, 0, 0, -1, x2, y2, z1, x1, y2, z1, x1, y1, z1, x2, y1, z1, 16 - x2, 16 - y2, 16 - x1, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 0, 1, x1, y2, z2, x2, y2, z2, x2, y1, z2, x1, y1, z2, x1, 16 - y2, x2, 16 - y1);
		quad(pose, buffer, sprite, light, color, -1, 0, 0, x1, y2, z1, x1, y2, z2, x1, y1, z2, x1, y1, z1, z1, 16 - y2, z2, 16 - y1);
		quad(pose, buffer, sprite, light, color, 1, 0, 0, x2, y2, z2, x2, y2, z1, x2, y1, z1, x2, y1, z2, 16 - z2, 16 - y2, 16 - z1, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 1, 0, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, x1, z1, x2, z2);
		quad(pose, buffer, sprite, light, color, 0, -1, 0, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, x1, 16 - z2, x2, 16 - z1);
	}

	/** A box without the faces that would stand between two joined blocks. */
	static void openBox(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int light, int color, boolean glowing, boolean[] hidden) {
		int shade = glowing ? LightCoordsUtil.FULL_BRIGHT : light;
		int side = glowing ? 0 : 1;
		if (!hidden[Direction.NORTH.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, 0, 0, -side, x2, y2, z1, x1, y2, z1, x1, y1, z1, x2, y1, z1, 16 - x2, 16 - y2, 16 - x1, 16 - y1);
		}
		if (!hidden[Direction.SOUTH.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, 0, 0, side, x1, y2, z2, x2, y2, z2, x2, y1, z2, x1, y1, z2, x1, 16 - y2, x2, 16 - y1);
		}
		if (!hidden[Direction.WEST.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, -side, 0, 0, x1, y2, z1, x1, y2, z2, x1, y1, z2, x1, y1, z1, z1, 16 - y2, z2, 16 - y1);
		}
		if (!hidden[Direction.EAST.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, side, 0, 0, x2, y2, z2, x2, y2, z1, x2, y1, z1, x2, y1, z2, 16 - z2, 16 - y2, 16 - z1, 16 - y1);
		}
		if (!hidden[Direction.UP.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, 0, side, 0, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, x1, z1, x2, z2);
		}
		if (!hidden[Direction.DOWN.ordinal()]) {
			quad(pose, buffer, sprite, shade, color, 0, -side, 0, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, x1, 16 - z2, x2, 16 - z1);
		}
	}

	/** A picture of light that always faces whoever looks, around a point in pixels. */
	static void billboard(MachineRenderState state, PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x, float y, float z, float radius, int color) {
		Vector3f right = state.towardsCamera.transform(new Vector3f(radius, 0, 0));
		Vector3f up = state.towardsCamera.transform(new Vector3f(0, radius, 0));
		quad(pose, buffer, sprite, LightCoordsUtil.FULL_BRIGHT, color, 0, 0, 0, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z,
				x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, 0, 0, 16, 16);
	}

	/** The same box made of light: all its faces are lit like the top one, because light has no dark side. */
	static void glowingBox(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int color) {
		int light = LightCoordsUtil.FULL_BRIGHT;
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x2, y2, z1, x1, y2, z1, x1, y1, z1, x2, y1, z1, 16 - x2, 16 - y2, 16 - x1, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x1, y2, z2, x2, y2, z2, x2, y1, z2, x1, y1, z2, x1, 16 - y2, x2, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x1, y2, z1, x1, y2, z2, x1, y1, z2, x1, y1, z1, z1, 16 - y2, z2, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x2, y2, z2, x2, y2, z1, x2, y1, z1, x2, y1, z2, 16 - z2, 16 - y2, 16 - z1, 16 - y1);
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, x1, z1, x2, z2);
		quad(pose, buffer, sprite, light, color, 0, 0, 0, x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, x1, 16 - z2, x2, 16 - z1);
	}

	/** Four corners, given clockwise from the top left as seen from outside, and a rectangle of the texture. */
	static void quad(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, int light, int color, float nx, float ny, float nz,
			float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
			float u1, float v1, float u2, float v2) {
		vertex(pose, buffer, sprite, light, color, nx, ny, nz, ax, ay, az, u1, v1);
		vertex(pose, buffer, sprite, light, color, nx, ny, nz, dx, dy, dz, u1, v2);
		vertex(pose, buffer, sprite, light, color, nx, ny, nz, cx, cy, cz, u2, v2);
		vertex(pose, buffer, sprite, light, color, nx, ny, nz, bx, by, bz, u2, v1);
	}

	/** Without a side of its own (0, 0, 0), it is lit from above however it is turned: a tumbling light would blink otherwise. */
	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, int light, int color, float nx, float ny, float nz, float x, float y, float z, float u, float v) {
		buffer.addVertex(pose, x / 16, y / 16, z / 16)
				.setColor(color)
				.setUv(sprite.getU(Math.clamp(u / 16, 0F, 1F)), sprite.getV(Math.clamp(v / 16, 0F, 1F)))
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light);
		if (nx == 0 && ny == 0 && nz == 0) {
			buffer.setNormal(0, 1, 0);
		} else {
			buffer.setNormal(pose, nx, ny, nz);
		}
	}
}
