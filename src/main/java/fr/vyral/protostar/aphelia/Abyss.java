package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.Survivors;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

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
		Vec3 known = entity instanceof ServerPlayer player ? GROUND.get(player) : null;
		Vec3 left = known == null ? entity.position() : known;
		int wanted = known == null ? HIGHEST : (int) known.y;
		BlockPos place = ground(level, Aphelion.shape(level), left, wanted, true);
		if (place == null) {
			// Nothing that is awake: rarely, and only then, somebody has to wait for a new chunk.
			place = ground(level, Aphelion.shape(level), left, wanted, false);
			level.getChunk(place.getX() >> 4, place.getZ() >> 4);
		}
		double high = place.getY();
		while (high < Math.min(HIGHEST, place.getY() + ABOVE) && level.getBlockState(BlockPos.containing(place.getX(), high + 3, place.getZ())).isAir()) {
			high++;
		}
		Vec3 sky = new Vec3(place.getX() + 0.5, high, place.getZ() + 0.5);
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
				// What carries them may fall for real, and share its fall with them.
				Survivors.protect(level, player, FLOATS);
			}
		}
	}

	/**
	 * The closest place where something can lie, from the numbers of the land.
	 *
	 * @param high of all the slabs that hang there, the one at this height
	 * @param awake whether to look only where the land is loaded
	 * @return the first free block above it. Null only when nothing is awake there
	 */
	static @Nullable BlockPos ground(ServerLevel level, AphelionShape shape, Vec3 around, int high, boolean awake) {
		AphelionShape.Column column = new AphelionShape.Column();
		// Never twice exactly the same place: somebody may have dug a well there.
		double start = level.getRandom().nextDouble() * Math.PI * 2;
		for (int away = 0; away <= SEARCH; away += 4) {
			int steps = Math.max(1, away / 2);
			for (int step = 0; step < steps; step++) {
				double turn = start + step * Math.PI * 2 / steps;
				int x = (int) Math.floor(around.x + Math.cos(turn) * away);
				int z = (int) Math.floor(around.z + Math.sin(turn) * away);
				if (awake && level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
					continue;
				}
				int top = top(shape, column, x, z, high);
				if (top > AphelionGenerator.MIN_Y && isWide(shape, column, x, z, top)) {
					return free(level, new BlockPos(x, top + 1, z));
				}
			}
		}
		return awake ? null : Aphelion.MIDDLE.above();
	}

	/** Something may have been built on it. */
	private static BlockPos free(ServerLevel level, BlockPos pos) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		while (chunk != null && pos.getY() < HIGHEST && !(chunk.getBlockState(pos).isAir() && chunk.getBlockState(pos.above()).isAir())) {
			pos = pos.above();
		}
		return pos;
	}

	private static int top(AphelionShape shape, AphelionShape.Column column, int x, int z, int high) {
		shape.column(x, z, column);
		int found = Integer.MIN_VALUE;
		for (int piece = 0; piece < column.count; piece++) {
			if (found == Integer.MIN_VALUE || Math.abs(column.high[piece] - high) < Math.abs(found - high)) {
				found = column.high[piece];
			}
		}
		return found;
	}

	/** The wind of a fall moves people a little. */
	private static boolean isWide(AphelionShape shape, AphelionShape.Column column, int x, int z, int top) {
		for (int side = 0; side < 4; side++) {
			if (Math.abs(top(shape, column, x + (side - 1) % 2 * 3, z + (side - 2) % 2 * 3, top) - top) > 6) {
				return false;
			}
		}
		return true;
	}
}
