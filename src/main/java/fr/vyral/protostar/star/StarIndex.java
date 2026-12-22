package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.Protostar;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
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

	private final Map<BlockPos, StarView> stars = new LinkedHashMap<>();

	public StarIndex() {
	}

	private StarIndex(List<StarView> saved) {
		// Nobody knows yet whether their rings are there: the anchors will say.
		saved.forEach(star -> stars.put(star.anchor(), asleep(star)));
	}

	private static StarView asleep(StarView star) {
		return new StarView(star.anchor(), star.name(), star.stage(), star.mass(), star.kelvin(), star.stability(), star.phase(), star.since(), star.seed(), star.pylons(), star.squeeze(), true);
	}

	public static StarIndex of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public static void initialize() {
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> greet(listener.player));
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

	public static void tell(ServerLevel level, CustomPacketPayload payload) {
		for (ServerPlayer player : PlayerLookup.level(level)) {
			if (ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
