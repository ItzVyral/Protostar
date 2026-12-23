package fr.vyral.protostar.cinema;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.Protostar;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Those who are watching a cinematic. Their eyes are elsewhere: nothing can hurt them until they have them back, and one second
 * more. Only the server opens this shelter, for the length of the film at most: a player cannot ask for it.
 */
public final class Audience {
	/** The time to look around. */
	public static final int GRACE = 20;
	/** Nobody is taken from a fight or from a fall to look at the sky. */
	private static final int QUIET = 60;
	/** The films that a player has already seen. It is theirs: it follows them after a death. */
	private static final AttachmentType<List<String>> SEEN = AttachmentRegistry.create(Protostar.id("films"), builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());

	private record Seat(String film, long until, boolean leaving) {
	}

	private static final Map<UUID, Seat> SEATS = new HashMap<>();

	private Audience() {
	}

	public static void initialize() {
		CinemaPayloads.initialize();
		ServerPlayNetworking.registerGlobalReceiver(CinemaPayloads.Over.TYPE, (payload, context) -> leave(context.player(), payload.watched()));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(Audience::mayHurt);
		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> SEATS.remove(listener.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SEATS.clear());
	}

	/** Shows a film to those who are close and at peace. @param ticks how long it lasts at most */
	public static void invite(ServerLevel level, BlockPos anchor, String film, int ticks, double range) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.position().closerThan(Vec3.atCenterOf(anchor), range) && atPeace(player) && ServerPlayNetworking.canSend(player, CinemaPayloads.Show.TYPE)) {
				seat(player, film, ticks);
				ServerPlayNetworking.send(player, new CinemaPayloads.Show(film, anchor, !hasSeen(player, film)));
			}
		}
	}

	static boolean atPeace(ServerPlayer player) {
		boolean hurt = player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < QUIET;
		return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger() && !hurt && !player.isOnFire() && player.fallDistance < 3 && seated(player) == null;
	}

	static void seat(ServerPlayer player, String film, int ticks) {
		SEATS.put(player.getUUID(), new Seat(film, player.level().getGameTime() + ticks + GRACE, false));
	}

	static void leave(ServerPlayer player, boolean watched) {
		Seat seat = seated(player);
		if (seat == null || seat.leaving) {
			return;
		}
		if (watched && !hasSeen(player, seat.film)) {
			List<String> seen = new ArrayList<>(player.getAttachedOrElse(SEEN, List.of()));
			seen.add(seat.film);
			player.setAttached(SEEN, List.copyOf(seen));
		}
		SEATS.put(player.getUUID(), new Seat(seat.film, Math.min(seat.until, player.level().getGameTime() + GRACE), true));
	}

	public static boolean hasSeen(ServerPlayer player, String film) {
		return player.getAttachedOrElse(SEEN, List.of()).contains(film);
	}

	private static @Nullable Seat seated(LivingEntity entity) {
		Seat seat = SEATS.get(entity.getUUID());
		if (seat != null && entity.level().getGameTime() > seat.until) {
			SEATS.remove(entity.getUUID());
			return null;
		}
		return seat;
	}

	private static boolean mayHurt(LivingEntity entity, DamageSource source, float amount) {
		return SEATS.isEmpty() || seated(entity) == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
	}
}
