package fr.vyral.protostar.star;

import com.mojang.authlib.GameProfile;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModTags;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The hole that a star leaves. It is dug column by column from the middle outwards, a little every tick: one sees it
 * grow, and the server never stops for it. Each column is eaten from its top, so nothing is left hanging in the air.
 *
 * <p>A small one grows block by block. A big one goes a whole chunk at a time, and nobody is told of each block: the players
 * get what was dug by groups of chunks, see {@link DugPayload}. Half a million changes one by one would freeze their game.
 *
 * <p>A black hole spares nothing but what nobody can break, what is protected, and another star. It takes the land ring after ring,
 * at each of its gulps, and hands everything to its {@link Stomach}, chests and machines included.
 *
 * <p>What holds something is never touched, nor what stands under it: a chest ends up on top of its own pillar, with all
 * it had. Everything else gives its items back, in whole stacks. Only plain rock and earth are ground to dust after a while:
 * a hill is worth thousands of stacks.
 */
public final class Crater {
	private static final GameProfile NOBODY = new GameProfile(UUID.nameUUIDFromBytes("protostar:star".getBytes(StandardCharsets.UTF_8)), "star");
	/** Of a tick, for the digging alone. The rest waits for the next one. */
	private static final long BUDGET_NANOS = 4_000_000;
	/** For the ones that take a whole hill: they have much more time. */
	private static final long BIG_BUDGET_NANOS = 5_000_000;
	private static final double BIG = 45;
	/** What is given back of plain rock and earth, in blocks: more than any house. */
	static final int PLAIN_KEPT = 48 * 64;
	/** From this part of the way to the line on, the water of the land around may come in. */
	private static final double SHORE = 0.94;
	/** Of plain blocks, in one mouthful. */
	private static final int BITE = 512;
	/** The light needs this long to come down. */
	private static final int FIRST_TICK = 3;
	/** Blocks travelled for each block per tick of speed, before it lands. */
	private static final double THROW = 22;
	private static final int UNKNOWN = Integer.MAX_VALUE;

	/** How many chunks of a big crater the players discover at once. For each group they also draw the land around it again. */
	private static final int GROUP = 8;

	/** {@code away}: when it goes, as a distance from the anchor. The chunks of a big crater take turns, see {@link #turns()}. */
	private record Column(int x, int z, double out, double away) {
	}

	private final ServerLevel level;
	private final BlockPos anchor;
	private final StarFury fury;
	private final int seed;
	private final int height;
	private final int size;
	private final int[] floors;
	/** Every place that might be dug, in the order of the digging: how far it is, then where. */
	private final long[] places;
	/** Only for a big one: when each chunk goes, as a part of the reach, row after row from the corner of the zone. */
	private final double @Nullable [] turns;
	private int looked;
	private final List<Column> columns = new ArrayList<>();
	/** The pieces of multiblocks that stood there before. Those that fall later, torn from the ring, are only blocks in the way. */
	private final Set<BlockPos> parts = new HashSet<>();
	/** What the frames and the paintings hang on. */
	private final Set<BlockPos> supports = new HashSet<>();
	private final List<ItemStack> heap = new ArrayList<>();
	/** Only for a hole. */
	private final @Nullable Stomach stomach;
	private final boolean eats;
	/** Plain blocks on their way in, all of one chunk, and the ground to polish once they have gone. */
	private final List<BlockPos> bite = new ArrayList<>();
	private final List<Column> polish = new ArrayList<>();
	/** The stomach has refused something: nothing more is taken. */
	private boolean refused;
	private final Map<BlockPos, Boolean> asked = new HashMap<>();
	private boolean known;
	private int next;
	/** What is dug of a big one, and that the players do not know yet. */
	private final List<Dug> secrets = new ArrayList<>();
	private int flying;
	private int plain;
	/** For the measures: the longest that a single column took, and the end, in nanoseconds. */
	long slowestColumn;
	long finishing;

	/** @param height that of the star above its anchor */
	Crater(ServerLevel level, BlockPos anchor, StarFury fury, int seed, int height) {
		this(level, anchor, fury, seed, height, null);
	}

	/** @param stomach of a black hole. Null for a star, which gives everything back at once */
	public Crater(ServerLevel level, BlockPos anchor, StarFury fury, int seed, int height, @Nullable Stomach stomach) {
		this.stomach = stomach;
		this.level = level;
		this.anchor = anchor.immutable();
		this.fury = fury;
		this.seed = seed;
		this.height = height;
		eats = stomach != null;
		size = fury.danger();
		// A single trench is long, but it is no big hole.
		turns = fury.reach() > BIG && !fury.isJet() || eats ? turns() : null;
		floors = new int[(2 * size + 1) * (2 * size + 1)];
		java.util.Arrays.fill(floors, UNKNOWN);
		places = places();
	}

	/** Sorted once, as plain numbers: tens of thousands of them, in less than a tick. */
	private long[] places() {
		long[] found = new long[floors.length];
		int count = 0;
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				int square = x * x + z * z;
				if (square <= size * size) {
					found[count++] = (long) (turn(x, z) * 4096) << 40 | (long) square << 20 | index(x, z);
				}
			}
		}
		found = java.util.Arrays.copyOf(found, count);
		java.util.Arrays.sort(found);
		return found;
	}

	/** Of one chunk: what changed there, from the lowest block to the highest. */
	private static final class Dug {
		private final ChunkPos chunk;
		private int low = Integer.MAX_VALUE;
		private int high = Integer.MIN_VALUE;

		private Dug(ChunkPos chunk) {
			this.chunk = chunk;
		}
	}

	/** From the anchor to a place. In a big crater, the turn of its chunk instead. */
	private double turn(int x, int z) {
		return turns == null ? Math.sqrt(x * x + z * z) : fury.reach() * turns[turnOf(anchor.getX() + x >> 4, anchor.getZ() + z >> 4)];
	}

	private int turnOf(int chunkX, int chunkZ) {
		return (chunkX - (anchor.getX() - size >> 4)) * rows() + chunkZ - (anchor.getZ() - size >> 4);
	}

	private int rows() {
		return (anchor.getZ() + size >> 4) - (anchor.getZ() - size >> 4) + 1;
	}

	/**
	 * Ring after ring, and around each ring. Two chunks never take the same turn: each is dug in one go, next to the one before.
	 * They follow each other at the same pace from the first to the last. A hole keeps to its front, which the players see.
	 */
	private double[] turns() {
		int fromX = anchor.getX() - size >> 4;
		int fromZ = anchor.getZ() - size >> 4;
		double[] found = new double[((anchor.getX() + size >> 4) - fromX + 1) * rows()];
		long[] order = new long[found.length];
		int count = 0;
		for (int index = 0; index < found.length; index++) {
			int x = (fromX + index / rows()) * 16 - anchor.getX();
			int z = (fromZ + index % rows()) * 16 - anchor.getZ();
			if (Mth.lengthSquared(Math.clamp(0, x, x + 15), Math.clamp(0, z, z + 15)) <= size * size) {
				long ring = (long) Math.sqrt(Mth.lengthSquared(x + 8, z + 8)) / 16;
				order[count++] = ring << 40 | (long) ((Math.atan2(z + 8, x + 8) + Math.PI) * 1_000) << 20 | index;
			}
		}
		java.util.Arrays.sort(order, 0, count);
		for (int rank = 0; rank < count; rank++) {
			double part = (rank + 0.5) / count;
			found[(int) (order[rank] & 0xFFFFF)] = 0.98 * (eats ? Math.sqrt(part) : part);
		}
		return found;
	}

	/** Finds how deep each column goes, while the land is still whole. @return whether everything is known */
	private boolean look(long end) {
		int side = 2 * size + 1;
		while (looked < places.length) {
			int place = (int) (places[looked++] & 0xFFFFF);
			int x = place / side - size;
			int z = place % side - size;
			double out = fury.outward(seed, x, z);
			if (out < 1 && here(anchor.offset(x, 0, z))) {
				floors[place] = floor(x, z, out);
				columns.add(new Column(x, z, out, turn(x, z)));
			}
			if ((looked & 63) == 0 && System.nanoTime() > end) {
				return looked == places.length;
			}
		}
		for (BlockAttachedEntity hung : level.getEntitiesOfClass(BlockAttachedEntity.class, new AABB(anchor).inflate(size + 1, level.getHeight(), size + 1))) {
			supports.add(hung.getPos());
			if (hung instanceof HangingEntity flat) {
				Vec3 back = flat.getDirection().getUnitVec3().scale(-0.5);
				BlockPos.betweenClosedStream(flat.getBoundingBox().move(back).deflate(1.0E-7)).map(BlockPos::immutable).forEach(supports::add);
			}
		}
		findParts();
		known = true;
		return true;
	}

	/** Asks each piece of chunk whether it may hold one at all: nearly none does. */
	private void findParts() {
		int most = anchor.getY() + height + size;
		SectionPos from = SectionPos.of(anchor.offset(-size, 0, -size));
		SectionPos to = SectionPos.of(anchor.offset(size, 0, size));
		for (int x = from.x(); x <= to.x(); x++) {
			for (int z = from.z(); z <= to.z(); z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				for (int index = 0; chunk != null && index < chunk.getSectionsCount(); index++) {
					LevelChunkSection section = chunk.getSection(index);
					BlockPos corner = SectionPos.of(x, chunk.getSectionYFromSectionIndex(index), z).origin();
					if (corner.getY() > most || section.hasOnlyAir() || !section.maybeHas(state -> state.getBlock() instanceof PartBlock)) {
						continue;
					}
					for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) {
						if (section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15).getBlock() instanceof PartBlock) {
							parts.add(pos.immutable());
						}
					}
				}
			}
		}
	}

	/** With its four neighbours: whatever changes there must never wake up a chunk in the middle of a tick. */
	private boolean here(BlockPos column) {
		int x = column.getX() & 15;
		int z = column.getZ() & 15;
		return Cluster.isPresent(level, column) && (x > 0 || Cluster.isPresent(level, column.west())) && (x < 15 || Cluster.isPresent(level, column.east()))
				&& (z > 0 || Cluster.isPresent(level, column.north())) && (z < 15 || Cluster.isPresent(level, column.south()));
	}

	private int index(int x, int z) {
		return (x + size) * (2 * size + 1) + z + size;
	}

	/** The highest block that stays in a column: a bowl, that joins the land around it at its edge. */
	private int floor(int x, int z, double out) {
		int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.getX() + x, anchor.getZ() + z) - 1;
		int ground = anchor.getY() - 1;
		double away = Math.sqrt(x * x + z * z);
		double bowl = ground - fury.depth() * (1 - out * out);
		// The middle resists: the anchor stays on a peak, as in the great craters of the Moon.
		bowl = Math.max(bowl, ground - Math.max(0, away - 0.9) * 2.4);
		double rim = Mth.smoothstep((float) Math.clamp((out - 0.7) / 0.3, 0, 1));
		if (eats) {
			// Polished by what went over it: the ground itself, and not the top of a tree.
			surface = ground(anchor.getX() + x, surface, anchor.getZ() + z);
			// Over the void, or close to the bottom of the world, there is nothing lower to polish, nor to show.
			return Math.max(level.getMinY(), Math.min(surface, (int) Math.round(Mth.lerp(rim, bowl, surface))));
		}
		double rough = (hills(x / 3.6, z / 3.6) - 0.5) * 3.4 + (random(x, z, 1) - 0.5) * 0.9;
		return Math.min(surface, (int) Math.round(Mth.lerp(rim, bowl + rough, surface)));
	}

	private int ground(int x, int top, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
		for (int y = top; y > level.getMinY(); y--) {
			BlockState state = level.getBlockState(pos.setY(y));
			if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && state.isCollisionShapeFullBlock(level, pos)) {
				return y;
			}
		}
		return top;
	}

	/** Soft bumps, about four blocks wide: a floor that was melted, not a heap of single blocks. */
	private double hills(double x, double z) {
		int cellX = Mth.floor(x);
		int cellZ = Mth.floor(z);
		float inX = Mth.smoothstep((float) (x - cellX));
		float inZ = Mth.smoothstep((float) (z - cellZ));
		return Mth.lerp(inZ, Mth.lerp(inX, random(cellX, cellZ, 5), random(cellX + 1, cellZ, 5)), Mth.lerp(inX, random(cellX, cellZ + 1, 5), random(cellX + 1, cellZ + 1, 5)));
	}

	private double random(int x, int z, int salt) {
		int hash = (x * 734_287 ^ z * 912_271 ^ salt * 438_289) + seed;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_535.0;
	}

	/** How long the destruction takes to reach the edge, in ticks. */
	private double lasting() {
		// A big one opens slowly under its own smoke: the computers of the players have all that land to draw again.
		return turns != null ? 60 + 4.5 * fury.reach() : 36 + 2 * fury.reach();
	}

	/** Whether the destruction has reached this distance from the anchor. */
	private boolean reached(double away, int age) {
		if (fury.isJet()) {
			return away <= StarFury.JET_FROM - 8 + 1.2 * (age - FIRST_TICK);
		}
		return eats ? away <= fury.reach() * Collapse.devoured(fury, age) : away <= fury.reach() * Math.clamp((age - FIRST_TICK) / lasting(), 0, 1);
	}

	/** @return whether there is still something to dig, or to give back */
	public boolean tick(int age) {
		long now = System.nanoTime();
		long end = now + (turns != null ? BIG_BUDGET_NANOS : BUDGET_NANOS);
		if (!known && !look(end)) {
			return true;
		}
		int first = next;
		while (!refused && next < columns.size() && reached(columns.get(next).away(), age) && now < end) {
			Column column = columns.get(next++);
			if (turns != null) {
				ChunkPos chunk = ChunkPos.containing(anchor.offset(column.x, 0, column.z));
				if (secrets.isEmpty() || !secrets.getLast().chunk.equals(chunk)) {
					swallowBite();
					if (secrets.size() >= GROUP) {
						reveal();
					}
					secrets.add(new Dug(chunk));
				}
			}
			dig(column);
			long after = System.nanoTime();
			slowestColumn = Math.max(slowestColumn, after - now);
			now = after;
		}
		if (eats && (bite.size() > 0 || !polish.isEmpty())) {
			swallowBite();
		}
		if (next == columns.size() || refused || eats && next > first && next < columns.size() && !reached(columns.get(next).away(), age)) {
			// The end of a gulp: everybody sees what is gone.
			reveal();
		}
		for (int puff = 0; puff < 3 && next > first; puff++) {
			Column column = columns.get(first + level.getRandom().nextInt(next - first));
			level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, anchor.getX() + column.x + 0.5, floors[index(column.x, column.z)] + 1.5, anchor.getZ() + column.z + 0.5, 6, 0.6, 0.5, 0.6, 0.05);
		}
		if (next < columns.size() && !refused) {
			return true;
		}
		now = System.nanoTime();
		finish();
		finishing = System.nanoTime() - now;
		return false;
	}

	/** Shows what was dug to those who see it, as soon as the new light has been worked out. */
	private void reveal() {
		List<Dug> dug = secrets.stream().filter(secret -> secret.low <= secret.high).toList();
		secrets.clear();
		if (dug.isEmpty()) {
			return;
		}
		CompletableFuture<?>[] lit = dug.stream().map(secret -> level.getChunkSource().getLightEngine().waitForPendingTasks(secret.chunk.x(), secret.chunk.z())).toArray(CompletableFuture<?>[]::new);
		CompletableFuture.allOf(lit).thenRunAsync(() -> {
			for (Dug secret : dug) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(secret.chunk.x(), secret.chunk.z());
				Collection<ServerPlayer> players = PlayerLookup.tracking(level, secret.chunk);
				if (chunk != null && !players.isEmpty()) {
					DugPayload packet = DugPayload.of(level, chunk, secret.low, secret.high);
					players.forEach(player -> ServerPlayNetworking.send(player, packet));
				}
			}
		}, level.getServer());
	}

	/** Something changed there, that the players will discover with the rest of their group. */
	private void noticed(BlockPos pos) {
		if (!secrets.isEmpty() && secrets.getLast().chunk.equals(ChunkPos.containing(pos))) {
			secrets.getLast().low = Math.min(secrets.getLast().low, pos.getY());
			secrets.getLast().high = Math.max(secrets.getLast().high, pos.getY());
		}
	}

	/** Whether the meal stopped because the stomach could not take any more. */
	public boolean wasRefused() {
		return refused;
	}

	private void set(BlockPos pos, BlockState state, int flags) {
		boolean shown = turns == null;
		if (!shown) {
			Dug secret = secrets.getLast();
			if (secret.chunk.equals(ChunkPos.containing(pos))) {
				secret.low = Math.min(secret.low, pos.getY());
				secret.high = Math.max(secret.high, pos.getY());
			} else {
				// The other half of a bed, across the line: that chunk was shown already, or never will be.
				shown = true;
			}
		}
		level.setBlock(pos, state, flags | (shown ? Block.UPDATE_CLIENTS : 0));
	}

	/** What a change of the ground tells. The edge of the hole always tells everybody: water, sand and wires wait for it. */
	private int flags(boolean border) {
		return border ? Block.UPDATE_ALL : Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	}

	/** Gives back what is still in hand: also when the world closes in the middle of it. */
	public void finish() {
		swallowBite();
		reveal();
		known = true;
		looked = places.length;
		next = columns.size();
		for (ItemStack stack : heap) {
			throwStack(stack, anchor.above(2));
		}
		heap.clear();
	}

	// ---- One column

	private void dig(Column column) {
		int x = anchor.getX() + column.x;
		int z = anchor.getZ() + column.z;
		int floor = floors[index(column.x, column.z)];
		// What was built far above the star is out of the zone that the player was told about.
		int surface = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, anchor.getY() + height + size);
		BlockPos top = new BlockPos(x, Math.max(surface, floor), z);
		if (!allowed(top)) {
			return;
		}
		if (eats) {
			devour(column, x, z, floor, surface);
			return;
		}
		boolean thrown = false;
		for (int y = surface; y > floor; y--) {
			BlockPos pos = new BlockPos(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			if (!mayGo(pos, state)) {
				return;
			}
			if (!thrown && flying < fury.debris() && random(column.x, column.z, 2) < 1.6 * fury.debris() / columns.size() && launch(pos, state, column)) {
				thrown = true;
				flying++;
				continue;
			}
			destroy(pos, state, borders(column, y));
		}
		burn(new BlockPos(x, floor, z), column);
	}

	/** From the top, until something that must stay. */
	private void devour(Column column, int x, int z, int floor, int surface) {
		for (int y = surface; y >= floor && !refused; y--) {
			BlockPos pos = new BlockPos(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			if (state.getDestroySpeed(level, pos) < 0 && !stomach.isSteam(state) || !level.mayInteract(nobody(level), pos) || level.getBlockEntity(pos) instanceof StarAnchorBlockEntity other && other.star() != null) {
				return;
			}
			if (y == floor && isPolished(state)) {
				// Already done, before the world was closed.
				return;
			}
			if (stomach.isSteam(state)) {
				set(pos, Blocks.AIR.defaultBlockState(), flags(false));
			} else if (stomach.holdsSomething(state)) {
				if (!stomach.whole(pos)) {
					// One that nobody can write down stays, on what stands under it, and the rest goes on.
					refused = !stomach.works();
					return;
				}
				noticed(pos);
			} else {
				bite.add(pos);
			}
		}
		if (surface >= floor) {
			polish.add(column);
		}
		if (bite.size() >= BITE) {
			swallowBite();
		}
	}

	/** Hands over what was gathered in this chunk, then smooths what is under it. */
	private void swallowBite() {
		if (stomach == null) {
			return;
		}
		if (!bite.isEmpty()) {
			BlockPos any = bite.getFirst();
			LevelChunk chunk = level.getChunkSource().getChunkNow(any.getX() >> 4, any.getZ() >> 4);
			refused |= chunk == null || !stomach.plain(chunk, List.copyOf(bite));
			if (!refused) {
				bite.forEach(this::noticed);
			}
			bite.clear();
		}
		for (Column column : polish) {
			BlockPos pos = new BlockPos(anchor.getX() + column.x, floors[index(column.x, column.z)], anchor.getZ() + column.z);
			if (!refused && level.getBlockState(pos).isAir()) {
				set(pos, polished(column.out, random(column.x, column.z, 4)), flags(column.out > 0.98));
			}
			if (!refused && column.out > SHORE) {
				pour(pos);
			}
		}
		polish.clear();
	}

	/** The sea around the bowl does not stand like a wall: it is told that there is room. */
	private void pour(BlockPos floor) {
		for (int y = floor.getY(); y <= anchor.getY() + size && y <= level.getSeaLevel(); y++) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos beside = floor.atY(y).relative(side);
				FluidState fluid = level.getFluidState(beside);
				if (!fluid.isEmpty()) {
					level.scheduleTick(beside, fluid.getType(), 5 + level.getRandom().nextInt(30));
				}
			}
		}
	}

	/** Asks for the permissions of a star. The same rules as for a player who has none. */
	static FakePlayer nobody(ServerLevel level) {
		return FakePlayer.get(level, NOBODY);
	}

	/** Whether something that belongs to nobody may change a block there: not in a protected place, nor beyond the border. */
	public static boolean mayChange(ServerLevel level, BlockPos pos) {
		return level.mayInteract(nobody(level), pos);
	}

	/** Whether the land may be touched there: the protected spawn, and what the other mods say of it. */
	private boolean allowed(BlockPos pos) {
		return asked.computeIfAbsent(new BlockPos(pos.getX(), 0, pos.getZ()), column -> mayTouch(level, pos));
	}

	/** The same question for what lives, lies or hangs somewhere: a protected place keeps its animals and its pictures too. */
	public static boolean mayTouch(ServerLevel level, BlockPos pos) {
		FakePlayer nobody = nobody(level);
		return level.mayInteract(nobody, pos) && PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, nobody, pos, level.getBlockState(pos), level.getBlockEntity(pos));
	}

	private boolean mayGo(BlockPos pos, BlockState state) {
		return !spared(pos, state) && state.getDestroySpeed(level, pos) >= 0 && !supports.contains(pos) && level.mayInteract(nobody(level), pos);
	}

	/** What holds something, and the pieces of a multiblock, come out of it whole. */
	private boolean spared(BlockPos pos, BlockState state) {
		return state.hasBlockEntity() || state.getBlock() instanceof PartBlock && parts.contains(pos);
	}

	/** Whether a block that stays may feel that this one has gone, such as the water of a lake cut in two. */
	private boolean borders(Column column, int y) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int x = column.x + side.getStepX();
			int z = column.z + side.getStepZ();
			if (Math.abs(x) > size || Math.abs(z) > size || y <= floors[index(x, z)]) {
				return true;
			}
		}
		return false;
	}

	private void destroy(BlockPos pos, BlockState state, boolean border) {
		BlockPos partner = partner(pos, state);
		BlockState other = partner == null ? null : level.getBlockState(partner);
		if (partner != null && other.is(state.getBlock())) {
			// A bed or a door goes whole, wherever the edge falls.
			collect(partner, other);
			set(partner, Blocks.AIR.defaultBlockState(), flags(false));
		}
		collect(pos, state);
		set(pos, Blocks.AIR.defaultBlockState(), flags(border));
	}

	private static @Nullable BlockPos partner(BlockPos pos, BlockState state) {
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
		}
		return state.getBlock() instanceof AbstractBedBlock ? pos.relative(AbstractBedBlock.getConnectedDirection(state)) : null;
	}

	private void collect(BlockPos pos, BlockState state) {
		if ((state.is(ModTags.LANCE_VAPORIZES) || state.is(ModTags.HAMMER_CLEARS)) && ++plain > PLAIN_KEPT) {
			// Thousands of stacks of dirt are worth nothing to anybody.
			return;
		}
		for (ItemStack stack : Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY)) {
			keep(stack, pos);
		}
	}

	private void keep(ItemStack stack, BlockPos pos) {
		for (ItemStack kept : heap) {
			if (ItemStack.isSameItemSameComponents(kept, stack)) {
				int moved = Math.min(stack.getCount(), kept.getMaxStackSize() - kept.getCount());
				kept.grow(moved);
				stack.shrink(moved);
				if (kept.getCount() >= kept.getMaxStackSize()) {
					heap.remove(kept);
					throwStack(kept, pos);
				}
				break;
			}
		}
		if (!stack.isEmpty()) {
			heap.add(stack.copy());
		}
	}

	private void throwStack(ItemStack stack, BlockPos from) {
		RandomSource random = level.getRandom();
		Vec3 away = away(from.getX() - anchor.getX(), from.getZ() - anchor.getZ()).scale(0.15 + 0.25 * random.nextDouble());
		spawn(stack, Vec3.atCenterOf(from), new Vec3(away.x, 0.35 + 0.3 * random.nextDouble(), away.z));
	}

	private void spawn(ItemStack stack, Vec3 from, Vec3 speed) {
		ItemEntity item = new ItemEntity(level, from.x, from.y, from.z, stack, speed.x, speed.y, speed.z);
		item.setDefaultPickUpDelay();
		// Between the embers and the lava of a cave cut open, what can be saved must not burn.
		item.setPermanentlyInvulnerable(true);
		level.addFreshEntity(item);
	}

	/** Torn out whole: it flies, falls somewhere around, and is a block again. */
	private boolean launch(BlockPos pos, BlockState state, Column column) {
		if (!state.isCollisionShapeFullBlock(level, pos) || partner(pos, state) != null) {
			return false;
		}
		RandomSource random = level.getRandom();
		// Out of the hole, whatever it takes: what falls back into it would fill it again.
		double far = fury.reach() - Math.sqrt(column.x * column.x + column.z * column.z) + 3 + 14 * random.nextDouble() * Math.clamp(fury.scale(), 0.6, 2);
		Vec3 away = away(column.x, column.z).scale(far / THROW);
		return LiftedBlockEntity.launch(level, pos, new Vec3(away.x, 0.8 + 0.4 * random.nextDouble(), away.z), 1.1);
	}

	private Vec3 away(int x, int z) {
		double angle = x == 0 && z == 0 ? level.getRandom().nextDouble() * Math.PI * 2 : Math.atan2(z, x);
		return new Vec3(Math.cos(angle), 0, Math.sin(angle));
	}

	/** The new ground is scorched, and still melted here and there. */
	private void burn(BlockPos pos, Column column) {
		BlockState state = level.getBlockState(pos);
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || state.getBlock() instanceof AbstractBedBlock) {
			if (mayGo(pos, state)) {
				destroy(pos, state, true);
			}
			return;
		}
		if (!state.isCollisionShapeFullBlock(level, pos) || !mayGo(pos, state) || random(column.x, column.z, 3) > 1.25 - 0.65 * column.out) {
			return;
		}
		collect(pos, state);
		set(pos, scorched(random(column.x, column.z, 4), column.out), flags(turns == null || column.out > 0.98));
	}

	/** Dark glass in thin rings, like the marks of a wheel. Something still weeps in it here and there. */
	private static BlockState polished(double out, double chance) {
		if (chance < 0.012) {
			return Blocks.CRYING_OBSIDIAN.defaultBlockState();
		}
		double ring = out * 9 - Math.floor(out * 9);
		if (ring < 0.16 || out < 0.1) {
			return Blocks.OBSIDIAN.defaultBlockState();
		}
		return (ring < 0.58 ? Blocks.POLISHED_BLACKSTONE : Blocks.SMOOTH_BASALT).defaultBlockState();
	}

	private static boolean isPolished(BlockState state) {
		return state.is(Blocks.POLISHED_BLACKSTONE) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN);
	}

	private static BlockState scorched(double chance, double out) {
		if (chance < 0.13 * (1 - out)) {
			return Blocks.MAGMA_BLOCK.defaultBlockState();
		}
		if (chance < 0.42) {
			return Blocks.BLACKSTONE.defaultBlockState();
		}
		if (chance < 0.7) {
			return Blocks.BASALT.defaultBlockState();
		}
		return out > 0.7 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
	}
}
