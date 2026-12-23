package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.DebrisPayload;
import fr.vyral.protostar.aphelia.DebrisRain;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** A piece of a world that comes down: its streak in the sky, its shadow on the ground, and the blow. */
final class DebrisShow {
	private static final int TRAIL = 14;
	private static final int FADES = 24;

	private static final class Piece {
		private final DebrisPayload told;
		private boolean landed;

		private Piece(DebrisPayload told) {
			this.told = told;
		}
	}

	private static final List<Piece> PIECES = new ArrayList<>();

	private DebrisShow() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(DebrisPayload.TYPE, (payload, context) -> {
			PIECES.add(new Piece(payload));
			Vec3 from = context.player().position().lerp(payload.from(), 0.12);
			context.client().level.playLocalSound(from.x, from.y, from.z, ModSounds.HAMMER_FALL, SoundSource.AMBIENT, 1.6F, 0.6F, false);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(PIECES::clear));
		ClientTickEvents.END_LEVEL_TICK.register(DebrisShow::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(DebrisShow::submit);
	}

	private static void tick(ClientLevel level) {
		if (level.dimension() != Aphelion.LEVEL) {
			PIECES.clear();
		}
		PIECES.removeIf(piece -> {
			long age = level.getGameTime() - piece.told.start();
			if (age >= DebrisRain.FALLS && !piece.landed) {
				piece.landed = true;
				if (piece.told.lands()) {
					blow(level, piece.told.to());
				}
			}
			return age > DebrisRain.FALLS + FADES;
		});
	}

	private static void blow(ClientLevel level, Vec3 to) {
		RandomSource random = level.getRandom();
		level.addParticle(ParticleTypes.EXPLOSION_EMITTER, to.x, to.y + 1, to.z, 0, 0, 0);
		for (int grain = 0; grain < 70; grain++) {
			double turn = random.nextDouble() * Math.PI * 2;
			double fast = 0.1 + 0.5 * random.nextDouble();
			level.addParticle(grain % 3 == 0 ? ParticleTypes.LAVA : grain % 3 == 1 ? new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(net.minecraft.core.BlockPos.containing(to))) : ParticleTypes.LARGE_SMOKE,
					to.x + Math.cos(turn) * 2, to.y + 1, to.z + Math.sin(turn) * 2, Math.cos(turn) * fast, 0.2 + 0.4 * random.nextDouble(), Math.sin(turn) * fast);
		}
		if (Minecraft.getInstance().player != null) {
			double away = Minecraft.getInstance().player.position().distanceTo(to);
			StarShake.jolt((float) Math.clamp(1.1 - away / 90, 0, 0.9));
		}
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || PIECES.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		for (Piece piece : List.copyOf(PIECES)) {
			float age = level.getGameTime() - piece.told.start() + context.levelState().worldPartialTicks;
			context.submitNodeCollector().submitCustomGeometry(pose, StarPipelines.LIGHT, (matrix, buffer) -> streak(matrix, buffer, piece.told, age, camera));
			if (piece.told.lands() && age < DebrisRain.FALLS) {
				context.submitNodeCollector().submitCustomGeometry(pose, StarPipelines.PAINT, (matrix, buffer) -> shadow(level, matrix, buffer, piece.told.to(), age / DebrisRain.FALLS, camera));
			}
		}
	}

	/** Slowly at first, as everything that is far away. */
	private static Vec3 place(DebrisPayload piece, double age) {
		double part = Math.clamp(age / DebrisRain.FALLS, 0, 1);
		return piece.from().lerp(piece.to(), 0.35 * part + 0.65 * part * part * part);
	}

	private static void streak(PoseStack.Pose pose, VertexConsumer buffer, DebrisPayload piece, float age, Vec3 camera) {
		float left = 1 - Math.clamp((age - DebrisRain.FALLS) / FADES, 0F, 1F);
		float born = Math.min(1, age / 6);
		for (int part = 0; part < TRAIL; part++) {
			Vec3 from = place(piece, age - part * 1.5).subtract(camera);
			Vec3 to = place(piece, age - (part + 1) * 1.5).subtract(camera);
			Vec3 along = to.subtract(from);
			if (along.lengthSqr() < 1.0E-4) {
				continue;
			}
			Vec3 side = along.cross(from).normalize();
			double wide = (1 - (double) part / TRAIL) * (1 + from.length() * 0.006);
			double next = (1 - (double) (part + 1) / TRAIL) * (1 + to.length() * 0.006);
			float strong = left * born * (1 - (float) part / TRAIL);
			float then = left * born * (1 - (float) (part + 1) / TRAIL);
			for (int layer = 0; layer < 2; layer++) {
				int color = layer == 0 ? 0xFFFFE2B0 : 0xFFFF6A2C;
				double size = layer == 0 ? 0.6 : 2.6;
				float light = layer == 0 ? 1 : 0.35F;
				for (int way = -1; way <= 1; way += 2) {
					StarRenderer.quad(pose, buffer, from, ARGB.color(strong * light, color), from.add(side.scale(way * wide * size)), ARGB.color(0, color), to.add(side.scale(way * next * size)), ARGB.color(0, color), to, ARGB.color(then * light, color));
				}
			}
		}
	}

	/** Darker and darker, with a red edge: whoever stands in it has three seconds. */
	private static void shadow(ClientLevel level, PoseStack.Pose pose, VertexConsumer buffer, Vec3 to, float part, Vec3 camera) {
		int reach = (int) Math.ceil(DebrisRain.REACH);
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double out = Math.hypot(x, z) / DebrisRain.REACH;
				if (out > 1) {
					continue;
				}
				double left = Math.floor(to.x) + x;
				double front = Math.floor(to.z) + z;
				double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) left, (int) front) + 0.03;
				if (Math.abs(ground - to.y) > 9) {
					continue;
				}
				boolean edge = out > 0.86;
				int color = edge ? ARGB.color(0.35F + 0.45F * part, 0xFFFF4A2A) : ARGB.color((0.25F + 0.5F * part) * (float) (1 - 0.5 * out), 0xFF0A0408);
				Vec3 corner = new Vec3(left, ground, front).subtract(camera);
				StarRenderer.quad(pose, buffer, corner, color, corner.add(0, 0, 1), color, corner.add(1, 0, 1), color, corner.add(1, 0, 0), color);
			}
		}
	}
}
