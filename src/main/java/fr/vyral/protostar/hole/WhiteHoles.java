package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.star.DugPayload;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The white holes give back everything that their black ones ate: who was alive first, floating down, then what holds something,
 * which flies and is a block again where it falls, then loose things, packed in barrels, and at last the ground itself, which
 * becomes mountains. A little every tick, and only when the meal is over, unless somebody is there to see it.
 */
public final class WhiteHoles {
	private static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Protostar.id("aphelia"), new TicketType(60, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
	private static final int RENEWAL = 20;
	private static final long BUDGET_NANOS = 3_000_000;
	/** Around a mouth, in chunks: where things fall. */
	private static final int LANDING = 4;
	private static final int MOST_FLYING = 40;
	private static final int ROW = 512;
	/** Chunks of mountains that are awake at the same time. */
	private static final int AWAKE = 4;
	private static final double SEEN = 200;
	private static final double SPREAD = 3.3;
	/** All of them stand in the chunks around the mouth. */
	private static final int SPOTS = 450;
	private static final double GRAVITY = 0.05;
	private static final double DRAG = 0.98;
	private static final int STUCK = 600;
	private static final int SAVE_AFTER = 40;
	/** When nothing has come out for this long, and nobody is there, that world may sleep again. It is asked again this often, for this long. */
	private static final int PATIENCE = 2_400;
	private static final int ASKED_AGAIN = 12_000;
	private static final int ASKED_FOR = 200;
	/** Three days without anything to give back. */
	private static final long CLOSES = 72_000;
	private static final double ALONE = 128;
	private static final int ORPHANS = 200;
	private static final int MOST_AT_ONCE = 60_000;

	/** Something in the air. It is still in the ledger: only its picture flies. */
	private record Falling(List<Long> things, BlockPos to, long at) {
	}

	private record Work(ChunkPos chunk, List<BlockPos> places) {
	}

	/** What a white hole is doing. Nothing of it is saved: it can always be found again. */
	private static final class Spout {
		/** In the air, or impossible to read today. */
		private final Set<Long> flying = new HashSet<>();
		private final Deque<Falling> falling = new ArrayDeque<>();
		private int spot;
		private @Nullable Work work;
		private int used;
		private int shown;
		private final List<List<ChunkPos>> rounds = new ArrayList<>();
		private int idle;
		private int clock;
	}

	private static final Map<UUID, Spout> SPOUTS = new HashMap<>();
	/** For the tests: these keep everything, so that it can be counted. */
	static final Set<UUID> SHUT = new HashSet<>();
	/** Whether a black hole is still eating: said by whoever feeds the ledgers. */
	private static Predicate<UUID> eating = hole -> false;

	private WhiteHoles() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(ApheliaPayload.TYPE, ApheliaPayload.CODEC);
		Crossing.initialize();
		Scars.initialize();
		ServerTickEvents.END_SERVER_TICK.register(WhiteHoles::tick);
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> tell(server, List.of(listener.player)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SPOUTS.clear());
	}

	/** Everything between two corners goes in, and comes out in Aphélie. @return how many things, or -1 when it is too big or when nothing can be written */
	public static long swallow(ServerLevel level, BlockPos from, BlockPos to) {
		AABB box = AABB.encapsulatingFullBlocks(from, to);
		if (box.getXsize() * box.getYsize() * box.getZsize() > MOST_AT_ONCE) {
			return -1;
		}
		MinecraftServer server = level.getServer();
		UUID hole = UUID.randomUUID();
		Ledger ledger = Ledgers.start(server, hole, new Ledgers.Place(level.dimension(), Aphelion.LEVEL));
		if (ledger == null) {
			return -1;
		}
		for (Entity entity : level.getEntities((Entity) null, box, entity -> !(entity instanceof Player) && !entity.isPassenger())) {
			Swallow.entity(level, ledger, hole, entity);
		}
		Map<ChunkPos, List<BlockPos>> plain = new HashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || state.getDestroySpeed(level, pos) < 0) {
				continue;
			}
			if (Swallow.isSteam(state)) {
				Swallow.remove(level, pos.immutable(), Block.UPDATE_CLIENTS);
			} else if (Swallow.isPlain(state)) {
				plain.computeIfAbsent(ChunkPos.containing(pos), chunk -> new ArrayList<>()).add(pos.immutable());
			} else {
				Swallow.whole(level, ledger, hole, pos.immutable(), Block.UPDATE_CLIENTS);
			}
		}
		plain.forEach((chunk, places) -> Swallow.plain(level, ledger, hole, level.getChunk(chunk.x(), chunk.z()), places, Block.UPDATE_CLIENTS));
		Aphelia aphelia = Aphelia.of(server);
		Aphelia.Mouth mouth = aphelia.open(server, hole, level.getRandom().nextInt(), null);
		aphelia.put(mouth.left(server.overworld().getGameTime()));
		tell(server, server.getPlayerList().getPlayers());
		return ledger.waiting();
	}

	/** The name of a hole: the same for everybody who asks, as long as it lives, and never that of another one. */
	public static UUID nameOf(ServerLevel level, BlockPos anchor, int seed) {
		return UUID.nameUUIDFromBytes((level.dimension().identifier() + " " + anchor.asLong() + " " + seed).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	/** Every black hole has its white one, from its first moment on. Holes that were born before there were any get theirs when they wake up. */
	public static Aphelia.Mouth open(ServerLevel level, BlockPos anchor, int seed) {
		Aphelia aphelia = Aphelia.of(level.getServer());
		UUID hole = nameOf(level, anchor, seed);
		Aphelia.Mouth known = aphelia.mouth(hole);
		if (known != null && known.origin().isPresent()) {
			return known;
		}
		if (known != null) {
			// It was opened again without knowing whose it was, see orphans.
			Aphelia.Mouth found = new Aphelia.Mouth(hole, known.slot(), seed, known.opened(), -1, known.cursor(), Optional.of(GlobalPos.of(level.dimension(), anchor.immutable())));
			aphelia.put(found);
			tell(level.getServer(), level.getServer().getPlayerList().getPlayers());
			return found;
		}
		Aphelia.Mouth opened = aphelia.open(level.getServer(), hole, seed, GlobalPos.of(level.dimension(), anchor.immutable()));
		tell(level.getServer(), level.getServer().getPlayerList().getPlayers());
		return opened;
	}

	/** Its ledger, a new one if it never ate anything that lives. @return null when nothing can be written */
	public static @Nullable Ledger ledger(ServerLevel level, UUID hole) {
		return Ledgers.start(level.getServer(), hole, new Ledgers.Place(level.dimension(), Aphelion.LEVEL));
	}

	/** A creature went through. @return whether it is gone from here */
	public static boolean swallow(ServerLevel level, Ledger ledger, UUID hole, Entity entity) {
		return Swallow.entity(level, ledger, hole, entity);
	}

	/** Somebody is close to a hole: the place where they may fall wakes up beforehand. */
	public static void prepare(MinecraftServer server, Aphelia.Mouth mouth) {
		ServerLevel level = Aphelion.level(server);
		if (level != null) {
			level.getChunkSource().addTicketWithRadius(TICKET, ChunkPos.containing(BlockPos.containing(Aphelia.exit(mouth.slot()))), 3);
		}
	}

	/** Whether its black hole is still somewhere, awake, asleep or eating. */
	private static boolean hasGone(MinecraftServer server, Aphelia.Mouth mouth) {
		GlobalPos origin = mouth.origin().orElse(null);
		ServerLevel level = origin == null ? null : server.getLevel(origin.dimension());
		if (level == null) {
			return true;
		}
		StarView star = StarIndex.of(level).at(origin.pos());
		return star == null || star.seed() != mouth.seed() || star.stage() != StarStage.BLACK_HOLE && star.motion().next() != StarStage.BLACK_HOLE;
	}

	static void eatingIs(Predicate<UUID> said) {
		eating = said;
	}

	private static void tick(MinecraftServer server) {
		Aphelia aphelia = Aphelia.of(server);
		ServerLevel level = Aphelion.level(server);
		if (level != null && server.overworld().getGameTime() % ORPHANS == 0) {
			orphans(server, aphelia);
		}
		if (level == null || aphelia.mouths().isEmpty()) {
			return;
		}
		boolean seen = level.players().stream().anyMatch(player -> player.position().closerThan(Vec3.atCenterOf(Aphelion.MIDDLE), SEEN));
		for (Aphelia.Mouth mouth : aphelia.mouths()) {
			Ledger ledger = Ledgers.of(mouth.hole());
			boolean empty = ledger == null || ledger.isEmpty();
			if (empty) {
				rest(server, level, aphelia, mouth);
			} else if (Ledgers.isReady(mouth.hole()) && !SHUT.contains(mouth.hole()) && ledger.waiting() > 0 && (seen || !eating.test(mouth.hole()))) {
				Spout spout = SPOUTS.get(mouth.hole());
				if (spout == null) {
					SPOUTS.put(mouth.hole(), spout = new Spout());
					tell(server, server.getPlayerList().getPlayers());
				}
				if (!seen && spout.idle >= PATIENCE && spout.idle % ASKED_AGAIN >= ASKED_FOR) {
					// What is left has no room, or no meaning today: not a reason to keep a whole world awake.
					spout.idle++;
					continue;
				}
				flow(level, aphelia, mouth, ledger, spout);
			}
		}
	}

	/** The game saves the list of the mouths far less often than a ledger is written: after a crash, some things may wait for a mouth that nobody remembers. */
	private static void orphans(MinecraftServer server, Aphelia aphelia) {
		for (UUID hole : Ledgers.all()) {
			if (!Ledgers.of(hole).isEmpty() && aphelia.mouth(hole) == null) {
				aphelia.put(aphelia.open(server, hole, hole.hashCode(), null).left(server.overworld().getGameTime()));
				tell(server, server.getPlayerList().getPlayers());
			}
		}
	}

	/** Nothing to give back. A mouth whose hole has gone closes in the end, never in front of somebody, and one of them always stays. */
	private static void rest(MinecraftServer server, ServerLevel level, Aphelia aphelia, Aphelia.Mouth mouth) {
		if (SPOUTS.remove(mouth.hole()) != null) {
			tell(server, server.getPlayerList().getPlayers());
		}
		long now = server.overworld().getGameTime();
		if (mouth.alone() < 0 && now % 200 == 0 && !eating.test(mouth.hole()) && hasGone(server, mouth)) {
			aphelia.put(mouth.left(now));
			return;
		}
		if (mouth.alone() < 0 || now % 200 != 0 || now - Math.max(mouth.alone(), mouth.opened()) < CLOSES || aphelia.mouths().size() < 2) {
			return;
		}
		Vec3 exit = Aphelia.exit(mouth.slot());
		if (level.players().stream().noneMatch(player -> player.position().closerThan(exit, ALONE))) {
			Ledgers.retire(mouth.hole());
			aphelia.close(mouth);
			tell(server, server.getPlayerList().getPlayers());
		}
	}

	/** Tells players which ways lead to Aphélie, what is open above it, and where it can be left. */
	public static void tell(MinecraftServer server, List<ServerPlayer> players) {
		Aphelia aphelia = Aphelia.of(server);
		ServerLevel level = Aphelion.level(server);
		if (level == null) {
			return;
		}
		ApheliaPayload payload = new ApheliaPayload(Rift.foot(level), aphelia.mouths().stream().map(mouth -> new ApheliaPayload.Mouth(mouth.slot(), mouth.seed(), mouth.opened(), SPOUTS.containsKey(mouth.hole()))).toList(),
				aphelia.scars().stream().map(scar -> new ApheliaPayload.Scar(scar.foot(), scar.opened())).toList());
		for (ServerPlayer player : players) {
			if (ServerPlayNetworking.canSend(player, ApheliaPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	// ---- One mouth, one tick

	static void flow(ServerLevel level, Aphelia aphelia, Aphelia.Mouth mouth, Ledger ledger, Spout spout) {
		long end = System.nanoTime() + BUDGET_NANOS;
		Vec3 exit = Aphelia.exit(mouth.slot());
		BlockPos under = BlockPos.containing(exit.x, Aphelion.MIDDLE.getY(), exit.z);
		if (spout.clock++ % RENEWAL == 0) {
			level.getChunkSource().addTicketWithRadius(TICKET, ChunkPos.containing(under), LANDING + 1);
		}
		if (!isAwake(level, ChunkPos.containing(under))) {
			// Asked for, never waited for.
			return;
		}
		boolean moved = creature(level, ledger, exit, under, spout);
		moved |= settle(level, ledger, mouth.hole(), spout);
		if (spout.falling.size() < MOST_FLYING) {
			moved |= fling(level, ledger, exit, under, spout);
		}
		if (ledger.waiting(thing -> !thing.strange && !spout.flying.contains(thing.id)).isEmpty()) {
			moved |= build(level, aphelia, mouth, ledger, spout, end);
		}
		if (spout.idle % SAVE_AFTER == SAVE_AFTER - 1 && !eating.test(mouth.hole())) {
			Ledgers.saveSource(level.getServer(), mouth.hole());
		}
		spout.idle = moved || !spout.falling.isEmpty() ? 0 : spout.idle + 1;
		if (spout.idle > 0 && spout.idle % STUCK == 0 && ledger.waitsForRoom()) {
			for (ServerPlayer player : level.players()) {
				if (player.position().closerThan(exit, ALONE)) {
					player.sendOverlayMessage(Component.translatable("message.protostar.white_hole_full", ledger.waiting()));
				}
			}
			spout.spot = 0;
		}
	}

	private static boolean isAwake(ServerLevel level, ChunkPos middle) {
		for (int x = -LANDING; x <= LANDING; x++) {
			for (int z = -LANDING; z <= LANDING; z++) {
				if (level.getChunkSource().getChunkNow(middle.x() + x, middle.z() + z) == null) {
					return false;
				}
			}
		}
		return level.areEntitiesLoaded(middle.pack());
	}

	/** One each tick. Whoever breathes comes down slowly, the rest is set on the ground. */
	private static boolean creature(ServerLevel level, Ledger ledger, Vec3 exit, BlockPos under, Spout spout) {
		for (Ledger.Thing thing : ledger.waiting(thing -> thing.settled && thing.uuid != null && !thing.loose && !spout.flying.contains(thing.id))) {
			double turn = level.getRandom().nextDouble() * Math.PI * 2;
			Vec3 speed = new Vec3(Math.cos(turn), 0.1, Math.sin(turn)).scale(0.25 + 0.3 * level.getRandom().nextDouble());
			Entity entity = GiveBack.entity(level, ledger, thing, exit, speed);
			if (entity == null) {
				spout.flying.add(thing.id);
				return false;
			}
			boolean floats = false;
			for (Entity each : entity.getSelfAndPassengers().toList()) {
				if (each instanceof LivingEntity living) {
					living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false));
					floats |= each == entity;
				}
			}
			if (!floats) {
				BlockPos spot = spot(level, under, spout);
				entity.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, entity.getYRot(), entity.getXRot());
				entity.setDeltaMovement(Vec3.ZERO);
			}
			return true;
		}
		return false;
	}

	/** Things that hold something, then barrels full of loose items: a picture of them leaves, and they stay in the ledger until it falls. */
	private static boolean fling(ServerLevel level, Ledger ledger, Vec3 exit, BlockPos under, Spout spout) {
		for (Ledger.Thing thing : ledger.waiting(thing -> thing.settled && thing.uuid == null && !thing.strange && !spout.flying.contains(thing.id))) {
			spout.flying.add(thing.id);
			try {
				BlockState state = ledger.cells(thing).getFirst().state();
				if (state != null) {
					throwPicture(level, state, exit, spot(level, under, spout), List.of(thing.id), spout);
					return true;
				}
			} catch (IOException | RuntimeException wrong) {
				Protostar.LOGGER.error("The number {} of {} cannot be read: it stays there", thing.id, ledger.file(), wrong);
			}
		}
		List<Long> crate = new ArrayList<>();
		for (Ledger.Thing thing : ledger.waiting(thing -> thing.settled && thing.loose && !spout.flying.contains(thing.id))) {
			if (crate.size() == GiveBack.CRATE) {
				break;
			}
			spout.flying.add(thing.id);
			if (!GiveBack.item(level, ledger, thing).isEmpty()) {
				crate.add(thing.id);
			}
		}
		if (crate.isEmpty()) {
			return false;
		}
		throwPicture(level, Blocks.BARREL.defaultBlockState(), exit, spot(level, under, spout), crate, spout);
		return true;
	}

	/** So that it falls exactly there: up first, then down, with the weight and the wind of a flying block. */
	private static void throwPicture(ServerLevel level, BlockState state, Vec3 exit, BlockPos to, List<Long> things, Spout spout) {
		double rise = 0.3 + 0.35 * level.getRandom().nextDouble();
		double high = exit.y;
		double speed = rise;
		int ticks = 0;
		while (high > to.getY() && ticks < 400) {
			speed -= GRAVITY;
			high += speed;
			speed *= DRAG;
			ticks++;
		}
		double run = (1 - Math.pow(DRAG, ticks)) / (1 - DRAG);
		LiftedBlockEntity.picture(level, state, exit, new Vec3((to.getX() + 0.5 - exit.x) / run, rise, (to.getZ() + 0.5 - exit.z) / run), ticks);
		spout.falling.add(new Falling(things, to, level.getGameTime() + ticks));
	}

	private static boolean settle(ServerLevel level, Ledger ledger, UUID hole, Spout spout) {
		boolean moved = false;
		long now = level.getGameTime();
		for (Falling fallen : List.copyOf(spout.falling)) {
			if (fallen.at > now) {
				continue;
			}
			spout.falling.remove(fallen);
			spout.flying.removeAll(fallen.things);
			List<Ledger.Thing> things = fallen.things.stream().map(ledger::thing).filter(thing -> thing != null && thing.step == Ledger.Step.WAITING).toList();
			if (things.isEmpty()) {
				continue;
			}
			// The land may have changed while it flew: a little further is as good.
			for (BlockPos spot : BlockPos.withinManhattan(top(level, fallen.to), 3)) {
				boolean done = things.getFirst().uuid == null ? GiveBack.whole(level, ledger, hole, things.getFirst(), spot.immutable()) : GiveBack.crate(level, ledger, hole, things, spot.immutable()) > 0;
				if (done) {
					BlockState landed = level.getBlockState(spot);
					level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, spot, Block.getId(landed));
					moved = true;
					break;
				}
				if (things.getFirst().strange) {
					break;
				}
			}
		}
		return moved;
	}

	/** The next place around the foot of the mouth, like the seeds of a sunflower. Once they are all taken, things pile up. */
	private static BlockPos spot(ServerLevel level, BlockPos under, Spout spout) {
		int index = spout.spot++ % SPOTS;
		double out = 4 + SPREAD * Math.sqrt(index * 0.7);
		double turn = index * 2.39996;
		return top(level, under.offset((int) Math.round(Math.cos(turn) * out), 0, (int) Math.round(Math.sin(turn) * out)));
	}

	private static BlockPos top(ServerLevel level, BlockPos pos) {
		return pos.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
	}

	// ---- The mountains

	private static boolean build(ServerLevel level, Aphelia aphelia, Aphelia.Mouth mouth, Ledger ledger, Spout spout, long end) {
		if (ledger.plainWaiting() == 0) {
			show(level, spout);
			return false;
		}
		boolean moved = false;
		do {
			Aphelia.Mouth now = aphelia.mouth(mouth.hole());
			if (spout.work == null && !open(level, aphelia, now, spout)) {
				return moved;
			}
			if (spout.work == null) {
				continue;
			}
			long[] row = ledger.plainRow(0, Math.min(ROW, spout.work.places.size() - spout.used));
			if (row == null || !ledger.isSettled(row[0])) {
				break;
			}
			List<BlockPos> places = spout.work.places.subList(spout.used, spout.used + (int) (row[1] - row[0] + 1));
			if (places.stream().allMatch(place -> GiveBack.isFree(level, place))) {
				if (!GiveBack.plain(level, ledger, mouth.hole(), row[0], places, 0)) {
					return moved;
				}
				moved = true;
				spout.used += places.size();
			} else {
				// Somebody has built there since: everything else goes on.
				spout.work = new Work(spout.work.chunk, spout.work.places.subList(spout.used, spout.work.places.size()).stream().filter(place -> GiveBack.isFree(level, place)).toList());
				spout.used = 0;
				spout.shown = 0;
			}
			if (spout.used >= spout.work.places.size()) {
				show(level, spout);
				spout.work = null;
				aphelia.put(now.further());
			}
		} while (System.nanoTime() < end);
		if (spout.clock % RENEWAL == 0) {
			show(level, spout);
		}
		return moved;
	}

	/** Wakes up the next chunks, and measures the first of them. @return false when it still sleeps */
	private static boolean open(ServerLevel level, Aphelia aphelia, Aphelia.Mouth mouth, Spout spout) {
		int round = 0;
		int cursor = mouth.cursor();
		// A round further out has more chunks than the first ones.
		for (; ; round++) {
			if (round == spout.rounds.size()) {
				spout.rounds.add(Ramparts.chunks(mouth.slot(), round));
			}
			if (cursor < spout.rounds.get(round).size()) {
				break;
			}
			cursor -= spout.rounds.get(round).size();
		}
		List<ChunkPos> chunks = spout.rounds.get(round);
		for (int ahead = 0; ahead < AWAKE && cursor + ahead < chunks.size(); ahead++) {
			level.getChunkSource().addTicketWithRadius(TICKET, chunks.get(cursor + ahead), 1);
		}
		ChunkPos chunk = chunks.get(cursor);
		if (level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null) {
			return false;
		}
		List<BlockPos> places = Ramparts.places(level, Aphelion.shape(level), mouth.slot(), round, chunk);
		if (places.isEmpty()) {
			aphelia.put(mouth.further());
			return true;
		}
		spout.work = new Work(chunk, places);
		spout.used = 0;
		spout.shown = 0;
		return true;
	}

	/** The players near a mountain see it grow, a slice at a time. */
	private static void show(ServerLevel level, Spout spout) {
		if (spout.work != null && spout.used > spout.shown) {
			int low = Integer.MAX_VALUE;
			int high = Integer.MIN_VALUE;
			for (BlockPos pos : spout.work.places.subList(spout.shown, spout.used)) {
				low = Math.min(low, pos.getY());
				high = Math.max(high, pos.getY());
			}
			spout.shown = spout.used;
			DugPayload.show(level, spout.work.chunk, low, high);
		}
	}
}
