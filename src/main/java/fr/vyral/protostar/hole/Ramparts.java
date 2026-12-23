package fr.vyral.protostar.hole;

import fr.vyral.protostar.aphelia.AphelionShape;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The mountains that a hole builds around Aphélie with all the ground that it ate: a third of the turn for each of them, from the
 * middle of its side outwards. Chunk after chunk, and when the range is whole, it starts again on top of it, then further out, on the
 * slabs that hang there. A pass stays open in front of the road that leads to the Rift.
 */
final class Ramparts {
	private static final double INSIDE = Aphelia.RADIUS;
	private static final double WIDE = 90;
	/** On each side of the direction of the hole. */
	private static final double REACH = Math.PI / 3;
	private static final double SUMMIT = 46;
	/** This many times over the same ground before it goes further. */
	private static final int STOREYS = 3;
	/** Half of the pass, at its bottom and at the top of its sides. */
	private static final double PASS = 13;
	private static final double PASS_OPENS = 52;
	/** Nothing is built closer to the top of the world. */
	private static final int SKY = 12;

	private Ramparts() {
	}

	private static double inner(int cursorRound) {
		return INSIDE + WIDE * (cursorRound / STOREYS);
	}

	/** The chunks of one round, in the order they are built. */
	static List<ChunkPos> chunks(int slot, int round) {
		double inner = inner(round);
		double outer = inner + WIDE;
		int far = (int) Math.ceil(outer / 16) + 1;
		List<ChunkPos> found = new ArrayList<>();
		for (int x = -far; x <= far; x++) {
			for (int z = -far; z <= far; z++) {
				ChunkPos chunk = new ChunkPos(x, z);
				double away = away(chunk);
				if (away > inner - 8 && away < outer + 8 && Math.abs(aside(chunk, slot)) < REACH + 8 / away) {
					found.add(chunk);
				}
			}
		}
		// Both sides of the range grow together, and each slice from the plain to the far side.
		found.sort(Comparator.<ChunkPos>comparingInt(chunk -> (int) (Math.abs(aside(chunk, slot)) * inner / 24)).thenComparingDouble(chunk -> away(chunk)));
		return found;
	}

	private static double away(ChunkPos chunk) {
		return Math.hypot(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
	}

	private static double aside(ChunkPos chunk, int slot) {
		return aside((double) chunk.getMiddleBlockX(), (double) chunk.getMiddleBlockZ(), slot);
	}

	private static double aside(double x, double z, int slot) {
		double turn = Math.atan2(z, x) - Aphelia.angle(slot);
		return Math.atan2(Math.sin(turn), Math.cos(turn));
	}

	/** How much higher the land becomes there, in blocks. */
	static int height(AphelionShape shape, int slot, int round, int x, int z) {
		double away = Math.hypot(x, z);
		double across = (away - inner(round)) / WIDE * 2 - 1;
		double aside = Math.abs(aside((double) x, (double) z, slot)) / REACH;
		if (Math.abs(across) >= 1 || aside >= 1) {
			return 0;
		}
		double fromRoad = x * shape.riftX() + z * shape.riftZ() > 0 ? Math.abs(-x * shape.riftZ() + z * shape.riftX()) / AphelionShape.RIFT_AWAY : PASS_OPENS;
		if (fromRoad < PASS) {
			return 0;
		}
		int seed = 7_919 + 31 * slot;
		// Ridges, not bumps: the highest where the noise turns back.
		double ridge = 0;
		double strength = 0.6;
		for (double size = 38; size > 8; size /= 2.1) {
			ridge += strength * (1 - Math.abs(2 * smooth(seed + (int) size, x / size, z / size) - 1));
			strength *= 0.5;
		}
		double slope = (1 - across * across) * (1 - Mth.smoothstep((float) Math.clamp((aside - 0.75) / 0.25, 0, 1))) * Mth.smoothstep((float) Math.clamp((fromRoad - PASS) / (PASS_OPENS - PASS), 0, 1));
		return (int) Math.round(SUMMIT * slope * (0.25 + 0.75 * ridge));
	}

	private static double smooth(int seed, double x, double z) {
		int cellX = Mth.floor(x);
		int cellZ = Mth.floor(z);
		float inX = Mth.smoothstep((float) (x - cellX));
		float inZ = Mth.smoothstep((float) (z - cellZ));
		return Mth.lerp(inZ, Mth.lerp(inX, random(seed, cellX, cellZ, 1), random(seed, cellX + 1, cellZ, 1)),
				Mth.lerp(inX, random(seed, cellX, cellZ + 1, 1), random(seed, cellX + 1, cellZ + 1, 1)));
	}

	private static double random(int seed, int x, int z, int salt) {
		int hash = (x * 734_287 ^ z * 912_271 ^ salt * 438_289) + seed;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_536.0;
	}

	/** Every free place of a chunk, which must be awake, from its ground to its new summit: layer after layer, so that nothing hangs in the air. */
	static List<BlockPos> places(ServerLevel level, AphelionShape shape, int slot, int round, ChunkPos chunk) {
		int[] ground = new int[256];
		int[] heights = new int[256];
		int most = 0;
		for (int column = 0; column < 256; column++) {
			int x = chunk.getMinBlockX() + (column & 15);
			int z = chunk.getMinBlockZ() + (column >> 4);
			ground[column] = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			// Over the void there is nothing to build on.
			heights[column] = ground[column] <= level.getMinY() ? 0 : Math.min(height(shape, slot, round, x, z), level.getMaxY() - SKY - ground[column]);
			most = Math.max(most, heights[column]);
		}
		List<BlockPos> places = new ArrayList<>();
		for (int layer = 0; layer < most; layer++) {
			for (int column = 0; column < 256; column++) {
				if (layer < heights[column]) {
					BlockPos pos = new BlockPos(chunk.getMinBlockX() + (column & 15), ground[column] + layer, chunk.getMinBlockZ() + (column >> 4));
					if (GiveBack.isFree(level, pos)) {
						places.add(pos);
					}
				}
			}
		}
		return places;
	}
}
