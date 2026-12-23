package fr.vyral.protostar.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gate.Panorama;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Quietly keeps the great moments of each player, in their own file of the save: nobody else is ever told. A moment is
 * written down at once, and its picture is drawn in the next seconds, one picture at a time for the whole server.
 */
public final class Memories {
	private static final int VERSION = 1;
	private static final long DAY = 24_000;
	private static final double FRIENDS = 32;
	/** A flight is worth remembering from this height on, and may still climb while it is being drawn. */
	private static final int REAL_FLIGHT = 6;
	/** The land around somebody who has just arrived takes a moment to come. After that, it is drawn as it is. */
	private static final int PATIENCE = 200;
	private static final int NIGHT_INTERVAL = 100;
	private static final double UNDER_A_STAR = 96;

	/** All that is kept of one player. {@code creepers}: how many they have thrown in all. */
	public record Album(Map<Moment, Memory> kept, int creepers) {
		static final Album EMPTY = new Album(Map.of(), 0);
		/** A moment that this version does not know is left out, and never loses the others. */
		static final Codec<Album> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.INT.optionalFieldOf("version", VERSION).forGetter(album -> VERSION),
				Codec.unboundedMap(Codec.STRING, Memory.CODEC).optionalFieldOf("moments", Map.of()).forGetter(Album::named),
				Codec.INT.optionalFieldOf("creepers", 0).forGetter(Album::creepers)
		).apply(fields, (version, named, creepers) -> new Album(known(named), creepers)));

		private Map<String, Memory> named() {
			Map<String, Memory> named = new java.util.LinkedHashMap<>();
			kept.forEach((moment, memory) -> named.put(moment.id(), memory));
			return named;
		}

		private static Map<Moment, Memory> known(Map<String, Memory> named) {
			Map<Moment, Memory> known = new EnumMap<>(Moment.class);
			named.forEach((id, memory) -> {
				Moment moment = Moment.byId(id);
				if (moment != null) {
					known.put(moment, memory);
				}
			});
			return Collections.unmodifiableMap(known);
		}

		Album with(Moment moment, Memory memory) {
			Map<Moment, Memory> more = new EnumMap<>(Moment.class);
			more.putAll(kept);
			more.put(moment, memory);
			return new Album(Collections.unmodifiableMap(more), creepers);
		}
	}

	/** Goes with the player through death, and is never sent to anybody. */
	private static final AttachmentType<Album> ALBUM = AttachmentRegistry.create(Protostar.id("memories"), builder -> builder.persistent(Album.CODEC).copyOnDeath());

	private static final class Drawing {
		private final UUID owner;
		private final Moment moment;
		private final ServerLevel level;
		private final Vec3 eye;
		private final Panorama panorama;
		private int waited;
		private boolean started;

		private Drawing(ServerPlayer player, Moment moment) {
			owner = player.getUUID();
			this.moment = moment;
			level = player.level();
			eye = player.getEyePosition();
			panorama = new Panorama(level, eye, (pos, state, from) -> false);
		}

		private boolean landed() {
			int reach = SectionPos.blockToSectionCoord(Panorama.REACH);
			int x = SectionPos.blockToSectionCoord(eye.x);
			int z = SectionPos.blockToSectionCoord(eye.z);
			for (int away = -reach; away <= reach; away++) {
				if (!level.hasChunk(x + away, z - reach) || !level.hasChunk(x + away, z + reach) || !level.hasChunk(x - reach, z + away) || !level.hasChunk(x + reach, z + away) || !level.hasChunk(x + away, z)) {
					return false;
				}
			}
			return true;
		}
	}

	private static final Deque<Drawing> DRAWINGS = new ArrayDeque<>();

	private Memories() {
	}

	public static void initialize() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			// Only the very first time: somebody who has already played here has had another first morning.
			if (player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) == 0) {
				keep(player, Moment.ARRIVAL, 0);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.getPlayer().getUUID()));
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (victim instanceof ServerPlayer player) {
				keep(player, Moment.DEATH, 0);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Memories::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> DRAWINGS.clear());
	}

	public static Album of(ServerPlayer player) {
		return player.getAttachedOrElse(ALBUM, Album.EMPTY);
	}

	/** Everything remarkable that the mod notices goes through here, some of it every tick. */
	public static void heard(ServerPlayer player, String event) {
		Moment moment = Moment.of(event);
		if (moment == null || !ProtostarConfig.get().memories()) {
			return;
		}
		if (moment == Moment.CREEPER && !(player instanceof FakePlayer)) {
			Album album = of(player);
			player.setAttached(ALBUM, new Album(album.kept, album.creepers + 1));
		}
		if (moment == Moment.FLIGHT) {
			climb(player);
		} else {
			keep(player, moment, 0);
		}
	}

	private static void climb(ServerPlayer player) {
		Memory flight = of(player).kept.get(Moment.FLIGHT);
		if (flight != null && flight.picture().length > 0) {
			return;
		}
		int high = (int) player.getY() - player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
		if (flight == null || !drawing(player.getUUID(), Moment.FLIGHT)) {
			if (high >= REAL_FLIGHT) {
				keep(player, Moment.FLIGHT, high);
			}
		} else if (high > flight.number()) {
			player.setAttached(ALBUM, of(player).with(Moment.FLIGHT, flight.withNumber(high)));
		}
	}

	/** Written once. Only a moment whose picture could not be finished may come again. */
	private static void keep(ServerPlayer player, Moment moment, int number) {
		if (!ProtostarConfig.get().memories() || player instanceof FakePlayer || player.isSpectator()) {
			return;
		}
		Memory before = of(player).kept.get(moment);
		if (before != null && before.picture().length > 0 || drawing(player.getUUID(), moment)) {
			return;
		}
		ServerLevel level = player.level();
		List<Memory.Figure> friends = level.players().stream().filter(friend -> friend != player && !friend.isSpectator() && friend.position().closerThan(player.position(), FRIENDS)).map(friend -> {
			Vec3 from = friend.position().subtract(player.position());
			return new Memory.Figure(friend.getUUID(), friend.getGameProfile().name(), (float) from.x, (float) from.y, (float) from.z, friend.getYRot(), friend.getPose().getSerializedName());
		}).toList();
		Memory memory = new Memory(level.getOverworldClockTime() / DAY + 1, level.dimension().identifier().toString(), player.blockPosition(), number, friends, new byte[0], 0, 0, 0);
		player.setAttached(ALBUM, of(player).with(moment, memory));
		DRAWINGS.add(new Drawing(player, moment));
	}

	private static boolean drawing(UUID owner, Moment moment) {
		return DRAWINGS.stream().anyMatch(drawing -> drawing.moment == moment && drawing.owner.equals(owner));
	}

	/** For the tests, where a crowd of players waits for its pictures: those of this one come before the others. */
	static void first(ServerPlayer player) {
		List<Drawing> own = DRAWINGS.stream().filter(drawing -> drawing.owner.equals(player.getUUID())).toList();
		DRAWINGS.removeAll(own);
		own.reversed().forEach(DRAWINGS::addFirst);
	}

	private static void forget(UUID owner) {
		DRAWINGS.removeIf(drawing -> drawing.owner.equals(owner));
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % NIGHT_INTERVAL == 0 && ProtostarConfig.get().memories()) {
			server.getPlayerList().getPlayers().forEach(Memories::night);
		}
		Drawing drawing = next();
		if (drawing == null || !drawing.panorama.draw(Panorama.RAYS)) {
			return;
		}
		DRAWINGS.remove(drawing);
		// Asked again: whoever died in the meantime is another body with the same album.
		ServerPlayer owner = server.getPlayerList().getPlayer(drawing.owner);
		Memory memory = owner == null ? null : of(owner).kept.get(drawing.moment);
		if (memory != null) {
			owner.setAttached(ALBUM, of(owner).with(drawing.moment, memory.withPicture(drawing.panorama)));
		}
	}

	/** The one that has begun, or the first one whose land is there. Those that wait for theirs do not hold up the others. */
	private static @Nullable Drawing next() {
		Drawing tired = null;
		for (Drawing drawing : DRAWINGS) {
			if (drawing.started || drawing.landed()) {
				drawing.started = true;
				return drawing;
			}
			if (++drawing.waited > PATIENCE && tired == null) {
				tired = drawing;
			}
		}
		if (tired != null) {
			tired.started = true;
		}
		return tired;
	}

	/** The first night spent outside under a star that burns. */
	private static void night(ServerPlayer player) {
		ServerLevel level = player.level();
		Memory before = of(player).kept.get(Moment.NIGHT);
		if (before != null && before.picture().length > 0 || !level.isDarkOutside()) {
			return;
		}
		for (StarView star : StarIndex.of(level).stars()) {
			if (star.phase().alight() && star.stage() != StarStage.BLACK_HOLE && star.centre().closerThan(player.position(), UNDER_A_STAR + star.radius()) && level.canSeeSky(player.blockPosition().above())) {
				keep(player, Moment.NIGHT, 0);
				return;
			}
		}
	}
}
