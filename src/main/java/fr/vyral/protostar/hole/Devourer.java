package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Crater;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarTicket;
import fr.vyral.protostar.star.StarView;
import fr.vyral.protostar.star.Stomach;
import fr.vyral.protostar.star.Survivors;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A black hole that got loose. It comes down, and every two seconds it takes a gulp: a ring of land with all that stands, lies or
 * walks on it, up to the line that was painted in red. Everything goes through its {@link Ledger} and comes out in Aphélie. Then it
 * closes, and leaves a bowl of dark glass.
 *
 * <p>It lives in the notes of its ledger, and not in its anchor, which it eats too: a world that is closed in the middle of the meal,
 * even by a crash, goes on where it was.
 */
public final class Devourer {
	private static final String MEAL = "meal";
	private static final String AGE = "age";
	private static final long BUDGET_NANOS = 4_000_000;
	/** Loose items leave the ground before it does. */
	private static final double LOOSE = 1.3;
	/** The land goes by whole chunks: what hangs on a wall leaves it well before its wall does. */
	private static final double HANGING = 32;
	private static final double PULLED = 1.6;
	/** Its mouth, for the players, as a part of its radius. */
	private static final double MOUTH = 1.4;
	private static final int MERCY = 300;
	private static final int EXOTIC_LEFT = 4;

	/** A meal in progress. */
	private static final class Meal implements Stomach {
		private final ServerLevel level;
		private final StarView star;
		private final StarFury fury;
		private final UUID hole;
		private final Ledger ledger;
		private final int lasting;
		private final Deque<Entity> prey = new ArrayDeque<>();
		private @Nullable Crater crater;
		private int age;
		private boolean checked;

		private Meal(ServerLevel level, StarView star, UUID hole, Ledger ledger, int age) {
			this.level = level;
			this.star = star;
			this.hole = hole;
			this.ledger = ledger;
			this.age = age;
			fury = StarFury.of(star);
			lasting = Collapse.devourTicks(fury);
		}

		private Vec3 middle() {
			return star.centre().subtract(0, Collapse.sunk(star.radius(), age), 0);
		}

		@Override
		public boolean plain(LevelChunk chunk, List<BlockPos> places) {
			return Swallow.plain(level, ledger, hole, chunk, places, 0);
		}

		@Override
		public boolean whole(BlockPos pos) {
			return Swallow.whole(level, ledger, hole, pos, 0);
		}

		@Override
		public boolean works() {
			return ledger.works();
		}

		@Override
		public boolean holdsSomething(BlockState state) {
			return !Swallow.isPlain(state);
		}

		@Override
		public boolean isSteam(BlockState state) {
			return Swallow.isSteam(state);
		}
	}

	private static final Map<ResourceKey<Level>, Meal> MEALS = new HashMap<>();

	private Devourer() {
	}

	public static void initialize() {
		WhiteHoles.eatingIs(hole -> MEALS.values().stream().anyMatch(meal -> meal.hole.equals(hole)));
		ServerLifecycleEvents.SERVER_STARTED.register(Devourer::resume);
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Meal meal = MEALS.get(level.dimension());
			if (meal != null && meal.level == level && !tick(meal)) {
				MEALS.remove(level.dimension());
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> MEALS.values().forEach(meal -> {
			remember(meal);
			if (meal.crater != null) {
				meal.crater.finish();
			}
		}));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> MEALS.clear());
	}

	/** One at a time in each dimension: the others wait in their alarm. */
	public static boolean isBusy(ServerLevel level) {
		return MEALS.containsKey(level.dimension());
	}

	/** @param last the hole as it was when its ring gave way. @return whether it has started: without a ledger, it must not */
	public static boolean start(ServerLevel level, StarView last) {
		UUID hole = WhiteHoles.nameOf(level, last.anchor(), last.seed());
		WhiteHoles.open(level, last.anchor(), last.seed());
		Ledger ledger = WhiteHoles.ledger(level, hole);
		if (ledger == null || !Ledgers.isReady(hole) || isBusy(level)) {
			return false;
		}
		StarView loose = new StarView(last.anchor(), last.name(), last.stage(), last.mass(), last.kelvin(), 0, StarPhase.DEVOURING, level.getGameTime(), last.seed(), 0, 0, false, last.danger());
		Meal meal = new Meal(level, loose, hole, ledger, 0);
		meal.checked = true;
		if (!remember(meal)) {
			return false;
		}
		MEALS.put(level.dimension(), meal);
		StarIndex.put(level, loose);
		return true;
	}

	private static boolean remember(Meal meal) {
		CompoundTag note = meal.ledger.note();
		note.store(MEAL, StarView.CODEC, meal.star);
		note.putInt(AGE, meal.age);
		return meal.ledger.note(note);
	}

	private static void resume(MinecraftServer server) {
		for (UUID hole : Ledgers.all()) {
			Ledger ledger = Ledgers.of(hole);
			StarView star = ledger.note().read(MEAL, StarView.CODEC, NbtOps.INSTANCE).orElse(null);
			Ledgers.Place place = Ledgers.place(ledger);
			ServerLevel level = star == null || place == null ? null : server.getLevel(place.from());
			if (level != null && !isBusy(level)) {
				MEALS.put(level.dimension(), new Meal(level, star, hole, ledger, ledger.note().getIntOr(AGE, 0)));
			}
		}
	}

	/** @return whether it goes on */
	private static boolean tick(Meal meal) {
		if (meal.age % StarTicket.RENEWAL == 0 || meal.crater == null) {
			StarTicket.renew(meal.level, meal.star.anchor(), Math.max(meal.star.danger(), meal.fury.reach()));
		}
		if (!Ledgers.isReady(meal.hole) || meal.crater == null && !isAwake(meal)) {
			// After a crash, the ledger is compared with the world first. And after any stop, the land wakes up one chunk after the other.
			return true;
		}
		if (!meal.checked) {
			meal.checked = true;
			if (meal.level.getBlockEntity(meal.star.anchor()) instanceof StarAnchorBlockEntity anchor && anchor.star() != null && anchor.star().seed() == meal.star.seed()) {
				// The world was saved before it got loose: that never happened.
				forget(meal);
				return false;
			}
			StarView star = meal.star;
			StarIndex.put(meal.level, new StarView(star.anchor(), star.name(), star.stage(), star.mass(), star.kelvin(), 0, StarPhase.DEVOURING, meal.level.getGameTime() - meal.age, star.seed(), 0, 0, false, star.danger()));
		}
		long end = System.nanoTime() + BUDGET_NANOS;
		boolean digs = meal.star.danger() > 0;
		if (digs && meal.crater == null) {
			meal.crater = new Crater(meal.level, meal.star.anchor(), meal.fury, meal.star.seed(), meal.star.height(), meal);
		}
		if (meal.age % Collapse.GULP == 0) {
			gulp(meal);
			remember(meal);
		}
		boolean eats = hunt(meal, end);
		if (eats && digs && !meal.crater.tick(meal.age)) {
			digs = false;
		}
		pull(meal);
		meal.age++;
		boolean refused = meal.crater != null && meal.crater.wasRefused();
		if (!refused && (meal.age < meal.lasting || digs || !meal.prey.isEmpty())) {
			return true;
		}
		close(meal);
		return false;
	}

	/** Whether all the land of this meal is there, with its creatures: what sleeps when it is measured would be forgotten. */
	private static boolean isAwake(Meal meal) {
		BlockPos anchor = meal.star.anchor();
		int far = meal.fury.danger() + 1;
		for (int x = anchor.getX() - far >> 4; x <= anchor.getX() + far >> 4; x++) {
			for (int z = anchor.getZ() - far >> 4; z <= anchor.getZ() + far >> 4; z++) {
				if (meal.level.getChunkSource().getChunkNow(x, z) == null || !meal.level.areEntitiesLoaded(ChunkPos.pack(x, z))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Whatever stands on the next ring, or lies a little further. */
	private static void gulp(Meal meal) {
		double front = meal.fury.reach() * Collapse.devoured(meal.fury, meal.age);
		BlockPos anchor = meal.star.anchor();
		Vec3 foot = Vec3.atBottomCenterOf(anchor);
		double top = anchor.getY() + meal.star.height() + meal.fury.reach();
		double wide = Math.max(front * LOOSE, front + HANGING);
		AABB box = new AABB(foot.x, meal.level.getMinY(), foot.z, foot.x, top, foot.z).inflate(wide, 0, wide);
		for (Entity entity : meal.level.getEntities((Entity) null, box, entity -> !(entity instanceof Player) && !entity.isPassenger() && !entity.isRemoved())) {
			double away = Math.hypot(entity.getX() - foot.x, entity.getZ() - foot.z);
			// What is under the bowl keeps its floor.
			double deep = anchor.getY() - 1 - meal.fury.depth() * (1 - Math.min(1, away * away / (meal.fury.reach() * meal.fury.reach())));
			boolean hangs = entity instanceof BlockAttachedEntity;
			double far = entity instanceof ItemEntity ? front * LOOSE : hangs ? Math.min(front + HANGING, meal.fury.reach() + 1) : front;
			// Pictures and frames belong to their walls: where those stay, so do they. A lit charge goes off here, and not later among what came back.
			if (away <= far && entity.getY() > deep - 1 && (hangs ? meal.star.danger() > 0 : !entity.is(ModTags.GATE_IMMUNE) && !(entity instanceof PrimedTnt)) && Crater.mayTouch(meal.level, entity.blockPosition())) {
				meal.prey.add(entity);
			}
		}
		Survivors.protectAll(meal.level, foot, meal.fury.reach() * PULLED, MERCY);
	}

	/** @return whether there is time left for the ground */
	private static boolean hunt(Meal meal, long end) {
		while (!meal.prey.isEmpty()) {
			if (System.nanoTime() > end) {
				return false;
			}
			Entity entity = meal.prey.poll();
			if (entity.isRemoved()) {
				continue;
			}
			if (entity instanceof BlockAttachedEntity hanging) {
				Swallow.hanging(meal.level, meal.ledger, hanging);
			} else {
				Swallow.entity(meal.level, meal.ledger, meal.hole, entity);
			}
		}
		return true;
	}

	/** Harder and harder, for those who stayed. Whoever touches it goes through at once. */
	private static void pull(Meal meal) {
		Vec3 middle = meal.middle();
		double grown = Math.min(1, (double) meal.age / meal.lasting);
		Aphelia.Mouth mouth = null;
		for (ServerPlayer player : List.copyOf(meal.level.players())) {
			Vec3 towards = middle.subtract(player.getBoundingBox().getCenter());
			double away = towards.length();
			if (player.level() != meal.level || player.isSpectator() || !player.isAlive() || away > meal.fury.reach() * PULLED) {
				continue;
			}
			mouth = mouth == null ? WhiteHoles.open(meal.level, meal.star.anchor(), meal.star.seed()) : mouth;
			if (meal.age % StarTicket.RENEWAL == 0) {
				WhiteHoles.prepare(meal.level.getServer(), mouth);
			}
			if (away < meal.star.radius() * MOUTH) {
				Crossing.through(player, mouth);
			} else if (!player.getAbilities().flying || !player.isCreative()) {
				double near = 1 - away / (meal.fury.reach() * PULLED);
				double strength = (0.012 + 0.1 * grown) * near * near;
				player.push(towards.scale(strength / away));
				player.syncVelocity = true;
				player.resetFallDistance();
			}
		}
	}

	/** It closes. What it could not digest is still there, and a scar that leads to the rest. */
	private static void close(Meal meal) {
		if (meal.crater != null) {
			meal.crater.finish();
		}
		BlockPos anchor = meal.star.anchor();
		BlockPos ground = anchor.atY(meal.level.getHeight(Heightmap.Types.MOTION_BLOCKING, anchor.getX(), anchor.getZ()));
		for (int piece = 0; piece < EXOTIC_LEFT; piece++) {
			double angle = Math.PI * 2 * (piece + 0.5) / EXOTIC_LEFT;
			ItemEntity item = new ItemEntity(meal.level, ground.getX() + 0.5 + Math.cos(angle) * 1.8, ground.getY() + 0.6, ground.getZ() + 0.5 + Math.sin(angle) * 1.8, new ItemStack(ModItems.EXOTIC_MATTER), 0, 0, 0);
			item.setPermanentlyInvulnerable(true);
			item.setUnlimitedLifetime();
			meal.level.addFreshEntity(item);
		}
		Scars.cut(meal.level, meal.hole, ground);
		forget(meal);
		Survivors.protectAll(meal.level, Vec3.atCenterOf(anchor), meal.fury.reach() * PULLED, MERCY);
		StarIndex.farewell(meal.level, meal.star, StarPhase.BURST);
		StarAnchorBlockEntity.honour(meal.level, anchor, "star_burst");
		Protostar.LOGGER.info("The hole at {} has closed. {} thing(s) wait in its ledger", anchor.toShortString(), meal.ledger.waiting());
	}

	private static void forget(Meal meal) {
		CompoundTag note = meal.ledger.note();
		note.remove(MEAL);
		note.remove(AGE);
		meal.ledger.note(note);
	}

	/** For the tests: how far the meal is, or -1. */
	static int age(ServerLevel level) {
		Meal meal = MEALS.get(level.dimension());
		return meal == null ? -1 : meal.age;
	}

	/** For the tests: a server that stops and starts again, without the rest of the world. */
	static void reload(MinecraftServer server) {
		MEALS.values().forEach(meal -> {
			remember(meal);
			if (meal.crater != null) {
				meal.crater.finish();
			}
		});
		MEALS.clear();
		resume(server);
	}
}
