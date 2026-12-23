package fr.vyral.protostar.hole;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.storage.LevelResource;

/** Finds where Aphélie will be: far from everybody, on dry land that nobody has ever seen, and without waking up a single chunk. */
final class ApheliaPlace {
	private static final int CANDIDATES = 16;
	private static final double AWAY = 10_000;
	private static final double MORE_OR_LESS = 1_000;
	/** Between its middle and the border of the world. */
	private static final double INSIDE = 300;
	/** The mountains are part of it. */
	private static final int WHOLE = 200;
	private static final int REGION = 512;
	private static final double GOLDEN = 2.39996;

	private ApheliaPlace() {
	}

	/** The same world always gives the same place, as long as nobody has been there. */
	static BlockPos choose(ServerLevel overworld) {
		RandomSource random = RandomSource.create(overworld.getSeed() ^ 0x4150_4845_4C49_4FL);
		BlockPos spawn = overworld.getRespawnData().pos();
		double turn = random.nextDouble() * Mth.TWO_PI;
		BlockPos best = null;
		int fewest = Integer.MAX_VALUE;
		for (int candidate = 0; candidate < CANDIDATES; candidate++) {
			double away = AWAY + (random.nextDouble() * 2 - 1) * MORE_OR_LESS;
			BlockPos place = inside(overworld.getWorldBorder(), spawn, turn + candidate * GOLDEN, away);
			int faults = faults(overworld, place);
			if (faults < fewest) {
				fewest = faults;
				best = place;
			}
			if (faults == 0) {
				break;
			}
		}
		return best.atY(ground(overworld, best));
	}

	/** In a small world, as far as it goes in that direction. */
	static BlockPos inside(WorldBorder border, BlockPos spawn, double angle, double away) {
		double inset = Math.min(INSIDE, (border.getMaxX() - border.getMinX()) / 4);
		double x = Math.cos(angle);
		double z = Math.sin(angle);
		double most = Math.min(room(spawn.getX(), x, border.getMinX() + inset, border.getMaxX() - inset), room(spawn.getZ(), z, border.getMinZ() + inset, border.getMaxZ() - inset));
		double far = Math.clamp(most, 0, away);
		return BlockPos.containing(spawn.getX() + x * far, 0, spawn.getZ() + z * far);
	}

	private static double room(double from, double way, double least, double most) {
		return Math.abs(way) < 1.0E-6 ? Double.MAX_VALUE : Math.max(0, ((way > 0 ? most : least) - from) / way);
	}

	/** The worst things weigh the most: somebody who was there, then water, then a village. */
	private static int faults(ServerLevel level, BlockPos place) {
		int faults = 0;
		Path regions = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
		for (int x = Math.floorDiv(place.getX() - WHOLE, REGION); x <= Math.floorDiv(place.getX() + WHOLE, REGION); x++) {
			for (int z = Math.floorDiv(place.getZ() - WHOLE, REGION); z <= Math.floorDiv(place.getZ() + WHOLE, REGION); z++) {
				faults += Files.exists(regions.resolve("r." + x + "." + z + ".mca")) ? 100 : 0;
			}
		}
		for (int step = 0; step < 9; step++) {
			double angle = step * Mth.TWO_PI / 8;
			double out = step == 0 ? 0 : Aphelia.RADIUS * 0.8;
			Holder<Biome> biome = biome(level, place.getX() + Math.cos(angle) * out, place.getZ() + Math.sin(angle) * out);
			faults += biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) ? step == 0 ? 20 : 4 : biome.is(BiomeTags.IS_BEACH) ? 2 : 0;
		}
		return faults + (hasBuildings(level, place) ? 3 : 0) + steepness(level, place);
	}

	/** One fault for every ten blocks between the lowest and the highest of its sides: a plain suits it better than a peak. */
	private static int steepness(ServerLevel level, BlockPos place) {
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		for (int step = 0; step < 6; step++) {
			double angle = step * Mth.TWO_PI / 6;
			int height = height(level, place.getX() + (int) (Math.cos(angle) * 75), place.getZ() + (int) (Math.sin(angle) * 75));
			low = Math.min(low, height);
			high = Math.max(high, height);
		}
		return (high - low) / 10;
	}

	private static int height(ServerLevel level, int x, int z) {
		return level.getChunkSource().getGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
	}

	private static Holder<Biome> biome(ServerLevel level, double x, double z) {
		return level.getChunkSource().getGenerator().getBiomeSource().createUncachedResolver(level.getChunkSource().randomState()).getNoiseBiome(Mth.floor(x) >> 2, level.getSeaLevel() >> 2, Mth.floor(z) >> 2);
	}

	private static boolean hasBuildings(ServerLevel level, BlockPos place) {
		ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
		Holder<Biome> biome = biome(level, place.getX(), place.getZ());
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			boolean seen = set.value().structures().stream().map(entry -> entry.structure().value()).anyMatch(structure -> structure.step() == GenerationStep.Decoration.SURFACE_STRUCTURES && structure.biomes().contains(biome));
			if (seen && state.hasStructureChunkInRange(set, place.getX() >> 4, place.getZ() >> 4, Aphelia.RADIUS / 16 + 1)) {
				return true;
			}
		}
		return false;
	}

	/** The height of the land, before it exists. */
	private static int ground(ServerLevel level, BlockPos place) {
		int sum = 0;
		for (int step = 0; step < 5; step++) {
			double angle = step * Mth.TWO_PI / 4;
			int out = step == 0 ? 0 : 40;
			sum += height(level, place.getX() + (int) (Math.cos(angle) * out), place.getZ() + (int) (Math.sin(angle) * out));
		}
		return Math.max(sum / 5, level.getMinY() + 8);
	}
}
