package fr.vyral.protostar.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.gadget.SuitModules;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.star.StarLink;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Slim plates of night-blue enamel edged with brass, veins of light in the colour of the star, and two sails that open in
 * flight. Everything is a real box that follows the body: nothing is painted on the skin.
 */
public final class StellarArmorRenderer implements ArmorRenderer {
	private static final int WHITE = MachineRenderer.WHITE;
	private static final int JOINT = 0xFF8C98B4;
	/** The ribs of a sail: their angle under the horizontal, and their length in pixels. */
	private static final float[][] RIBS = {{-12, 31}, {-38, 29}, {-64, 24}, {-90, 17}};

	private final TextureAtlasSprite plate;
	private final TextureAtlasSprite steel;
	private final TextureAtlasSprite brass;
	private final TextureAtlasSprite light;
	private final TextureAtlasSprite web;
	private final JetpackRenderer jetpack;

	public StellarArmorRenderer(EntityRendererProvider.Context context) {
		plate = sprite(context, "stellar_plate");
		steel = sprite(context, "steel");
		brass = sprite(context, "brass");
		light = sprite(context, "star_glow");
		web = sprite(context, "sail_web");
		jetpack = new JetpackRenderer(context);
	}

	private static TextureAtlasSprite sprite(EntityRendererProvider.Context context, String name) {
		return context.getSprites().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, Protostar.id("block/" + name)));
	}

	/** The game would draw the icon of the helmet on top of it. */
	@Override
	public boolean shouldRenderDefaultHeadItem(LivingEntity entity, ItemStack stack) {
		return false;
	}

	private interface Boxes {
		void draw(PoseStack.Pose pose, VertexConsumer buffer);
	}

	/**
	 * Draws on a part of the body, in the pixels of a block: x to the left of the wearer's right hand, y up, and the front at
	 * the high end of z. The joint of the part stands at (8, {@code joint}, 8).
	 */
	private static void on(ModelPart part, float joint, PoseStack pose, SubmitNodeCollector collector, Boxes solid, Boxes glowing) {
		on(part, joint, pose, collector, 0, 0, solid, glowing);
	}

	/** @param shine the colour of the light in front of it, at the height {@code shineY}. 0 for none */
	private static void on(ModelPart part, float joint, PoseStack pose, SubmitNodeCollector collector, int shine, float shineY, Boxes solid, Boxes glowing) {
		pose.pushPose();
		part.translateAndRotate(pose);
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-0.5F, -joint / 16, -0.5F);
		collector.submitCustomGeometry(pose, MachineRenderer.cutout(), solid::draw);
		if (glowing != null) {
			collector.submitCustomGeometry(pose, MachineRenderer.glow(), glowing::draw);
		}
		if (shine != 0) {
			aura(pose, collector, 8, shineY, 12.4F, 0.42, shine, 0.4F);
		}
		pose.popPose();
	}

	@Override
	public void render(PoseStack pose, SubmitNodeCollector collector, ItemStack stack, HumanoidRenderState state, EquipmentSlot slot, int lighting, HumanoidModel<HumanoidRenderState> body) {
		float time = ProtostarConfig.get().animations() ? state.ageInTicks : 0;
		// The veins breathe, slowly.
		int color = StarTintSource.colorOf(StarLink.of(stack));
		int glow = ARGB.color(0.82F + 0.14F * Mth.sin(time * 0.09F), color);
		switch (slot) {
			case HEAD -> helmet(body, pose, collector, lighting, glow, SuitModules.has(stack, SuitModule.GAZE));
			case CHEST -> {
				chestplate(body, pose, collector, lighting, glow, time);
				if (stack.has(ModComponents.JETPACK)) {
					jetpack.render(pose, collector, stack, state, slot, lighting, body);
				}
				if (SuitModules.has(stack, SuitModule.SAIL)) {
					sails(body, pose, collector, lighting, color, state, time, stack.has(ModComponents.JETPACK));
				}
			}
			case LEGS -> leggings(body, pose, collector, lighting, glow);
			case FEET -> boots(body, pose, collector, lighting, glow);
			default -> {
			}
		}
	}

	private void box(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, double x1, double y1, double z1, double x2, double y2, double z2, int lighting, int color) {
		MachineRenderer.box(pose, buffer, sprite, (float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2, lighting, color);
	}

	/** The same light, where it is the strongest. */
	private static int hot(int glow) {
		return ARGB.linearLerp(0.65F, glow, 0xFFFFFFFF);
	}

	/** The air that shines around a point of the armour. Only in the world: a picture in an interface has no air. */
	private static void aura(PoseStack pose, SubmitNodeCollector collector, float x, float y, float z, double radius, int color, float strength) {
		if (Minecraft.getInstance().gui.screen() != null) {
			return;
		}
		Vector3f seen = pose.last().pose().transformPosition(x / 16, y / 16, z / 16, new Vector3f());
		Vec3 center = new Vec3(seen.x, seen.y, seen.z);
		// A little closer to the eye than the armour: its plates would cut straight edges into the light.
		center = center.scale(Math.max(0.1, 1 - 0.35 / Math.max(0.01, center.length())));
		Vec3 place = center;
		collector.submitCustomGeometry(new PoseStack(), Shapes3D.light(), (matrix, buffer) -> StellarLight.glow(matrix, buffer, place, radius, color, strength));
	}

	private void shine(PoseStack.Pose pose, VertexConsumer buffer, double x1, double y1, double z1, double x2, double y2, double z2, int color) {
		MachineRenderer.glowingBox(pose, buffer, light, (float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2, color);
	}

	// ---- The four pieces

	/** The head fills (4 to 12, 4 to 12, 4 to 12). */
	private void helmet(HumanoidModel<HumanoidRenderState> body, PoseStack pose, SubmitNodeCollector collector, int lighting, int glow, boolean gaze) {
		on(body.head, 4, pose, collector, glow, 8.6F, (matrix, buffer) -> {
			box(matrix, buffer, plate, 3.4, 11.9, 3.6, 12.6, 13.1, 12.5, lighting, WHITE);
			box(matrix, buffer, plate, 4.4, 13.1, 4.6, 11.6, 13.6, 11.4, lighting, WHITE);
			box(matrix, buffer, plate, 3.4, 4.6, 3.3, 12.6, 12.4, 4.3, lighting, WHITE);
			for (int side = 0; side < 2; side++) {
				double x = side == 0 ? 3.25 : 12;
				box(matrix, buffer, plate, x, 5.4, 4, x + 0.75, 12.2, 11.2, lighting, WHITE);
				box(matrix, buffer, plate, x, 4.2, 8.6, x + 0.75, 7.2, 12.5, lighting, WHITE);
				// The discs over the ears.
				double out = side == 0 ? 2.75 : 12.7;
				box(matrix, buffer, brass, out, 6.8, 6.4, out + 0.55, 10, 9.6, lighting, WHITE);
				box(matrix, buffer, steel, side == 0 ? 2.5 : 13.1, 7.4, 7, side == 0 ? 2.9 : 13.5, 9.4, 9, lighting, JOINT);
			}
			// The brow, the cheeks, and the brass around the visor.
			box(matrix, buffer, plate, 3.4, 10.4, 11.7, 12.6, 12.6, 12.9, lighting, WHITE);
			box(matrix, buffer, brass, 3.3, 9.8, 11.9, 12.7, 10.5, 13.1, lighting, WHITE);
			box(matrix, buffer, plate, 3.5, 4.1, 11.8, 6.6, 7.3, 12.8, lighting, WHITE);
			box(matrix, buffer, plate, 9.4, 4.1, 11.8, 12.5, 7.3, 12.8, lighting, WHITE);
			box(matrix, buffer, brass, 6.6, 4.5, 11.9, 9.4, 6.4, 12.6, lighting, JOINT);
			box(matrix, buffer, brass, 3.4, 7.1, 11.9, 12.6, 7.5, 13, lighting, WHITE);
			// A crest from the brow to the neck.
			box(matrix, buffer, brass, 7.4, 13.2, 3.4, 8.6, 14.5, 12.2, lighting, WHITE);
			box(matrix, buffer, brass, 7.4, 6, 2.8, 8.6, 13.6, 3.8, lighting, WHITE);
			box(matrix, buffer, brass, 7.2, 10.4, 12.7, 8.8, 13.9, 13.3, lighting, WHITE);
		}, (matrix, buffer) -> {
			shine(matrix, buffer, 4.1, 7.5, 11.9, 11.9, 9.8, 12.5, glow);
			shine(matrix, buffer, 4.6, 8.3, 12, 11.4, 9, 12.6, hot(glow));
			shine(matrix, buffer, 7.6, 11.2, 13.2, 8.4, 12.8, 13.5, glow);
			if (gaze) {
				// The eye of the End, over the right one.
				shine(matrix, buffer, 4.7, 7.7, 12.4, 6.7, 9.6, 12.9, 0xF04FE0A8);
			}
		});
	}

	/** The chest fills (4 to 12, 2 to 14, 6 to 10), and an arm (5 to 9 or 7 to 11, 2 to 14, 6 to 10). */
	private void chestplate(HumanoidModel<HumanoidRenderState> body, PoseStack pose, SubmitNodeCollector collector, int lighting, int glow, float time) {
		on(body.body, 14, pose, collector, glow, 11.5F, (matrix, buffer) -> {
			// Two halves of a breast, a flat belly, a back.
			box(matrix, buffer, plate, 3.8, 9, 9.7, 7.7, 14.2, 11.1, lighting, WHITE);
			box(matrix, buffer, plate, 8.3, 9, 9.7, 12.2, 14.2, 11.1, lighting, WHITE);
			box(matrix, buffer, steel, 7.7, 5, 9.7, 8.3, 14, 10.7, lighting, JOINT);
			box(matrix, buffer, plate, 4.4, 4.9, 9.7, 11.6, 8.6, 10.6, lighting, WHITE);
			box(matrix, buffer, brass, 4, 8.5, 9.8, 12, 9.1, 11.3, lighting, WHITE);
			box(matrix, buffer, plate, 3.9, 4.9, 4.9, 12.1, 14.2, 6.3, lighting, WHITE);
			box(matrix, buffer, brass, 7.3, 4.9, 4.6, 8.7, 13.6, 5.2, lighting, WHITE);
			box(matrix, buffer, steel, 3.5, 5, 6, 4.1, 12.4, 10, lighting, JOINT);
			box(matrix, buffer, steel, 11.9, 5, 6, 12.5, 12.4, 10, lighting, JOINT);
			box(matrix, buffer, brass, 3.4, 4.1, 5.2, 12.6, 5.1, 10.8, lighting, WHITE);
			// The collar.
			box(matrix, buffer, brass, 4.6, 13.8, 5.4, 11.4, 14.7, 6.4, lighting, WHITE);
			box(matrix, buffer, brass, 4.6, 13.8, 9.8, 11.4, 14.5, 10.8, lighting, WHITE);
			// The ring of the heart.
			box(matrix, buffer, brass, 6.1, 9.6, 10.9, 9.9, 13.4, 11.6, lighting, WHITE);
			box(matrix, buffer, brass, 6.6, 9.1, 10.9, 9.4, 13.9, 11.5, lighting, WHITE);
		}, (matrix, buffer) -> {
			double beat = 0.12 * Mth.sin(time * 0.13F);
			shine(matrix, buffer, 6.7 - beat, 10.2 - beat, 11.3, 9.3 + beat, 12.8 + beat, 11.95, glow);
			shine(matrix, buffer, 7.4 - beat, 10.9 - beat, 11.4, 8.6 + beat, 12.1 + beat, 12.1, hot(glow));
			shine(matrix, buffer, 4.2, 13, 11, 6.4, 13.5, 11.25, glow);
			shine(matrix, buffer, 9.6, 13, 11, 11.8, 13.5, 11.25, glow);
			shine(matrix, buffer, 7.8, 5.3, 10.6, 8.2, 8.5, 10.85, glow);
			shine(matrix, buffer, 5, 6.4, 10.5, 7.2, 6.8, 10.75, glow);
			shine(matrix, buffer, 8.8, 6.4, 10.5, 11, 6.8, 10.75, glow);
		});
		for (int side = 0; side < 2; side++) {
			boolean right = side == 0;
			// Mirrored: the outside of the right arm is at the low end of x.
			double inside = right ? 9 : 7;
			double way = right ? -1 : 1;
			on(right ? body.rightArm : body.leftArm, 12, pose, collector, (matrix, buffer) -> {
				span(matrix, buffer, plate, inside, way, -0.2, 5, 11, 15, 5.2, 10.8, lighting, WHITE);
				span(matrix, buffer, plate, inside, way, 1.6, 5.6, 9.6, 12.6, 5.5, 10.5, lighting, WHITE);
				span(matrix, buffer, brass, inside, way, -0.3, 5.2, 10.5, 11.2, 5, 11, lighting, WHITE);
				span(matrix, buffer, brass, inside, way, 1.2, 3, 14.8, 15.5, 5.6, 10.4, lighting, WHITE);
				// The elbow, darker, so that no sleeve shows between the plates.
				span(matrix, buffer, steel, inside, way, -0.15, 4.25, 7.3, 10.7, 5.8, 10.2, lighting, JOINT);
				// The forearm.
				span(matrix, buffer, plate, inside, way, -0.35, 4.5, 3.4, 7, 5.5, 10.5, lighting, WHITE);
				span(matrix, buffer, brass, inside, way, -0.45, 4.6, 6.8, 7.5, 5.4, 10.6, lighting, WHITE);
			}, (matrix, buffer) -> {
				glowSpan(matrix, buffer, inside, way, 4.8, 5.15, 11.9, 14.2, 7.4, 8.6, glow);
				glowSpan(matrix, buffer, inside, way, 4.35, 4.7, 4, 6.4, 7.5, 8.5, glow);
			});
		}
	}

	/** A box measured from the inside of a limb outwards, so that both sides are the mirror of each other. */
	private void span(PoseStack.Pose pose, VertexConsumer buffer, TextureAtlasSprite sprite, double inside, double way, double from, double to, double y1, double y2, double z1, double z2, int lighting, int color) {
		box(pose, buffer, sprite, inside + (way > 0 ? from : -to), y1, z1, inside + (way > 0 ? to : -from), y2, z2, lighting, color);
	}

	private void glowSpan(PoseStack.Pose pose, VertexConsumer buffer, double inside, double way, double from, double to, double y1, double y2, double z1, double z2, int color) {
		shine(pose, buffer, inside + (way > 0 ? from : -to), y1, z1, inside + (way > 0 ? to : -from), y2, z2, color);
	}

	/** A leg fills (6 to 10, 2 to 14, 6 to 10). */
	private void leggings(HumanoidModel<HumanoidRenderState> body, PoseStack pose, SubmitNodeCollector collector, int lighting, int glow) {
		on(body.body, 14, pose, collector, (matrix, buffer) -> {
			box(matrix, buffer, steel, 3.6, 1.9, 5.6, 12.4, 4.2, 10.4, lighting, JOINT);
			box(matrix, buffer, brass, 6.7, 2, 10.2, 9.3, 4.4, 11, lighting, WHITE);
		}, (matrix, buffer) -> shine(matrix, buffer, 7.4, 2.7, 10.8, 8.6, 3.7, 11.2, glow));
		for (int side = 0; side < 2; side++) {
			boolean right = side == 0;
			double inside = right ? 10 : 6;
			double way = right ? -1 : 1;
			on(right ? body.rightLeg : body.leftLeg, 14, pose, collector, (matrix, buffer) -> {
				span(matrix, buffer, plate, inside, way, 0.3, 4.5, 8.8, 13.6, 9.6, 10.9, lighting, WHITE);
				span(matrix, buffer, plate, inside, way, 3.7, 4.8, 8, 13.4, 5.8, 10.2, lighting, WHITE);
				span(matrix, buffer, steel, inside, way, 0.2, 4.3, 7.4, 13.6, 5.4, 6.2, lighting, JOINT);
				// The knee.
				span(matrix, buffer, brass, inside, way, 0.2, 4.4, 6.9, 8.9, 9.7, 11.4, lighting, WHITE);
				span(matrix, buffer, plate, inside, way, 1, 3.6, 7.2, 8.6, 11.2, 11.8, lighting, WHITE);
			}, (matrix, buffer) -> {
				glowSpan(matrix, buffer, inside, way, 4.65, 5, 8.8, 12.8, 7.5, 8.5, glow);
				glowSpan(matrix, buffer, inside, way, 1.8, 2.8, 9.6, 12.8, 10.7, 11.1, glow);
			});
		}
	}

	private void boots(HumanoidModel<HumanoidRenderState> body, PoseStack pose, SubmitNodeCollector collector, int lighting, int glow) {
		for (int side = 0; side < 2; side++) {
			boolean right = side == 0;
			double inside = right ? 10 : 6;
			double way = right ? -1 : 1;
			on(right ? body.rightLeg : body.leftLeg, 14, pose, collector, (matrix, buffer) -> {
				span(matrix, buffer, plate, inside, way, -0.05, 4.6, 2.2, 6.4, 5.4, 10.7, lighting, WHITE);
				span(matrix, buffer, plate, inside, way, 0.1, 4.4, 2.2, 4.2, 10.6, 12.2, lighting, WHITE);
				span(matrix, buffer, brass, inside, way, -0.08, 4.8, 5.9, 6.8, 5.2, 10.9, lighting, WHITE);
				span(matrix, buffer, brass, inside, way, 0, 4.5, 1.7, 2.4, 5.2, 12.4, lighting, WHITE);
				// A spur, where the shock goes out.
				span(matrix, buffer, brass, inside, way, 1.3, 3.1, 2.6, 5.4, 4.6, 5.5, lighting, WHITE);
			}, (matrix, buffer) -> {
				glowSpan(matrix, buffer, inside, way, 4.5, 4.85, 3, 5.4, 7.4, 8.6, glow);
				glowSpan(matrix, buffer, inside, way, 1.4, 3, 3, 3.6, 12.1, 12.45, glow);
				glowSpan(matrix, buffer, inside, way, 0.6, 3.9, 1.5, 1.75, 6, 11.4, glow);
			});
		}
	}

	// ---- The sails

	/** Folded against the back, or spread out with four ribs each. The faster it goes, the more they bend. */
	private void sails(HumanoidModel<HumanoidRenderState> body, PoseStack pose, SubmitNodeCollector collector, int lighting, int color, HumanoidRenderState state, float time, boolean overJetpack) {
		float open = state.isFallFlying ? state instanceof AvatarRenderState avatar && avatar.fallFlyingTimeInTicks > 0 ? Math.clamp(avatar.fallFlyingTimeInTicks / 7, 0F, 1F) : 1 : 0;
		open = open * open * (3 - 2 * open);
		float spread = open;
		double back = overJetpack ? 2.6 : 4.4;
		pose.pushPose();
		body.body.translateAndRotate(pose);
		pose.rotateDegrees(Axis.XP, 180);
		pose.translate(-0.5F, -14 / 16F, -0.5F);
		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate((8 + side * 2.2F) / 16, 12.2F / 16, (float) back / 16);
			// Open, the wings lean back a little and beat slowly.
			pose.rotateDegrees(Axis.YP, side * Mth.lerp(spread, 78, 10 + 4 * Mth.sin(time * 0.21F)));
			// Raised over the back like the fins of a fish: somebody who follows sees all of their light.
			pose.rotateDegrees(Axis.XP, spread * (38 + 5 * Mth.sin(time * 0.17F)));
			pose.scale(side, 1, 1);
			collector.submitCustomGeometry(pose, MachineRenderer.cutout(), (matrix, buffer) -> {
				box(matrix, buffer, brass, -1.1, -2.2, -0.8, 1.1, 1.4, 0.9, lighting, WHITE);
				for (float[] rib : RIBS) {
					PoseStack.Pose turned = matrix.copy();
					turned.rotate(Axis.ZP.rotationDegrees(Mth.lerp(spread, -84 + rib[0] * 0.06F, rib[0])));
					float length = rib[1] * (0.42F + 0.58F * spread);
					box(turned, buffer, steel, 0.4, -0.42, -0.42, length * 0.55, 0.42, 0.42, lighting, JOINT);
					box(turned, buffer, brass, length * 0.52, -0.3, -0.3, length * 0.62, 0.3, 0.3, lighting, WHITE);
				}
			});
			float bright = Mth.lerp(spread, 0.55F, 0.8F + 0.12F * Mth.sin(time * 0.3F));
			collector.submitCustomGeometry(pose, MachineRenderer.glow(), (matrix, buffer) -> {
				int glow = ARGB.color(bright, ARGB.linearLerp(0.3F, color, 0xFFFFFFFF));
				for (float[] rib : RIBS) {
					PoseStack.Pose turned = matrix.copy();
					turned.rotate(Axis.ZP.rotationDegrees(Mth.lerp(spread, -84 + rib[0] * 0.06F, rib[0])));
					float length = rib[1] * (0.42F + 0.58F * spread);
					shine(turned, buffer, length * 0.6, -0.26, -0.26, length, 0.26, 0.26, glow);
				}
				if (spread > 0.05F) {
					for (int part = 0; part < RIBS.length - 1; part++) {
						web(matrix, buffer, RIBS[part], RIBS[part + 1], spread, glow);
					}
				}
			});
			pose.popPose();
		}
		pose.popPose();
	}

	/** The light held between two ribs, scalloped at its edge, seen from both sides. */
	private void web(PoseStack.Pose pose, VertexConsumer buffer, float[] first, float[] second, float spread, int color) {
		float[] a = tip(first, spread, 1);
		float[] b = tip(second, spread, 1);
		float[] middle = tip(new float[] {(first[0] + second[0]) / 2, (first[1] + second[1]) / 2}, spread, 0.86F);
		float[] rootA = tip(first, spread, 0.05F);
		float[] rootB = tip(second, spread, 0.05F);
		float[] rootMiddle = {(rootA[0] + rootB[0]) / 2, (rootA[1] + rootB[1]) / 2};
		half(pose, buffer, rootA, a, middle, rootMiddle, 0, 8, color);
		half(pose, buffer, rootMiddle, middle, b, rootB, 8, 16, color);
	}

	private static float[] tip(float[] rib, float spread, float part) {
		float angle = Mth.lerp(spread, -84 + rib[0] * 0.06F, rib[0]) * Mth.DEG_TO_RAD;
		float length = rib[1] * (0.42F + 0.58F * spread) * part;
		return new float[] {Mth.cos(angle) * length, Mth.sin(angle) * length};
	}

	private void half(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b, float[] c, float[] d, float u1, float u2, int color) {
		int full = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
		// The ribs of the picture run from the back to the tip.
		corner(pose, buffer, a, u1, 0, full, color, 1);
		corner(pose, buffer, b, u1, 16, full, color, 1);
		corner(pose, buffer, c, u2, 16, full, color, 1);
		corner(pose, buffer, d, u2, 0, full, color, 1);
		corner(pose, buffer, d, u2, 0, full, color, 1);
		corner(pose, buffer, c, u2, 16, full, color, 1);
		corner(pose, buffer, b, u1, 16, full, color, 1);
		corner(pose, buffer, a, u1, 0, full, color, 1);
	}

	private void corner(PoseStack.Pose pose, VertexConsumer buffer, float[] point, float u, float v, int lighting, int color, float up) {
		buffer.addVertex(pose, point[0] / 16, point[1] / 16, 0)
				.setColor(color)
				.setUv(web.getU(u / 16), web.getV(v / 16))
				.setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
				.setLight(lighting)
				.setNormal(pose, 0, up, 0);
	}
}
