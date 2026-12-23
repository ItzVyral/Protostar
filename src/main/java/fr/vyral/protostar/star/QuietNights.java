package fr.vyral.protostar.star;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** Under a calm golden or blue star, the night is as bright as the day: no monster is born there. It never chases those who come. */
public final class QuietNights {
	/** From its surface. */
	private static final double RANGE = 96;
	private static final float LEAST_STABILITY = 0.3F;
	/** A hungry hole leaves the night as dark as it was. */
	private static final float LEAST_DISC = 0.3F;

	private QuietNights() {
	}

	public static void initialize() {
		ServerEntityEvents.ALLOW_LOAD.register((entity, level, reason, fromDisk) -> reason != EntitySpawnReason.NATURAL || !(entity instanceof Enemy) || !isLit(level, entity.blockPosition()));
	}

	public static boolean isLit(ServerLevel level, BlockPos pos) {
		for (StarView star : StarIndex.of(level).stars()) {
			if (star.stage() != StarStage.PROTOSTAR && star.stage() != StarStage.PULSAR && (star.stage() != StarStage.BLACK_HOLE || star.heat() > LEAST_DISC) && !star.asleep() && star.phase() == StarPhase.BURNING && star.stability() > LEAST_STABILITY
					&& star.centre().closerThan(Vec3.atCenterOf(pos), RANGE + star.radius()) && level.canSeeSky(pos)) {
				return true;
			}
		}
		return false;
	}
}
