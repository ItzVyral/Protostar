package fr.vyral.protostar.client.water;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.render.PlasmaEffects;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.client.star.StarMesh;
import fr.vyral.protostar.client.star.StarShake;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The ball of pink fire that jumps out of an electrolyzer. The server only says that the machine is choked: the rest is a show. */
public final class GasBlast {
	private static final int TICKS = 26;
	private static final float RADIUS = 3.6F;
	private static final double RANGE = 40;
	private static final int WHITE_PINK = 0xFFFFF0FA;
	private static final int PINK = 0xFFFF8FD8;
	private static final int VIOLET = 0xFF8A3FD0;

	private static final Map<BlockPos, MachineStatus> LAST_SEEN = new HashMap<>();
	private static final Map<BlockPos, Long> BLASTS = new HashMap<>();

	private GasBlast() {
	}

	static void initialize() {
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			LAST_SEEN.clear();
			BLASTS.clear();
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> BLASTS.values().removeIf(start -> Math.abs(level.getGameTime() - start) > TICKS));
		LevelRenderEvents.COLLECT_SUBMITS.register(GasBlast::submit);
	}

	/** Called at each tick for each electrolyzer in sight. */
	public static void watch(MachineBlockEntity machine) {
		Level level = machine.getLevel();
		if (level == null) {
			return;
		}
		MachineStatus status = machine.visual().status();
		MachineStatus before = LAST_SEEN.put(machine.getBlockPos(), status);
		float pressure = machine.shownDetail(1) / fr.vyral.protostar.machine.ElectrolyzerBlockEntity.FULL_DETAIL;
		if (status == MachineStatus.CHOKED && before == MachineStatus.PRESSURE_ALARM) {
			BLASTS.put(machine.getBlockPos().immutable(), level.getGameTime());
			PlasmaEffects.dazzle(machine.getBlockPos(), 0xFFB8EC);
			Vec3 middle = Vec3.atCenterOf(machine.getBlockPos());
			for (int spark = 0; spark < 40; spark++) {
				Vec3 way = new Vec3(level.getRandom().nextGaussian(), level.getRandom().nextGaussian() + 0.6, level.getRandom().nextGaussian()).normalize().scale(0.35 + 0.35 * level.getRandom().nextDouble());
				level.addParticle(spark % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.CLOUD, middle.x, middle.y + 0.4, middle.z, way.x, way.y, way.z);
			}
		} else if (status == MachineStatus.PRESSURE_ALARM && pressure > 0) {
			double distance = Minecraft.getInstance().player == null ? RANGE : Minecraft.getInstance().player.position().distanceTo(Vec3.atCenterOf(machine.getBlockPos()));
			if (distance < 12) {
				StarShake.jolt((float) (0.25 * (1 - distance / 12)));
			}
		}
	}

	private static void submit(LevelSubmitContext context) {
		Level level = Minecraft.getInstance().level;
		if (level == null || BLASTS.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		for (Map.Entry<BlockPos, Long> blast : List.copyOf(BLASTS.entrySet())) {
			Vec3 middle = Vec3.atCenterOf(blast.getKey());
			float age = level.getGameTime() - blast.getValue() + context.levelState().worldPartialTicks;
			double distance = middle.distanceTo(camera);
			if (age < 0 || age > TICKS) {
				continue;
			}
			if (distance < RANGE) {
				StarShake.jolt((1 - age / TICKS) * (float) (1 - distance / RANGE));
			}
			if (context.levelState().cameraRenderState.cullFrustum.isVisible(new AABB(middle, middle).inflate(RADIUS * 2))) {
				context.submitNodeCollector().submitCustomGeometry(new PoseStack(), Shapes3D.light(), (pose, buffer) -> draw(pose, buffer, middle.subtract(camera), age / TICKS));
			}
		}
	}

	/** Three shells of light, one inside the other: the white one dies first, the violet one goes the farthest. */
	private static void draw(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, float age) {
		float open = 1 - (1 - age) * (1 - age) * (1 - age);
		shell(pose, buffer, middle, RADIUS * 0.55F * open, WHITE_PINK, 0.95F * fade(age, 0.45F));
		shell(pose, buffer, middle, RADIUS * 0.8F * open, PINK, 0.7F * fade(age, 0.75F));
		shell(pose, buffer, middle, RADIUS * (0.4F + 0.75F * open), VIOLET, 0.4F * fade(age, 1));
	}

	private static float fade(float age, float end) {
		float left = Math.max(0, 1 - age / end);
		return left * left;
	}

	private static void shell(PoseStack.Pose pose, VertexConsumer buffer, Vec3 middle, float radius, int color, float alpha) {
		if (alpha <= 0.01F) {
			return;
		}
		float[] ball = StarMesh.ball(6);
		for (int at = 0; at < ball.length; at += 3) {
			// Brighter above: fire goes up.
			float light = alpha * (0.65F + 0.35F * ball[at + 1]);
			buffer.addVertex(pose, (float) middle.x + ball[at] * radius, (float) middle.y + ball[at + 1] * radius * 0.92F, (float) middle.z + ball[at + 2] * radius).setColor(ARGB.color(light, color));
		}
	}
}
