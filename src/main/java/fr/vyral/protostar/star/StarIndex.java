package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * The stars of a level, so that they still shine when nobody is near their anchor. Only the look is kept here: the
 * anchor holds the truth, and corrects this list as soon as it wakes up.
 */
public final class StarIndex extends SavedData {
	private static final Codec<StarIndex> CODEC = StarView.CODEC.listOf().optionalFieldOf("stars", List.of()).xmap(StarIndex::new, index -> List.copyOf(index.stars.values())).codec();
	private static final SavedDataType<StarIndex> TYPE = new SavedDataType<>(Protostar.id("stars"), StarIndex::new, CODEC, null);

	private static final int ORPHAN_INTERVAL = 40;

	private final Map<BlockPos, StarView> stars = new LinkedHashMap<>();

	public StarIndex() {
	}

	private StarIndex(List<StarView> saved) {
		// Nobody knows yet whether their rings are there: the anchors will say.
		saved.forEach(star -> stars.put(star.anchor(), asleep(star)));
	}

	private static StarView asleep(StarView star) {
		return with(star, star.phase(), star.since(), true);
	}

	private static StarView with(StarView star, StarPhase phase, long since, boolean asleep) {
		return new StarView(star.anchor(), star.name(), star.stage(), star.mass(), star.kelvin(), star.stability(), phase, since, star.seed(), star.pylons(), star.squeeze(), asleep, star.danger(), star.motion());
	}

	public static StarIndex of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public static void initialize() {
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> greet(listener.player));
		ServerTickEvents.END_LEVEL_TICK.register(StarIndex::tick);
		// Coming back to life may also change the dimension, without a word from the event below.
		ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> greet(after));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> greet(player));
	}

	private static void greet(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, StarPayloads.Sky.TYPE)) {
			ServerPlayNetworking.send(player, new StarPayloads.Sky(List.copyOf(of(player.level()).stars.values())));
		}
	}

	public Collection<StarView> stars() {
		return stars.values();
	}

	public @Nullable StarView at(BlockPos anchor) {
		return stars.get(anchor);
	}

	public static void put(ServerLevel level, StarView star) {
		StarIndex index = of(level);
		StarView before = index.stars.put(star.anchor(), star);
		if (!star.equals(before)) {
			index.setDirty();
			tell(level, new StarPayloads.Changed(star));
		}
	}

	public static void remove(ServerLevel level, BlockPos anchor) {
		StarIndex index = of(level);
		if (index.stars.remove(anchor) != null) {
			index.setDirty();
			tell(level, new StarPayloads.Gone(anchor));
		}
	}

	/** The last picture of a star that has just gone. It leaves the sky once its light is over. */
	public static void farewell(ServerLevel level, StarView last, StarPhase phase) {
		put(level, with(last, phase, level.getGameTime(), false));
	}

	/** Its anchor has vanished: nobody else will say goodbye. */
	public static void fade(ServerLevel level, BlockPos anchor) {
		StarView star = of(level).at(anchor);
		if (star != null && star.phase() == StarPhase.IGNITING) {
			remove(level, anchor);
		} else if (star != null && !leaving(star)) {
			farewell(level, star, StarPhase.FADING);
		}
	}

	/** The anchor is there, and holds nothing: what this list remembers is wrong. */
	public static void forget(ServerLevel level, BlockPos anchor) {
		StarView star = of(level).at(anchor);
		if (star != null && !leaving(star)) {
			remove(level, anchor);
		}
	}

	private static boolean leaving(StarView star) {
		return star.phase() == StarPhase.FADING || star.phase() == StarPhase.BURST || star.phase() == StarPhase.DEVOURING;
	}

	/** How long its last show takes, in ticks. A meal may be late: whoever leads it says when it is over. */
	private static long lasting(StarView star) {
		return switch (star.phase()) {
			case BURST -> Collapse.fuse(star.stage()) + Collapse.burstTicks(StarFury.of(star));
			case DEVOURING -> 2L * Collapse.devourTicks(StarFury.of(star));
			default -> Collapse.FADING_TICKS;
		};
	}

	private static void tick(ServerLevel level) {
		StarIndex index = level.getDataStorage().get(TYPE);
		if (index == null || index.stars.isEmpty()) {
			return;
		}
		for (StarView star : List.copyOf(index.stars.values())) {
			long age = level.getGameTime() - star.since();
			boolean over = leaving(star) && (age < 0 || age > lasting(star));
			boolean orphan = !leaving(star) && level.getGameTime() % ORPHAN_INTERVAL == 0 && Cluster.isPresent(level, star.anchor()) && !level.getBlockState(star.anchor()).is(ModBlocks.STAR_ANCHOR);
			if (over || orphan) {
				remove(level, star.anchor());
			}
		}
	}

	public static void tell(ServerLevel level, CustomPacketPayload payload) {
		for (ServerPlayer player : PlayerLookup.level(level)) {
			if (ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
