package fr.vyral.protostar.star;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Whoever was close to the end of a star. For a few seconds, no fall hurts them, and nothing around them takes their last
 * heart: an accident is a fright, never a death. A monster or another player still can.
 */
final class Survivors {
	private static final int CLEANING = 256;
	/** Until when, in the time of the game. */
	private static final Map<UUID, Long> SPARED = new HashMap<>();

	private Survivors() {
	}

	static void initialize() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(Survivors::mayHurt);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SPARED.clear());
	}

	static void protect(ServerLevel level, LivingEntity entity, int ticks) {
		if (SPARED.size() > CLEANING) {
			SPARED.values().removeIf(end -> end < level.getGameTime());
		}
		SPARED.put(entity.getUUID(), level.getGameTime() + ticks);
	}

	private static boolean mayHurt(LivingEntity entity, DamageSource source, float amount) {
		Long end = SPARED.isEmpty() ? null : SPARED.get(entity.getUUID());
		if (end == null || source.getEntity() != null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		if (entity.level().getGameTime() > end) {
			SPARED.remove(entity.getUUID());
			return true;
		}
		return !source.is(DamageTypeTags.IS_FALL) && entity.getHealth() + entity.getAbsorptionAmount() - amount >= 1;
	}
}
