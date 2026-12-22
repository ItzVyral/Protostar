package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.gadget.JetpackClient;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.JetpackState;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Two hydrogen bottles with a gauge, a brass yoke, two nozzles with their flames, and a harness, following the player's back. */
public final class JetpackRenderer implements ArmorRenderer {
	/** Height of the neck and depth of the back, in the coordinates used below. The chest is 4 pixels in front of the back. */
	private static final float NECK = 13;
	private static final float BACK = 4.5F;
	private static final int STRAP = 0xFF8792A8;
	private static final int NOZZLE = 0xFF9AA6BC;
	private static final int FLAME = 0x4DE1FF;
	private static final int FLAME_CORE = 0xFFC4F7FF;

	private final TextureAtlasSprite bottle;
	private final TextureAtlasSprite steel;
	private final TextureAtlasSprite brass;
	private final TextureAtlasSprite swirl;

	public JetpackRenderer(EntityRendererProvider.Context context) {
		bottle = sprite(context, "jetpack_bottle");
		steel = sprite(context, "steel");
		brass = sprite(context, "brass");
		swirl = sprite(context, "gas");
	}

	private static TextureAtlasSprite sprite(EntityRendererProvider.Context context, String name) {
		return context.getSprites().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Protostar.id("block/" + name)));
	}

	@Override
	public void render(PoseStack pose, SubmitNodeCollector collector, ItemStack stack, HumanoidRenderState state, EquipmentSlot slot, int light, HumanoidModel<HumanoidRenderState> body) {
		JetpackState jetpack = JetpackItem.state(stack);
		float flames = flames(state, jetpack);
		float time = ProtostarConfig.get().animations() ? state.ageInTicks : 0;
		pose.pushPose();
		body.body.translateAndRotate(pose);
		// Models of living beings point down and backwards: turn them so that coordinates read like those of a block.
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-0.5F, -NECK / 16, -(BACK + 2) / 16);
		collector.submitCustomGeometry(pose, MachineRenderer.cutout(), (matrix, buffer) -> harness(matrix, buffer, light));
		for (float shift : new float[] {-0.9F, 3.9F}) {
			pose.pushPose();
			pose.translate(shift / 16, 0, 0);
			collector.submitCustomGeometry(pose, MachineRenderer.cutout(), (matrix, buffer) -> bottle(matrix, buffer, light));
			collector.submitCustomGeometry(pose, MachineRenderer.glow(), (matrix, buffer) -> {
				float level = 5 * jetpack.ratio();
				if (level > 0.05F) {
					MachineRenderer.glowingBox(matrix, buffer, swirl, 6, 5, 0.9F, 7, 5 + level, 1.1F, FluidColors.HYDROGEN);
				}
				if (flames > 0) {
					flame(matrix, buffer, flames * (1 + 0.14F * Mth.sin(time * 2.3F + shift)));
				}
			});
			pose.popPose();
		}
		pose.popPose();
	}

	/** Only a player flies: a jetpack on an armour stand stays cold. */
	private static float flames(HumanoidRenderState state, JetpackState jetpack) {
		var level = Minecraft.getInstance().level;
		return level != null && state instanceof AvatarRenderState avatar && level.getEntity(avatar.id) instanceof Player player ? JetpackClient.flames(player, jetpack) : 0;
	}

	/** Two straps over the shoulders, a belt around the chest and its buckle. */
	private void harness(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		MachineRenderer.box(pose, buffer, brass, 7, 7, 2, 9, 8.6F, BACK, light, MachineRenderer.WHITE);
		for (float x : new float[] {4.6F, 10.2F}) {
			MachineRenderer.box(pose, buffer, steel, x, 11.4F, BACK - 0.4F, x + 1.2F, NECK + 0.45F, BACK + 4.55F, light, STRAP);
			MachineRenderer.box(pose, buffer, steel, x, 7.5F, BACK + 4.1F, x + 1.2F, 11.4F, BACK + 4.55F, light, STRAP);
		}
		MachineRenderer.box(pose, buffer, steel, 3.7F, 6.7F, BACK - 0.35F, 12.3F, 7.9F, BACK + 4.5F, light, STRAP);
		MachineRenderer.box(pose, buffer, brass, 7, 6.4F, BACK + 4.2F, 9, 8.2F, BACK + 4.8F, light, MachineRenderer.WHITE);
	}

	private void bottle(PoseStack.Pose pose, VertexConsumer buffer, int light) {
		rounded(pose, buffer, bottle, 5, 3, 1, 8, 11, 4.4F, light, MachineRenderer.WHITE);
		rounded(pose, buffer, brass, 5.4F, 11, 1.4F, 7.6F, 11.8F, 4, light, MachineRenderer.WHITE);
		MachineRenderer.box(pose, buffer, steel, 6, 11.8F, 2.2F, 7, 12.4F, 3.2F, light, NOZZLE);
		rounded(pose, buffer, brass, 4.85F, 3.6F, 0.85F, 8.15F, 4.5F, 4.5F, light, MachineRenderer.WHITE);
		rounded(pose, buffer, steel, 5.8F, 1.9F, 1.8F, 7.2F, 3, 3.6F, light, NOZZLE);
		rounded(pose, buffer, brass, 5.5F, 0.9F, 1.5F, 7.5F, 1.9F, 3.9F, light, NOZZLE);
	}

	/** A pale core in a longer blue flame, thinner towards the end. */
	private void flame(PoseStack.Pose pose, VertexConsumer buffer, float power) {
		tongue(pose, buffer, 0.35F, 1.9F * power, FLAME_CORE);
		tongue(pose, buffer, 0.75F, 2.4F * power, 0xB0000000 | FLAME);
		tongue(pose, buffer, 0.45F, 3.9F * power, 0x80000000 | FLAME);
	}

	private void tongue(PoseStack.Pose pose, VertexConsumer buffer, float half, float length, int color) {
		MachineRenderer.glowingBox(pose, buffer, swirl, 6.5F - half, 1 - length, 2.7F - half, 6.5F + half, 1, 2.7F + half, color);
	}

	/** Two crossed boxes: a column without sharp corners. */
	private static void rounded(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, float x1, float y1, float z1, float x2, float y2, float z2, int light, int color) {
		MachineRenderer.box(pose, buffer, sprite, x1, y1, z1 + 0.5F, x2, y2, z2 - 0.5F, light, color);
		MachineRenderer.box(pose, buffer, sprite, x1 + 0.5F, y1, z1, x2 - 0.5F, y2, z2, light, color);
	}
}
