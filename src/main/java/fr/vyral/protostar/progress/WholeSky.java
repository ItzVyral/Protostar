package fr.vyral.protostar.progress;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarView;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * The end of the mod: when every point of the Observatory is lit, the sky itself is waiting outside. The show only starts
 * under the open sky of a world that has stars, and it waits for as long as it takes. Seen once, or skipped, it leaves
 * the constellations up there for good.
 */
public final class WholeSky {
	/** Every tier, in order: the names of the constellations. */
	public static final List<String> TIERS = List.of("spark", "pressure", "magnetism", "plasma", "ignition", "stellar", "cataclysm", "singularity");
	/** A figure that nobody speaks of: it only appears once its first point is lit, and the whole sky does without it. */
	public static final String SECRET = "quasar";
	public static final Identifier ID = Protostar.id("whole_sky");
	/** Its two halves: every point is lit, and the show was seen. */
	public static final String LIT = "lit";
	public static final String SEEN = "seen";
	/** The whole show, in ticks: one minute. */
	public static final int TICKS = 1_200;
	/** Sneaking only counts after this, or somebody who was already sneaking would see nothing. */
	private static final int LEAST = 30;
	private static final int INTERVAL = 100;
	private static final int REMINDER = 1_200;

	/** @param hours how long this player has played, 0 to stop the show at once */
	public record Show(boolean start, int hours, String star) implements CustomPacketPayload {
		public static final Type<Show> TYPE = new Type<>(Protostar.id("whole_sky"));
		public static final StreamCodec<ByteBuf, Show> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Show::start, ByteBufCodecs.VAR_INT, Show::hours, ByteBufCodecs.stringUtf8(StarView.LONGEST_NAME), Show::star, Show::new);

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** @param stood seen standing since the start: only then does a sneak count */
	private record Watch(int ticks, boolean stood) {
	}

	/** Who is watching right now. */
	private static final Map<UUID, Watch> WATCHING = new HashMap<>();
	private static final Map<UUID, Integer> REMINDED = new HashMap<>();

	private WholeSky() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(WholeSky::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WATCHING.clear();
			REMINDED.clear();
		});
		// Whoever leaves in the middle sees it again from the start.
		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
			WATCHING.remove(listener.player.getUUID());
			REMINDED.remove(listener.player.getUUID());
		});
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
			Watch watched = WATCHING.get(player.getUUID());
			if (watched != null) {
				watch(server, player, watched);
			} else if ((server.getTickCount() + player.getId()) % INTERVAL == 0) {
				look(server, player);
			}
		}
	}

	private static void watch(MinecraftServer server, ServerPlayer player, Watch watched) {
		// Dead, or gone to a world without this sky: nothing was seen, and it plays again later.
		if (!player.isAlive() || player.level().dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) {
			WATCHING.remove(player.getUUID());
			ServerPlayNetworking.send(player, new Show(false, 0, ""));
			return;
		}
		int ticks = watched.ticks + 1;
		boolean skipped = watched.stood && ticks > LEAST && player.isShiftKeyDown();
		if (!skipped && ticks < TICKS) {
			WATCHING.put(player.getUUID(), new Watch(ticks, watched.stood || !player.isShiftKeyDown()));
			return;
		}
		WATCHING.remove(player.getUUID());
		if (skipped) {
			ServerPlayNetworking.send(player, new Show(false, 0, ""));
		}
		AdvancementHolder whole = server.getAdvancements().get(ID);
		if (whole != null) {
			player.getAdvancements().award(whole, SEEN);
		}
	}

	private static void look(MinecraftServer server, ServerPlayer player) {
		AdvancementHolder whole = server.getAdvancements().get(ID);
		if (whole == null || player.isSpectator() || !player.isAlive() || player.getAdvancements().getOrStartProgress(whole).isDone()) {
			return;
		}
		var lit = player.getAdvancements().getOrStartProgress(whole).getCriterion(LIT);
		if (lit == null || !lit.isDone()) {
			if (!allLit(server, player)) {
				return;
			}
			player.getAdvancements().award(whole, LIT);
		}
		if (underTheSky(player)) {
			REMINDED.remove(player.getUUID());
			start(player);
		} else if (REMINDED.getOrDefault(player.getUUID(), 0) <= server.getTickCount()) {
			REMINDED.put(player.getUUID(), server.getTickCount() + REMINDER);
			player.sendSystemMessage(Component.translatable("message.protostar.whole_sky").withStyle(ChatFormatting.GOLD));
		}
	}

	/** Every point of every constellation. Whatever a pack removes is not asked for. */
	public static boolean allLit(MinecraftServer server, ServerPlayer player) {
		int points = 0;
		for (AdvancementHolder star : server.getAdvancements().getAllAdvancements()) {
			String path = star.id().getPath();
			int slash = path.indexOf('/');
			if (!star.id().getNamespace().equals(Protostar.MOD_ID) || slash < 0 || !TIERS.contains(path.substring(0, slash))) {
				continue;
			}
			points++;
			if (!player.getAdvancements().getOrStartProgress(star).isDone()) {
				return false;
			}
		}
		return points > 0;
	}

	private static boolean underTheSky(ServerPlayer player) {
		return player.level().dimensionType().skybox() == DimensionType.Skybox.OVERWORLD && player.level().canSeeSky(player.blockPosition().above());
	}

	/** For the command and the tests too. */
	public static void start(ServerPlayer player) {
		WATCHING.put(player.getUUID(), new Watch(0, !player.isShiftKeyDown()));
		String name = StarIndex.of(player.level()).stars().stream().filter(star -> star.phase().alight() && !star.name().isEmpty())
				.min(java.util.Comparator.comparingDouble(star -> star.anchor().distSqr(player.blockPosition()))).map(StarView::name).orElse("");
		int hours = Math.max(1, player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 72_000);
		ServerPlayNetworking.send(player, new Show(true, hours, name));
	}

	public static boolean watching(ServerPlayer player) {
		return WATCHING.containsKey(player.getUUID());
	}
}
