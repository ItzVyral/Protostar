package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * This world is still breaking. Every few minutes a piece of it comes down close to somebody: a streak in the sky, a shadow on the
 * ground for three seconds, then a small crater. Only where the land is exactly as nature left it: never near anything that was built,
 * given back or dug by a hole.
 */
public final class DebrisRain {
	/** From the streak to the ground, in ticks. */
	public static final int FALLS = 60;
	/** How far it hurts. */
	public static final double REACH = 8;
	private static final double HIGH = 190;
	/** Between two of them, in ticks, while somebody is there. */
	private static final int SHORTEST = 2_400;
	private static final int LONGEST = 6_000;
	private static final double CLOSEST = 18;
	private static final double FURTHEST = 84;
	private static final int TRIES = 10;
	/** Around the crater, in blocks: everything there must be as nature made it. */
	static final int CLEAR = 16;
	private static final float HURTS = 17;
	private static final float SPARES = 14;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS;

	private record Falling(BlockPos to, long lands, int size) {
	}

	private static final List<Falling> FALLING = new ArrayList<>();
	private static long next = -1;

	private DebrisRain() {
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(DebrisPayload.TYPE, DebrisPayload.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			FALLING.clear();
			next = -1;
		});
	}

	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		for (Falling falling : List.copyOf(FALLING)) {
			if (now >= falling.lands) {
				FALLING.remove(falling);
				land(level, falling);
			}
		}
		List<ServerPlayer> players = level.players().stream().filter(player -> !player.isSpectator() && player.isAlive()).toList();
		if (players.isEmpty()) {
			// Whoever arrives has the time to look around.
			next = -1;
		} else if (next < 0) {
			next = now + SHORTEST / 2 + level.getRandom().nextInt(SHORTEST);
		} else if (now >= next) {
			next = now + SHORTEST + level.getRandom().nextInt(LONGEST - SHORTEST);
			drop(level, players.get(level.getRandom().nextInt(players.size())).position());
		}
	}

	/** One piece, somewhere around there. @return where it will land, or null when it only crosses the sky */
	public static @Nullable BlockPos drop(ServerLevel level, Vec3 around) {
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < TRIES; attempt++) {
			double turn = random.nextDouble() * Math.PI * 2;
			double away = CLOSEST + (FURTHEST - CLOSEST) * random.nextDouble();
			int size = 4 + random.nextInt(4);
			BlockPos target = target(level, (int) Math.floor(around.x + Math.cos(turn) * away), (int) Math.floor(around.z + Math.sin(turn) * away), size);
			if (target != null) {
				FALLING.add(new Falling(target, level.getGameTime() + FALLS, size));
				tell(level, Vec3.atCenterOf(target), true);
				return target;
			}
		}
		// Nothing to hit: it falls past everything, a little further.
		double turn = random.nextDouble() * Math.PI * 2;
		tell(level, new Vec3(around.x + Math.cos(turn) * 150, AphelionGenerator.MIN_Y, around.z + Math.sin(turn) * 150), false);
		return null;
	}

	private static void tell(ServerLevel level, Vec3 to, boolean lands) {
		double turn = level.getRandom().nextDouble() * Math.PI * 2;
		DebrisPayload payload = new DebrisPayload(to.add(Math.cos(turn) * HIGH * 1.1, HIGH + (lands ? 0 : HIGH), Math.sin(turn) * HIGH * 1.1), to, level.getGameTime(), lands);
		for (ServerPlayer player : level.players()) {
			if (ServerPlayNetworking.canSend(player, DebrisPayload.TYPE)) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}

	/** The highest ground of a column, if everything around it is as nature made it. */
	static @Nullable BlockPos target(ServerLevel level, int x, int z, int size) {
		AphelionShape shape = Aphelion.shape(level);
		AphelionShape.Column column = new AphelionShape.Column();
		shape.column(x, z, column);
		int top = column.top();
		if (top <= AphelionGenerator.MIN_Y + size || Math.hypot(x - shape.riftX(), z - shape.riftZ()) < 60) {
			return null;
		}
		// The road must stay whole: it is the only way out.
		for (int piece = 0; piece < column.count; piece++) {
			if (column.kind[piece] == AphelionShape.Kind.ROAD) {
				return null;
			}
		}
		BlockPos target = new BlockPos(x, top, z);
		return isUntouched(level, shape, target, size + CLEAR) ? target : null;
	}

	/** What is missing does not count: digging a hole is not building. */
	private static boolean isUntouched(ServerLevel level, AphelionShape shape, BlockPos middle, int around) {
		AphelionShape.Column column = new AphelionShape.Column();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = middle.getX() - around; x <= middle.getX() + around; x++) {
			for (int z = middle.getZ() - around; z <= middle.getZ() + around; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				if (chunk == null) {
					return false;
				}
				shape.column(x, z, column);
				for (int piece = 0; piece < column.count; piece++) {
					if (column.kind[piece] == AphelionShape.Kind.ROAD && Math.abs(x - middle.getX()) < around - CLEAR / 2 && Math.abs(z - middle.getZ()) < around - CLEAR / 2) {
						return false;
					}
				}
				for (int y = middle.getY() - around; y <= middle.getY() + around; y++) {
					BlockState state = chunk.getBlockState(pos.set(x, y, z));
					if (!state.isAir() && state != AphelionGenerator.natural(column, x, y, z)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static void land(ServerLevel level, Falling falling) {
		BlockPos to = falling.to;
		Vec3 middle = Vec3.atCenterOf(to);
		level.playSound(null, to, ModSounds.STAR_RUBBLE, SoundSource.AMBIENT, 5, 0.7F);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(middle, middle).inflate(REACH), LivingEntity::isAlive)) {
			double away = victim.position().distanceTo(middle);
			if (away < REACH) {
				float part = (float) Math.min(1, 1.25 * (1 - away / REACH));
				float amount = HURTS * part;
				// It hurts a lot. Alone, it does not kill somebody in good health.
				victim.hurtServer(level, level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK), victim.getHealth() >= SPARES ? Math.min(amount, victim.getHealth() - 2) : amount);
				Vec3 out = victim.position().subtract(middle).multiply(1, 0, 1).normalize();
				victim.push(out.x * 0.9 * part, 0.45 * part, out.z * 0.9 * part);
				victim.syncVelocity = true;
			}
		}
		if (ProtostarConfig.get().starTerrainDamage() && isUntouched(level, Aphelion.shape(level), to, falling.size + CLEAR)) {
			dig(level, to, falling.size);
		}
	}

	/** A small bowl, its bottom turned to glass, and what is left of the piece in the middle of it. */
	private static void dig(ServerLevel level, BlockPos to, int size) {
		RandomSource random = level.getRandom();
		double deep = size * 0.55;
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				double out = Math.sqrt(x * x + z * z) / size + 0.12 * (random.nextDouble() - 0.5);
				if (out >= 1) {
					continue;
				}
				int floor = to.getY() - (int) Math.round(deep * (1 - out * out));
				boolean rock = Math.abs(x) + Math.abs(z) < 2 + random.nextInt(2);
				for (int y = to.getY() + size; y >= floor; y--) {
					BlockPos pos = to.offset(x, y - to.getY(), z);
					if (y > floor + (rock ? 1 : 0)) {
						if (!level.getBlockState(pos).isAir()) {
							level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
						}
					} else if (rock || !level.getBlockState(pos).isAir()) {
						level.setBlock(pos, (rock && y > floor || random.nextInt(9) == 0 ? ModBlocks.GLOWING_VEIN : rock ? ModBlocks.TORN_ROCK : out < 0.75 ? ModBlocks.BLACK_GLASS : ModBlocks.PALE_STONE).defaultBlockState(), QUIETLY);
					}
				}
			}
		}
		Protostar.LOGGER.debug("A piece of a world has fallen at {}, seen by {} player(s)", to.toShortString(), PlayerLookup.tracking(level, to).size());
	}
}
