package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.star.StarPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The void of Aphélie has no bottom: whoever falls into it comes back from its sky, above the place they left. Nothing is ever lost there. */
final class Abyss {
	/** Under the lowest block, and well above the place where the game destroys what falls. */
	private static final double DEEP = AphelionGenerator.MIN_Y - 6;
	private static final double ABOVE = 44;
	private static final int HIGHEST = AphelionGenerator.MIN_Y + AphelionGenerator.HEIGHT - 12;
	private static final float HURTS = 8;
	private static final int FLOATS = 200;
	private static final int REMEMBERED = 10;
	private static final int SEARCH = 200;

	/** The last firm ground under the feet of each player. */
	private static final Map<ServerPlayer, Vec3> GROUND = new WeakHashMap<>();

	private Abyss() {
	}

	static void initialize() {
		// What somebody leaves behind when they die here waits for them.
		ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
			if (dead instanceof ServerPlayer && dead.level().dimension().equals(Aphelion.LEVEL)) {
				dead.level().getEntitiesOfClass(ItemEntity.class, new AABB(dead.blockPosition()).inflate(4), item -> item.getAge() < 20).forEach(ItemEntity::setUnlimitedLifetime);
			}
		});
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % REMEMBERED == 0) {
			for (ServerPlayer player : level.players()) {
				if (player.onGround()) {
					GROUND.put(player, player.position());
				}
			}
		}
		List<Entity> fallen = new ArrayList<>();
		for (Entity entity : level.getAllEntities()) {
			if (entity.getY() < DEEP && !entity.isPassenger() && !entity.isSpectator() && !entity.isRemoved() && !(entity instanceof LiftedBlockEntity block && block.isPicture())) {
				fallen.add(entity);
			}
		}
		fallen.forEach(entity -> bringBack(level, entity));
	}

	private static void bringBack(ServerLevel level, Entity entity) {
		Vec3 left = entity instanceof ServerPlayer player ? GROUND.getOrDefault(player, entity.position()) : entity.position();
		BlockPos place = ground(level, Aphelion.shape(level), left);
		Vec3 sky = new Vec3(place.getX() + 0.5, Math.min(HIGHEST, place.getY() + ABOVE), place.getZ() + 0.5);
		entity.setDeltaMovement(0, -0.4, 0);
		entity.teleportTo(sky.x, sky.y, sky.z);
		for (Entity one : entity.getSelfAndPassengers().toList()) {
			one.resetFallDistance();
			if (one instanceof LivingEntity living) {
				living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FLOATS, 0, false, false));
			}
			if (one instanceof ServerPlayer player) {
				ServerPlayNetworking.send(player, new StarPayloads.Iris(false));
				if (!player.getAbilities().invulnerable) {
					player.hurtServer(level, level.damageSources().fellOutOfWorld(), HURTS);
				}
			}
		}
	}

	/**
	 * The closest place where something can lie, from the numbers of the land and not from its chunks: nothing has to wake up. The first
	 * free block above it.
	 */
	static BlockPos ground(ServerLevel level, AphelionShape shape, Vec3 around) {
		AphelionShape.Column column = new AphelionShape.Column();
		// Never twice exactly the same place: somebody may have dug a well there.
		double start = level.getRandom().nextDouble() * Math.PI * 2;
		for (int away = 0; away <= SEARCH; away += 4) {
			int steps = Math.max(1, away / 2);
			for (int step = 0; step < steps; step++) {
				double turn = start + step * Math.PI * 2 / steps;
				int x = (int) Math.floor(around.x + Math.cos(turn) * away);
				int z = (int) Math.floor(around.z + Math.sin(turn) * away);
				int top = top(shape, column, x, z);
				if (top > AphelionGenerator.MIN_Y && isWide(shape, column, x, z, top)) {
					LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
					int real = chunk == null ? top + 1 : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
					if (real > AphelionGenerator.MIN_Y + 1) {
						return new BlockPos(x, real, z);
					}
				}
			}
		}
		return Aphelion.MIDDLE.above();
	}

	private static int top(AphelionShape shape, AphelionShape.Column column, int x, int z) {
		shape.column(x, z, column);
		return column.top();
	}

	/** The wind of a fall moves people a little. */
	private static boolean isWide(AphelionShape shape, AphelionShape.Column column, int x, int z, int top) {
		for (int side = 0; side < 4; side++) {
			if (Math.abs(top(shape, column, x + (side - 1) % 2 * 3, z + (side - 2) % 2 * 3) - top) > 6) {
				return false;
			}
		}
		return true;
	}
}
