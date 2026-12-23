package fr.vyral.protostar.aphelia;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * Turns the numbers of {@link AphelionShape} into blocks. The noise of the game makes hills and caves: it cannot tilt a slab, break a
 * wave or leave a road open, so this land has a generator of its own.
 */
public final class AphelionGenerator extends ChunkGenerator {
	public static final MapCodec<AphelionGenerator> CODEC = RecordCodecBuilder.mapCodec(fields -> fields.group(
			AphelionBiomes.CODEC.fieldOf("biomes").forGetter(generator -> generator.biomes)).apply(fields, fields.stable(AphelionGenerator::new)));
	static final int MIN_Y = -128;
	static final int HEIGHT = 512;

	private final AphelionBiomes biomes;
	private volatile AphelionShape shape = new AphelionShape(0);

	public AphelionGenerator(AphelionBiomes biomes) {
		super(biomes);
		this.biomes = biomes;
	}

	/** The game gives the seed of the world here, before it asks for the first chunk. */
	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
		shape = new AphelionShape((int) (seed ^ seed >>> 32));
		biomes.follow(shape);
		return super.createState(structures, random, seed);
	}

	public AphelionShape shape() {
		return shape;
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> possible) {
		return CompletableFuture.supplyAsync(() -> {
			fill(chunk);
			return chunk;
		}, Util.backgroundExecutor().forName("buildAphelion"));
	}

	private void fill(ChunkAccess chunk) {
		AphelionShape.Column column = new AphelionShape.Column();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int index = 0; index < 256; index++) {
			int x = chunk.getPos().getMinBlockX() + (index & 15);
			int z = chunk.getPos().getMinBlockZ() + (index >> 4);
			shape.column(x, z, column);
			for (int piece = 0; piece < column.count; piece++) {
				int top = Math.min(column.high[piece], MIN_Y + HEIGHT - 1);
				for (int y = Math.max(column.low[piece], MIN_Y); y <= top; y++) {
					chunk.setBlockState(pos.set(x, y, z), block(column, piece, x, y, z));
				}
			}
		}
	}

	/** What nature put there. Pieces that cross each other: the last one wins, as in {@link #fill}. */
	public static BlockState natural(AphelionShape.Column column, int x, int y, int z) {
		for (int piece = column.count - 1; piece >= 0; piece--) {
			if (y >= column.low[piece] && y <= column.high[piece]) {
				return block(column, piece, x, y, z);
			}
		}
		return Blocks.AIR.defaultBlockState();
	}

	private static BlockState block(AphelionShape.Column column, int piece, int x, int y, int z) {
		int deep = column.high[piece] - y;
		float bare = column.bare[piece];
		if (column.vein[piece] >= 0 && deep < 2) {
			return ModBlocks.GLOWING_VEIN.defaultBlockState();
		}
		int chance = chance(x, y, z);
		return (switch (column.kind[piece]) {
			case SEA -> ModBlocks.BLACK_GLASS;
			case ROAD -> deep == 0 ? chance < 90 + 120 * bare ? ModBlocks.ASH : ModBlocks.PALE_STONE : deep < 2 + (chance & 1) ? ModBlocks.PALE_STONE : ModBlocks.TORN_ROCK;
			case WOUND -> {
				if (bare > 0.5 + chance / 2_560F) {
					yield deep < 5 ? ModBlocks.BLACK_GLASS : ModBlocks.TORN_ROCK;
				}
				// Below, the beds of an old land, one over the other.
				yield deep < 2 + (chance & 1) ? ModBlocks.ASH : deep < 9 + (chance & 1) ? ModBlocks.PALE_STONE : Math.floorMod(y + (x + z >> 4), 23) < 5 ? ModBlocks.PALE_STONE : ModBlocks.TORN_ROCK;
			}
			case SLAB -> {
				if (deep < 3) {
					yield bare > 0.45 + chance / 1_280F ? ModBlocks.PALE_STONE : ModBlocks.ASH;
				}
				yield deep < 9 + (chance & 1) || deep > 15 && Math.floorMod(deep, 19) < 3 ? ModBlocks.PALE_STONE : ModBlocks.TORN_ROCK;
			}
		}).defaultBlockState();
	}

	/** From 0 to 255. */
	private static int chance(int x, int y, int z) {
		int hash = (x * 0x1B873593 ^ Integer.rotateLeft(z * 0xCC9E2D51, 13)) + y * 0x9E3779B1;
		hash = (hash ^ hash >>> 15) * 0x85EBCA6B;
		hash = (hash ^ hash >>> 13) * 0xC2B2AE35;
		return hash >>> 24;
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heights, RandomState random) {
		AphelionShape.Column column = new AphelionShape.Column();
		shape.column(x, z, column);
		int low = Math.max(MIN_Y, heights.getMinY());
		int size = Math.min(HEIGHT, heights.getHeight());
		NoiseColumn found = new NoiseColumn(low, size);
		boolean[] solid = new boolean[size];
		for (int piece = 0; piece < column.count; piece++) {
			for (int y = Math.max(low, column.low[piece]); y <= Math.min(low + size - 1, column.high[piece]); y++) {
				solid[y - low] = true;
			}
		}
		for (int index = 0; index < size; index++) {
			if (solid[index]) {
				found.setSolid(index + low);
			}
		}
		return found;
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> facts, RandomState random, BlockPos feet, SamplerContext context) {
	}

	/** Nothing was ever born here. */
	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getGenDepth() {
		return HEIGHT;
	}

	@Override
	public int getSeaLevel() {
		return MIN_Y;
	}

	@Override
	public int getMinY() {
		return MIN_Y;
	}
}
