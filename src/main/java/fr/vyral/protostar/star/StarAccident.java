package fr.vyral.protostar.star;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The end of a star that nobody held. It looks like the end of the world, and only breaks what held the star: the blocks
 * that seem to fly away never leave the world, only the pictures sent to the players say so.
 */
public final class StarAccident {
	private static final int MOST_PULLED = 96;
	private static final int PULL_REACH = 26;
	private static final double PLAYER_SPACE = 3;
	/** The blocks come back with the shock wave: then everybody gets the truth again. */
	private static final int RETURN_TICKS = 34;
	private static final double WAVE_RANGE = 24;
	/** Three hearts at most, and never the last one. */
	private static final float WORST_DAMAGE = 6;
	private static final int BLASTS = 12;
	private static final int BLAST_INTERVAL = 5;
	private static final int BLAST_REACH = 12;

	/** The blocks that the players believe to be in the air, for each anchor. */
	private static final Map<GlobalPos, Flight> FLIGHTS = new HashMap<>();
	private static final List<Blasts> BLASTING = new ArrayList<>();

	private static final class Flight {
		private final List<BlockPos> blocks;
		private long landing = Long.MAX_VALUE;

		private Flight(List<BlockPos> blocks) {
			this.blocks = blocks;
		}
	}

	private static final class Blasts {
		private final ServerLevel level;
		private final BlockPos anchor;
		private int age;

		private Blasts(ServerLevel level, BlockPos anchor) {
			this.level = level;
			this.anchor = anchor;
		}
	}

	private StarAccident() {
	}

	public static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(StarAccident::tick);
		ServerLevelEvents.UNLOAD.register((server, level) -> {
			FLIGHTS.keySet().removeIf(place -> place.dimension() == level.dimension());
			BLASTING.removeIf(blasts -> blasts.level == level);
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
		for (Iterator<Blasts> each = BLASTING.iterator(); each.hasNext();) {
			Blasts blasts = each.next();
			if (blasts.level == level && blasts.age++ % BLAST_INTERVAL == 0) {
				blast(level, blasts.anchor);
				if (blasts.age > BLASTS * BLAST_INTERVAL) {
					each.remove();
				}
			}
		}
	}

	// ---- The collapse

	/** Chooses some blocks of the surface around, and makes the players see them fly. Not one of them is touched. */
	public static void pull(ServerLevel level, BlockPos anchor) {
		RandomSource random = level.getRandom();
		List<BlockPos> chosen = new ArrayList<>();
		for (int attempt = 0; attempt < MOST_PULLED * 6 && chosen.size() < MOST_PULLED; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double away = 4 + random.nextDouble() * (PULL_REACH - 4);
			int x = anchor.getX() + (int) Math.round(Math.cos(angle) * away);
			int z = anchor.getZ() + (int) Math.round(Math.sin(angle) * away);
			BlockPos column = new BlockPos(x, anchor.getY(), z);
			if (!Cluster.isPresent(level, column)) {
				continue;
			}
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
			if (mayFly(level, top) && !chosen.contains(top)) {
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

	public static void burst(ServerLevel level, BlockPos anchor) {
		Flight flight = FLIGHTS.get(GlobalPos.of(level.dimension(), anchor.immutable()));
		if (flight != null) {
			flight.landing = level.getGameTime() + RETURN_TICKS;
		}
		Vec3 middle = StarView.centre(anchor);
		level.sendParticles(ParticleTypes.END_ROD, true, true, middle.x, middle.y, middle.z, 160, 1.2, 1.2, 1.2, 0.7);
		level.sendParticles(ParticleTypes.LAVA, true, true, middle.x, middle.y, middle.z, 60, 2, 2, 2, 0);
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			breakPylon(level, anchor, pylon);
		}
		push(level, Vec3.atCenterOf(anchor));
		if (ProtostarConfig.get().starTerrainDamage()) {
			BLASTING.add(new Blasts(level, anchor.immutable()));
		}
	}

	/** The head is lost, and the coil below it pops off like a cork. The rest of the pylon stands. */
	private static void breakPylon(ServerLevel level, BlockPos anchor, int pylon) {
		BlockPos head = Pylons.head(anchor, pylon);
		if (!Cluster.isPresent(level, head)) {
			return;
		}
		if (level.getBlockState(head).is(ModBlocks.PYLON_HEAD)) {
			level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, head, Block.getId(level.getBlockState(head)));
			level.setBlock(head, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
		BlockPos coil = head.below();
		if (level.getBlockState(coil).is(ModBlocks.CONFINEMENT_COIL)) {
			Vec3 away = Vec3.atLowerCornerOf(Pylons.FEET.get(pylon)).normalize().scale(0.22 + level.getRandom().nextDouble() * 0.1);
			LiftedBlockEntity.launch(level, coil, new Vec3(away.x, 0.85 + level.getRandom().nextDouble() * 0.25, away.z));
		}
	}

	private static void push(ServerLevel level, Vec3 center) {
		for (Entity entity : level.getEntities((Entity) null, new AABB(center, center).inflate(WAVE_RANGE))) {
			double distance = entity.position().distanceTo(center);
			// For the game, whatever pushes a frame or a painting tears it off its wall.
			if (distance > WAVE_RANGE || entity instanceof BlockAttachedEntity || entity.isSpectator() || entity instanceof LiftedBlockEntity || entity instanceof Player player && player.getAbilities().flying && player.isCreative()) {
				continue;
			}
			double strength = 1 - distance / WAVE_RANGE;
			Vec3 away = entity.position().subtract(center).multiply(1, 0, 1).normalize();
			if (entity instanceof LivingEntity living && ProtostarConfig.get().accidentDamage()) {
				float damage = Math.min(WORST_DAMAGE * (float) strength, living.getHealth() - 1);
				if (damage > 0) {
					living.hurtServer(level, PlasmaAccident.damage(level, null), damage);
				}
			}
			entity.push(away.x * 1.5 * strength, 0.3 + 0.4 * strength, away.z * 1.5 * strength);
			entity.syncVelocity = true;
		}
	}

	// ---- Real damage, only for those who asked for it

	private static final ExplosionDamageCalculator SPARING = new ExplosionDamageCalculator() {
		@Override
		public Optional<Float> getBlockExplosionResistance(Explosion explosion, BlockGetter level, BlockPos pos, BlockState block, FluidState fluid) {
			return spared(level, pos, block) ? Optional.of(3_600_000F) : super.getBlockExplosionResistance(explosion, level, pos, block, fluid);
		}

		@Override
		public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState block, float power) {
			return !spared(level, pos, block) && super.shouldBlockExplode(explosion, level, pos, block, power);
		}

		@Override
		public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
			return mayBeHurt(entity) && super.shouldDamageEntity(explosion, entity);
		}

		/** For the game, whatever pushes a frame or a painting tears it off its wall. */
		@Override
		public float getKnockbackMultiplier(Entity entity) {
			return entity instanceof BlockAttachedEntity ? 0 : super.getKnockbackMultiplier(entity);
		}
	};

	/** Only the living, when the world allows it, and never the pets: the rest belongs to the players. */
	private static boolean mayBeHurt(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand) && ProtostarConfig.get().accidentDamage() && !(entity instanceof OwnableEntity pet && pet.getOwnerReference() != null);
	}

	/** What holds something, and the pylons, must come out of it whole. */
	private static boolean spared(BlockGetter level, BlockPos pos, BlockState block) {
		return block.hasBlockEntity() || block.getBlock() instanceof PartBlock && level instanceof Level world && CoreIndex.at(world, pos) != null;
	}

	private static void blast(ServerLevel level, BlockPos anchor) {
		RandomSource random = level.getRandom();
		BlockPos column = anchor.offset(random.nextInt(BLAST_REACH * 2 + 1) - BLAST_REACH, 0, random.nextInt(BLAST_REACH * 2 + 1) - BLAST_REACH);
		if (Cluster.isPresent(level, column)) {
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
			level.explode(null, null, SPARING, Vec3.atBottomCenterOf(ground), 5, false, Level.ExplosionInteraction.TNT);
		}
	}
}
