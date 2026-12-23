package fr.vyral.protostar.dome;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Two columns of light that carry whoever steps in. It rises by itself, sinks for those who sneak, and takes its time in front of each
 * floor. The client moves its own player, as for the jetpack: the server only forgets the fall.
 */
public final class DomeLift {
	private static final double FAST = 0.55;
	private static final double SLOW = 0.12;
	/** How far from a floor it slows down. */
	private static final double FLOOR = 0.9;
	private static final double TOP = DomeShape.RINGS[2][0] + 1.2;

	private DomeLift() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (speed(player, false) != null) {
					player.resetFallDistance();
					player.connection.resetFlyingTicks();
				}
			}
		});
	}

	/** The vertical speed that the light gives, or null for whoever is not in it. */
	public static @Nullable Double speed(Player player, boolean sinking) {
		if (player.isSpectator() || player.isPassenger() || player.getAbilities().flying) {
			return null;
		}
		BlockPos anchor = under(player.level(), player.position());
		if (anchor == null) {
			return null;
		}
		double height = player.getY() - anchor.getY();
		double speed = FAST;
		for (double[] ring : DomeShape.RINGS) {
			double away = Math.abs(height - ring[0] - DomeWalk.PLATE);
			speed = Math.min(speed, away >= 2 * FLOOR ? FAST : SLOW + (FAST - SLOW) * Math.max(0, away - FLOOR) / FLOOR);
		}
		return sinking ? -speed : height >= TOP ? 0.02 * Math.signum(TOP + 0.3 - height) : speed;
	}

	/** The anchor of the dome whose lift goes through this place, or null. */
	private static @Nullable BlockPos under(Level level, Vec3 feet) {
		for (BlockPos anchor : Domes.in(level)) {
			Vec3 from = feet.subtract(DomeShape.middle(anchor));
			if (from.y < -1 || from.y > TOP + 1.5) {
				continue;
			}
			for (int sector : DomeWalk.LIFTS) {
				Vec3 lift = DomeShape.at(DomeWalk.angleOfSector(sector), DomeWalk.LIFT_AWAY, from.y);
				// Its light comes from the walkways: without them, there is none.
				if (lift.subtract(from).horizontalDistanceSqr() < DomeWalk.LIFT_WIDE * DomeWalk.LIFT_WIDE && isLit(level, anchor, sector)) {
					return anchor;
				}
			}
		}
		return null;
	}

	/** Whether both ribs around a lift hold their highest walkway. */
	private static boolean isLit(Level level, BlockPos anchor, int sector) {
		for (int side : new int[] {sector, (sector + 1) % DomeShape.SIDES}) {
			Vec3 above = DomeShape.at(DomeShape.angle(side), 44.5, DomeShape.RINGS[2][0]);
			BlockPos pos = anchor.offset((int) Math.round(above.x), (int) above.y, (int) Math.round(above.z));
			if (!(level.getBlockState(pos).getBlock() instanceof WalkwayBlock)) {
				return false;
			}
		}
		return true;
	}
}
