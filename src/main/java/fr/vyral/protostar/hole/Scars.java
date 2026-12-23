package fr.vyral.protostar.hole;

import fr.vyral.protostar.registry.ModSounds;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The cracks that the black holes leave behind. No block and no entity: only a line of light that one can walk into, and sew. */
public final class Scars {
	public static final double HIGH = 7;
	/** From its middle line, for the shoulders of somebody who walks through it. */
	private static final double WIDE = 0.9;
	private static final double ARM = 6;
	/** Around the line of the eyes. */
	private static final double AIMED = 1.3;
	/** Newly opened, it lets the light go down first. */
	private static final int YOUNG = 60;
	/** From this close, the other side wakes up beforehand. */
	private static final double CLOSE = 24;
	private static final int PREPARED = 20;

	private Scars() {
	}

	static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(Scars::tick);
	}

	static void cut(ServerLevel level, java.util.UUID hole, BlockPos foot) {
		MinecraftServer server = level.getServer();
		Aphelia.of(server).cut(new Aphelia.Scar(hole, GlobalPos.of(level.dimension(), foot.immutable()), level.getGameTime()));
		WhiteHoles.tell(server, server.getPlayerList().getPlayers());
	}

	private static void tick(ServerLevel level) {
		if (level.players().isEmpty()) {
			return;
		}
		for (Aphelia.Scar scar : Aphelia.of(level.getServer()).scars()) {
			if (!scar.foot().dimension().equals(level.dimension()) || level.getGameTime() - scar.opened() < YOUNG) {
				continue;
			}
			Vec3 foot = Vec3.atBottomCenterOf(scar.foot().pos());
			Aphelia.Mouth mouth = Aphelia.of(level.getServer()).mouth(scar.hole());
			if (mouth != null && level.getGameTime() % PREPARED == 0 && level.players().stream().anyMatch(player -> player.position().closerThan(foot, CLOSE))) {
				WhiteHoles.prepare(level.getServer(), mouth);
			}
			for (ServerPlayer player : List.copyOf(level.players())) {
				double up = player.getY() - foot.y;
				if (player.level() == level && !player.isSpectator() && player.isAlive() && up > -player.getBbHeight() && up < HIGH && Math.hypot(player.getX() - foot.x, player.getZ() - foot.z) < WIDE) {
					Crossing.through(player, mouth, scar.foot());
				}
			}
		}
	}

	/** With a thread, by whoever looks at it from close enough. @return what to tell them, or null when they look at something else */
	public static @org.jspecify.annotations.Nullable Component sew(ServerPlayer player) {
		ServerLevel level = player.level();
		Vec3 eyes = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		for (Aphelia.Scar scar : Aphelia.of(level.getServer()).scars()) {
			if (!scar.foot().dimension().equals(level.dimension()) || !isAimedAt(eyes, look, Vec3.atBottomCenterOf(scar.foot().pos()))) {
				continue;
			}
			Ledger ledger = Ledgers.of(scar.hole());
			if (!player.mayBuild() || !level.mayInteract(player, scar.foot().pos())) {
				return Component.translatable("message.protostar.glove_protected");
			}
			if (ledger != null && !ledger.isEmpty()) {
				return Component.translatable("message.protostar.scar_open", ledger.waiting());
			}
			Aphelia.of(level.getServer()).sew(scar);
			WhiteHoles.tell(level.getServer(), level.getServer().getPlayerList().getPlayers());
			level.playSound(null, scar.foot().pos(), ModSounds.GATE_THREAD, SoundSource.BLOCKS, 1.4F, 0.6F);
			return Component.translatable("message.protostar.scar_sewn");
		}
		return null;
	}

	private static boolean isAimedAt(Vec3 eyes, Vec3 look, Vec3 foot) {
		for (double far = 0.5; far <= ARM; far += 0.25) {
			Vec3 point = eyes.add(look.scale(far));
			if (point.y > foot.y - 0.5 && point.y < foot.y + HIGH && Math.hypot(point.x - foot.x, point.z - foot.z) < AIMED) {
				return true;
			}
		}
		return false;
	}
}
