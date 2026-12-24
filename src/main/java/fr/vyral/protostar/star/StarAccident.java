package fr.vyral.protostar.star;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The end of a star that nobody held: it is thrown apart with what held it, and digs a crater as big as it was, inside a
 * line that everybody could see for more than a minute. The blocks that fly away before that never leave the world: only
 * the pictures sent to the players say so.
 */
public final class StarAccident {
	/** Blocks that seem to fly away: at least this many from this far, and more of them around a big star. */
	private static final int PULLED = 96;
	private static final int MOST_PULLED = 280;
	private static final int PULL_REACH = 26;
	private static final double PULL_PART = 0.7;
	private static final double PLAYER_SPACE = 3;
	/** From this block of a pylon up, everything is torn off. The rest still stands, on sound ground. */
	private static final int TORN_FROM = 4;
	/** A body in the air goes about this far for each block per tick it was given. */
	private static final double GLIDE = 11;
	/** The blocks come back with the shock wave: then everybody gets the truth again. */
	private static final int RETURN_TICKS = 34;
	/** The pressure runs over the land, in blocks for each tick. */
	private static final double WAVE_SPEED = 4;
	/** Creatures further than this, or than this much beyond the crater, feel nothing: only the players are worth the search. */
	private static final double CREATURES = 48;
	private static final double CREATURES_BEYOND = 16;
	/** Five hearts at most, and never the last one. */
	private static final float WORST_DAMAGE = 10;
	/** How long nobody can die of it, in ticks: the time to land, and to get out of the hole. */
	private static final int MERCY = 300;
	/** The drops of a giant fall once the hole is open and the smoke has thinned: they must be seen. */
	private static final int CONSOLATION = 300;
	static final int CONSOLATION_DROPS = 12;
	private static final int CONSOLATION_INTERVAL = 8;
	/** The last word waits until the dust has settled. */
	private static final int LAST_WORD = 520;

	/** The blocks that the players believe to be in the air, for each anchor. */
	private static final Map<GlobalPos, Flight> FLIGHTS = new HashMap<>();
	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final List<Trench> TRENCHES = new ArrayList<>();
	/** From the anchor to the middle of a trench, and how far around it everybody is spared. */
	private static final double TRENCH_MIDDLE = 80;
	private static final double TRENCH_CREATURES = 40;
	private static final int MOST_WAITED = 100;

	private static final class Flight {
		private final List<BlockPos> blocks;
		private long landing = Long.MAX_VALUE;

		private Flight(List<BlockPos> blocks) {
			this.blocks = blocks;
		}
	}

	/** What goes on for a while after the star has gone. */
	private static final class Burst {
		private final ServerLevel level;
		private final BlockPos anchor;
		private final StarFury fury;
		private final StarView star;
		private final Set<UUID> hit = new HashSet<>();
		private @Nullable Crater crater;
		private int age;

		private Burst(ServerLevel level, StarView star) {
			this.level = level;
			anchor = star.anchor().immutable();
			this.star = star;
			fury = StarFury.of(star);
			crater = star.danger() > 0 ? new Crater(level, anchor, fury, star.seed(), star.height()) : null;
		}

		/** @return whether something is still to come */
		private boolean tick() {
			int since = age - Collapse.fuse(star.stage());
			// Two pylons at a time: the wave takes a moment to cross the ring, and the server breathes.
			for (int pylon = since * 2; pylon >= 0 && pylon < Math.min(Pylons.COUNT, since * 2 + 2); pylon++) {
				Vec3i foot = Pylons.FEET.get(pylon);
				boolean onTheEdge = star.danger() > 0 && fury.outward(star.seed(), foot.getX(), foot.getZ()) < 1;
				breakPylon(level, anchor, pylon, onTheEdge ? 0 : TORN_FROM, fury);
			}
			// The ground goes from under everybody for as long as it is being dug.
			if (age % StarTicket.RENEWAL == 0 && (crater != null)) {
				spare();
			}
			if (crater != null || since < 0) {
				if (age % StarTicket.RENEWAL == 0) {
					StarTicket.renew(level, anchor, star.danger());
				}
			}
			if (crater != null) {
				crater = crater.tick(age) ? crater : null;
			}
			if (star.stage() == StarStage.BLUE_GIANT && age >= CONSOLATION && age < CONSOLATION + CONSOLATION_DROPS * CONSOLATION_INTERVAL && (age - CONSOLATION) % CONSOLATION_INTERVAL == 0) {
				console();
			}
			if (since >= 0 && since * WAVE_SPEED < fury.wave() + WAVE_SPEED) {
				push(this, since * WAVE_SPEED);
			}
			if (++age < LAST_WORD + Collapse.fuse(star.stage()) || crater != null) {
				return true;
			}
			StarAnchorBlockEntity.honour(level, anchor, "star_burst");
			return false;
		}

		private double creatures() {
			return Math.min(fury.wave(), Math.max(CREATURES, star.danger() + CREATURES_BEYOND));
		}

		/** Nobody may die of a ground that goes away, from the first block to the last stack. */
		private void spare() {
			double range = fury.wave();
			for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(anchor).inflate(creatures()))) {
				Survivors.protect(level, entity, MERCY);
			}
			for (ServerPlayer player : level.players()) {
				if (player.position().closerThan(Vec3.atCenterOf(anchor), range)) {
					Survivors.protect(level, player, MERCY);
				}
			}
		}

		/** What is left of a giant rains into its own crater: not everything was lost. */
		private void console() {
			RandomSource random = level.getRandom();
			double angle = random.nextDouble() * Math.PI * 2;
			double away = fury.reach() * (0.3 + 0.6 * random.nextDouble());
			Vec3 from = star.centre().add(Math.cos(angle) * away, 6 + random.nextDouble() * 8, Math.sin(angle) * away);
			StarDropEntity.launch(level, from, new Vec3(0, -0.1, 0));
		}

		/** The world closes: nothing may be left in hand. */
		private void end() {
			if (crater != null) {
				crater.finish();
			}
			StarAnchorBlockEntity.honour(level, anchor, "star_burst");
		}
	}

	/** The jet of a quasar comes down: its trench is dug in a few seconds, with all the care of a real crater. */
	private static final class Trench {
		private final ServerLevel level;
		private final BlockPos anchor;
		private final Crater crater;
		private final Vec3 middle;
		private final double reach;
		private int waited;
		private int age;

		private Trench(ServerLevel level, BlockPos anchor, StarFury fury, int seed, int height) {
			this.level = level;
			this.anchor = anchor.immutable();
			reach = fury.reach();
			crater = new Crater(level, anchor, fury, seed, height);
			middle = Vec3.atCenterOf(anchor).add(new Vec3(Math.sin(fury.bearing()), 0, -Math.cos(fury.bearing())).scale(TRENCH_MIDDLE));
		}

		private boolean tick() {
			if ((waited + age) % StarTicket.RENEWAL == 0) {
				StarTicket.renew(level, anchor, reach);
				Survivors.protectAll(level, middle, TRENCH_CREATURES, MERCY);
			}
			// The land that it is about to cut may still be on its way.
			if (age == 0 && waited < MOST_WAITED && !isThere()) {
				waited++;
				return true;
			}
			return crater.tick(age++);
		}

		private boolean isThere() {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					if (!Cluster.isPresent(level, BlockPos.containing(middle).offset(x * 28, 0, z * 28))) {
						return false;
					}
				}
			}
			return true;
		}
	}

	private StarAccident() {
	}

	/** The jet of a quasar comes down, clockwise from the north. @param reach the line that nothing crosses, from the anchor */
	public static void trench(ServerLevel level, BlockPos anchor, double bearing, double reach, int seed, int height) {
		TRENCHES.add(new Trench(level, anchor, StarFury.jet(bearing, reach), seed, height));
	}

	public static void initialize() {
		Survivors.initialize();
		ServerTickEvents.END_LEVEL_TICK.register(StarAccident::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> end(anchor -> true));
		ServerLevelEvents.UNLOAD.register((server, level) -> {
			FLIGHTS.keySet().removeIf(place -> place.dimension() == level.dimension());
			BURSTS.removeIf(burst -> burst.level == level);
			TRENCHES.removeIf(trench -> trench.level == level);
		});
	}

	/** Brings to their end, at once, the bursts of these anchors. */
	static void end(Predicate<BlockPos> which) {
		TRENCHES.removeIf(trench -> {
			if (!which.test(trench.anchor)) {
				return false;
			}
			trench.crater.finish();
			return true;
		});
		BURSTS.removeIf(burst -> {
			if (!which.test(burst.anchor)) {
				return false;
			}
			burst.end();
			return true;
		});
	}

	private static void tick(ServerLevel level) {
		if (!FLIGHTS.isEmpty()) {
			for (Map.Entry<GlobalPos, Flight> flight : List.copyOf(FLIGHTS.entrySet())) {
				if (flight.getKey().dimension() == level.dimension() && level.getGameTime() >= flight.getValue().landing) {
					release(level, flight.getKey().pos());
				}
			}
		}
		if (!BURSTS.isEmpty()) {
			BURSTS.removeIf(burst -> burst.level == level && !burst.tick());
		}
		if (!TRENCHES.isEmpty()) {
			TRENCHES.removeIf(trench -> trench.level == level && !trench.tick());
		}
	}

	/** An alarm starts: whoever asks for permissions in the name of a star takes a moment to create, and later is too late. */
	public static void prepare(ServerLevel level) {
		if (ProtostarConfig.get().starTerrainDamage()) {
			Crater.nobody(level);
		}
	}

	// ---- The collapse

	/** Chooses some blocks of the surface around, and makes the players see them fly. Not one of them is touched. */
	public static void pull(ServerLevel level, BlockPos anchor, double danger) {
		RandomSource random = level.getRandom();
		List<BlockPos> chosen = new ArrayList<>();
		double reach = Math.max(PULL_REACH, danger * PULL_PART);
		int most = (int) Math.min(MOST_PULLED, PULLED * reach / PULL_REACH);
		Set<BlockPos> known = new HashSet<>();
		for (int attempt = 0; attempt < most * 6 && chosen.size() < most; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double away = 4 + random.nextDouble() * (reach - 4);
			int x = anchor.getX() + (int) Math.round(Math.cos(angle) * away);
			int z = anchor.getZ() + (int) Math.round(Math.sin(angle) * away);
			BlockPos column = new BlockPos(x, anchor.getY(), z);
			if (!Cluster.isPresent(level, column)) {
				continue;
			}
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
			if (mayFly(level, top) && known.add(top)) {
				chosen.add(top);
			}
		}
		FLIGHTS.put(GlobalPos.of(level.dimension(), anchor.immutable()), new Flight(chosen));
		StarIndex.tell(level, new StarPayloads.Pulled(anchor, chosen));
		// The clients empty each place themselves as the block takes off, and the truth is sent again at the end.
	}

	private static boolean mayFly(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.getBlock() instanceof PartBlock || !state.isCollisionShapeFullBlock(level, pos)
				|| Math.abs(pos.getY() - level.getMinY()) < 1) {
			return false;
		}
		Vec3 middle = Vec3.atCenterOf(pos);
		return level.players().stream().noneMatch(player -> player.position().closerThan(middle, PLAYER_SPACE));
	}

	/** Shows every block where it really is, and always was. */
	public static void release(ServerLevel level, BlockPos anchor) {
		Flight flight = FLIGHTS.remove(GlobalPos.of(level.dimension(), anchor.immutable()));
		if (flight == null) {
			return;
		}
		StarIndex.tell(level, new StarPayloads.Pulled(anchor, List.of()));
		for (BlockPos pos : flight.blocks) {
			if (Cluster.isPresent(level, pos)) {
				Collection<ServerPlayer> watching = PlayerLookup.tracking(level, pos);
				watching.forEach(player -> player.connection.send(new ClientboundBlockUpdatePacket(level, pos)));
			}
		}
	}

	// ---- The burst

	/** @param star as it was at its last moment: its size decides of everything */
	public static void burst(ServerLevel level, StarView star) {
		BlockPos anchor = star.anchor();
		Flight flight = FLIGHTS.get(GlobalPos.of(level.dimension(), anchor.immutable()));
		if (flight != null) {
			// What seemed to fly must be back before a hole really eats it.
			flight.landing = level.getGameTime() + (star.stage() == StarStage.BLACK_HOLE ? 0 : RETURN_TICKS);
		}
		BURSTS.add(new Burst(level, star));
	}

	/**
	 * The head is lost, and what is below it is torn off and thrown away, whole: it lands somewhere around, as blocks.
	 *
	 * @param lowest the first block that goes. The whole pylon does when the ground opens under it
	 */
	private static void breakPylon(ServerLevel level, BlockPos anchor, int pylon, int lowest, StarFury fury) {
		BlockPos head = Pylons.head(anchor, pylon);
		if (!Cluster.isPresent(level, head)) {
			return;
		}
		if (level.getBlockState(head).is(ModBlocks.PYLON_HEAD)) {
			level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, head, Block.getId(level.getBlockState(head)));
			level.setBlock(head, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		RandomSource random = level.getRandom();
		double strength = Math.clamp(fury.scale(), 0.6, 1.8);
		for (int height = Pylons.HEIGHT - 2; height >= lowest; height--) {
			BlockPos pos = anchor.offset(Pylons.FEET.get(pylon)).above(height);
			if (level.getBlockState(pos).getBlock() instanceof PartBlock) {
				double turn = (random.nextDouble() - 0.5) * 1.2;
				Vec3 away = Vec3.atLowerCornerOf(Pylons.FEET.get(pylon)).normalize().yRot((float) turn).scale((0.25 + 0.45 * random.nextDouble()) * strength);
				LiftedBlockEntity.launch(level, pos, new Vec3(away.x, 0.45 + 0.07 * height + 0.35 * random.nextDouble() * strength, away.z));
			}
		}
	}

	/** The pressure reaches everybody in turn. Whoever it throws does not die of it, whatever is under them. */
	private static void push(Burst burst, double reached) {
		ServerLevel level = burst.level;
		Vec3 ground = Vec3.atCenterOf(burst.anchor);

		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isAlive() && !player.isSpectator() && !(player.getAbilities().flying && player.isCreative())) {
				strike(burst, player, reached, ground);
			}
		}
		if (reached > burst.creatures() + WAVE_SPEED) {
			return;
		}
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(burst.anchor).inflate(burst.creatures()))) {
			if (!(entity instanceof Player)) {
				strike(burst, entity, reached, ground);
			}
		}
	}

	private static void strike(Burst burst, LivingEntity entity, double reached, Vec3 ground) {
		Vec3 star = burst.star.centre();
		double distance = Math.min(entity.position().distanceTo(ground), entity.position().distanceTo(star));
		if (distance > reached || distance > burst.fury.wave() || !burst.hit.add(entity.getUUID())) {
			return;
		}
		// The ground may open under anybody, even under those that the wave spares.
		Survivors.protect(burst.level, entity, MERCY);
		if (entity instanceof ArmorStand || entity instanceof AbstractVillager || entity instanceof OwnableEntity pet && pet.getOwnerReference() != null) {
			return;
		}
		boolean hurts = ProtostarConfig.get().accidentDamage();
		double seen = ServerExplosion.getSeenPercent(star, entity);
		if (!hurts && (seen <= 0 || !burst.level.canSeeSky(BlockPos.containing(entity.getEyePosition())))) {
			return;
		}
		double strength = Math.pow(1 - distance / burst.fury.wave(), 1.4) * (0.2 + 0.8 * seen);
		if (strength < 0.03) {
			return;
		}
		if (hurts) {
			float damage = Math.min((float) (WORST_DAMAGE * strength), entity.getHealth() - 1);
			if (damage > 0) {
				entity.hurtServer(burst.level, PlasmaAccident.damage(burst.level, null), damage);
			}
		}
		if (strength > 0.25 && entity.isPassenger()) {
			entity.stopRiding();
		}
		double speed = strength * Math.clamp(1.6 + 0.8 * burst.fury.scale(), 1.6, 3.2);
		Vec3 away = entity.position().subtract(ground).multiply(1, 0, 1);
		away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
		if (overNothing(burst.level, entity.position().add(away.scale(speed * GLIDE)))) {
			// Never into the void: it goes up, and comes down where it was.
			speed = 0;
		}
		entity.push(away.x * speed, 0.35 + 0.75 * strength, away.z * speed);
		entity.syncVelocity = true;
	}

	private static boolean overNothing(ServerLevel level, Vec3 place) {
		BlockPos column = BlockPos.containing(place);
		return !level.isLoaded(column) || level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) <= level.getMinY();
	}
}
