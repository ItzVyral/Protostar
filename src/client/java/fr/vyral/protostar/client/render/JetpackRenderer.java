package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.JetpackState;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Two hydrogen bottles, a brass yoke and two nozzles, following the player's back. */
public final class JetpackRenderer implements ArmorRenderer {
	private final TextureAtlasSprite steel;
	private final TextureAtlasSprite brass;
	private final TextureAtlasSprite energy;

	public JetpackRenderer(EntityRendererProvider.Context context) {
		steel = sprite(context, "steel");
		brass = sprite(context, "brass");
		energy = sprite(context, "gas");
	}

	private static TextureAtlasSprite sprite(EntityRendererProvider.Context context, String name) {
		return context.getSprites().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Protostar.id("block/" + name)));
	}

	@Override
	public void render(PoseStack pose, SubmitNodeCollector collector, ItemStack stack, HumanoidRenderState state, EquipmentSlot slot, int light, HumanoidModel<HumanoidRenderState> body) {
		JetpackState jetpack = JetpackItem.state(stack);
		pose.pushPose();
		body.body.translateAndRotate(pose);
		// Models of living beings point down and backwards: turn them so that coordinates read like those of a block.
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-0.5F, -0.78F, -0.52F);
		collector.submitCustomGeometry(pose, MachineRenderer.cutout(), (matrix, buffer) -> {
			for (float x : new float[] {4.2F, 8.6F}) {
				MachineRenderer.box(matrix, buffer, steel, x, 2.5F, 2, x + 3.2F, 10.5F, 5.4F, light, MachineRenderer.WHITE);
				MachineRenderer.box(matrix, buffer, brass, x + 0.4F, 10.5F, 2.4F, x + 2.8F, 11.6F, 5, light, MachineRenderer.WHITE);
				MachineRenderer.box(matrix, buffer, brass, x - 0.15F, 3.2F, 1.85F, x + 3.35F, 4.1F, 5.55F, light, MachineRenderer.WHITE);
				MachineRenderer.box(matrix, buffer, steel, x + 0.7F, 0.8F, 2.6F, x + 2.5F, 2.5F, 4.6F, light, 0xFF9AA6BC);
			}
			MachineRenderer.box(matrix, buffer, brass, 7.2F, 6.4F, 3, 8.8F, 8, 5.2F, light, MachineRenderer.WHITE);
			// Straps over the shoulders.
			MachineRenderer.box(matrix, buffer, steel, 4.6F, 11.4F, 5.2F, 5.8F, 12.7F, 10.9F, light, 0xFF8792A8);
			MachineRenderer.box(matrix, buffer, steel, 10.2F, 11.4F, 5.2F, 11.4F, 12.7F, 10.9F, light, 0xFF8792A8);
		});
		float level = 5.2F * jetpack.ratio();
		if (level > 0.05F) {
			collector.submitCustomGeometry(pose, MachineRenderer.glow(), (matrix, buffer) -> {
				for (float x : new float[] {5.2F, 9.6F}) {
					MachineRenderer.glowingBox(matrix, buffer, energy, x, 4.6F, 1.9F, x + 1.2F, 4.6F + level, 2.1F, FluidColors.HYDROGEN);
				}
			});
		}
		pose.popPose();
	}
}
