package fr.vyral.protostar.hole;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.DugPayload;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Paints the land of Aphélie over the one that was there: pale ash, hills that something has nearly erased, and a few stones that
 * still stand. Only where nobody has ever lived, one chunk after the other, and never inside the event that announces them.
 */
public final class ApheliaLand {
	/** Each layer of paint has its number: a later one can be added without doing this one again. */
	private static final int LAYER = 1;
	private static final AttachmentType<Integer> PAINTED = AttachmentRegistry.create(Protostar.id("aphelia"), builder -> builder.persistent(Codec.INT));
	private static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, Protostar.id("aphelion"));
	private static final long BUDGET_NANOS = 4_000_000;
	/** Of ticks. Somebody has just flown over it, nobody has built there. */
	private static final long UNTOUCHED = 400;
	/** From here to the edge, the land becomes what it was. */
	private static final double FADES = 70;
	private static final int QUIETLY = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	private static final Deque<ChunkPos> WAITING = new ArrayDeque<>();

	private ApheliaLand() {
	}

	static void initialize() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			// Touching the land from here could block the server: only its name is written down.
			if (level.dimension() == Level.OVERWORLD && chunk.getAttachedOrElse(PAINTED, 0) < LAYER) {
				BlockPos middle = Aphelia.of(level.getServer()).middle();
				if (middle != null && concerns(middle, chunk.getPos())) {
					WAITING.add(chunk.getPos());
				}
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension() == Level.OVERWORLD && !WAITING.isEmpty()) {
				paint(level);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WAITING.clear());
	}

	private static boolean concerns(BlockPos middle, ChunkPos chunk) {
		int x = Math.clamp(middle.getX(), chunk.getMinBlockX(), chunk.getMaxBlockX()) - middle.getX();
		int z = Math.clamp(middle.getZ(), chunk.getMinBlockZ(), chunk.getMaxBlockZ()) - middle.getZ();
		return x * x + z * z < Aphelia.RADIUS * Aphelia.RADIUS;
	}

	private static void paint(ServerLevel level) {
		BlockPos middle = Aphelia.of(level.getServer()).middle();
		long end = System.nanoTime() + BUDGET_NANOS;
		while (!WAITING.isEmpty() && System.nanoTime() < end) {
			ChunkPos next = WAITING.poll();
			LevelChunk chunk = level.getChunkSource().getChunkNow(next.x(), next.z());
			if (chunk != null && middle != null) {
				paint(level, middle, chunk);
			}
		}
	}

	static boolean isPainted(LevelChunk chunk) {
		return chunk.getAttachedOrElse(PAINTED, 0) >= LAYER;
	}

	/** One chunk, once. @return whether it was done now */
	static boolean paint(ServerLevel level, BlockPos middle, LevelChunk chunk) {
		if (isPainted(chunk) || chunk.getInhabitedTime() > UNTOUCHED) {
			return false;
		}
		chunk.setAttached(PAINTED, LAYER);
		int[] changed = {Integer.MAX_VALUE, Integer.MIN_VALUE};
		for (int column = 0; column < 256; column++) {
			paint(level, middle, chunk, chunk.getPos().getMinBlockX() + (column & 15), chunk.getPos().getMinBlockZ() + (column >> 4), changed);
		}
		Holder<Biome> biome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(BIOME);
		chunk.fillBiomes((x, y, z) -> Math.hypot(x - middle.getX(), z - middle.getZ()) < Aphelia.RADIUS ? biome : chunk.getBiome(x, y, z));
		chunk.markUnsaved();
		level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
		if (changed[0] <= changed[1]) {
			DugPayload.show(level, chunk.getPos(), changed[0], changed[1]);
		}
		return true;
	}

	private static void paint(ServerLevel level, BlockPos middle, LevelChunk chunk, int x, int z, int[] changed) {
		double away = Math.hypot(x - middle.getX(), z - middle.getZ());
		if (away >= Aphelia.RADIUS) {
			return;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
		int ground = top;
		// Trees, grass and snow do not count. Water does: it becomes ash up to its surface.
		while (ground > level.getMinY() + 1 && !isGround(level, pos.setY(ground), chunk.getBlockState(pos))) {
			ground--;
		}
		double inside = 1 - Mth.smoothstep((float) Math.clamp((away - FADES) / (Aphelia.RADIUS - FADES), 0, 1));
		int seed = middle.hashCode();
		// Two thirds of every hill are gone. What is left rolls like a sea that stopped.
		double calm = middle.getY() - 1 + (ground - middle.getY() + 1) / 3.0 + waves(seed, x, z) - 2.2 * Math.exp(-away * away / 260);
		int wanted = (int) Math.round(Mth.lerp(inside, ground, calm));
		int stone = stone(seed, x, z, away);
		for (int y = Math.max(top, wanted + stone); y > Math.min(ground, wanted) - 6; y--) {
			BlockState now = chunk.getBlockState(pos.setY(y));
			BlockState next = y > wanted + stone ? Blocks.AIR.defaultBlockState() : y > wanted ? pillar(seed, x, y, z) : below(seed, x, z, wanted - y, inside, now);
			if (now != next && now.getDestroySpeed(level, pos) >= 0) {
				level.setBlock(pos, next, QUIETLY);
				changed[0] = Math.min(changed[0], y);
				changed[1] = Math.max(changed[1], y);
			}
		}
	}

	private static boolean isGround(ServerLevel level, BlockPos pos, BlockState state) {
		return state.liquid() || !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.SNOW) && !state.getCollisionShape(level, pos).isEmpty();
	}

	/** Long and low, and always from the same side. */
	private static double waves(int seed, int x, int z) {
		return 1.4 * Math.sin((x * 0.8 + z * 0.3) * 0.11 + 2 * noise(seed, x / 31.0, z / 31.0)) + 2.6 * (noise(seed + 1, x / 24.0, z / 24.0) - 0.5);
	}

	/** Ash on top, then stone that turns pale, and further down the land as it was. */
	private static BlockState below(int seed, int x, int z, int depth, double inside, BlockState now) {
		if (inside < random(seed, x, z, 3) * 0.9) {
			// The edge is scattered: the wind did it.
			return depth == 0 || now.isAir() || now.liquid() ? ModBlocks.ASH.defaultBlockState() : now;
		}
		if (depth <= 1 + (int) (3 * random(seed, x, z, 4))) {
			double bare = noise(seed + 2, x / 13.0, z / 13.0);
			return bare > 0.8 ? Blocks.TUFF.defaultBlockState() : bare > 0.76 ? Blocks.CALCITE.defaultBlockState() : ModBlocks.ASH.defaultBlockState();
		}
		return (depth < 5 ? Blocks.TUFF : Blocks.CALCITE).defaultBlockState();
	}

	/** A few stones stand on the plain, thin and leaning together, never close to the middle. @return how high */
	private static int stone(int seed, int x, int z, double away) {
		int cellX = Math.floorDiv(x, 17);
		int cellZ = Math.floorDiv(z, 17);
		if (away < 22 || away > FADES + 10 || random(seed, cellX, cellZ, 5) > 0.3) {
			return 0;
		}
		double middleX = cellX * 17 + 5 + 7 * random(seed, cellX, cellZ, 6);
		double middleZ = cellZ * 17 + 5 + 7 * random(seed, cellX, cellZ, 7);
		double wide = 1.1 + 1.7 * random(seed, cellX, cellZ, 8);
		double out = Math.hypot(x - middleX, z - middleZ) / wide;
		return out >= 1 ? 0 : (int) Math.round((2.5 + 7 * random(seed, cellX, cellZ, 9)) * (1 - out * out) + random(seed, x, z, 10));
	}

	private static BlockState pillar(int seed, int x, int y, int z) {
		return (random(seed + y, x, z, 11) < 0.25 ? Blocks.TUFF : Blocks.CALCITE).defaultBlockState();
	}

	private static double noise(int seed, double x, double z) {
		int cellX = Mth.floor(x);
		int cellZ = Mth.floor(z);
		float inX = Mth.smoothstep((float) (x - cellX));
		float inZ = Mth.smoothstep((float) (z - cellZ));
		return Mth.lerp(inZ, Mth.lerp(inX, random(seed, cellX, cellZ, 1), random(seed, cellX + 1, cellZ, 1)), Mth.lerp(inX, random(seed, cellX, cellZ + 1, 1), random(seed, cellX + 1, cellZ + 1, 1)));
	}

	static double random(int seed, int x, int z, int salt) {
		int hash = (x * 734_287 ^ z * 912_271 ^ salt * 438_289) + seed;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_536.0;
	}
}
