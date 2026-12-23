package fr.vyral.protostar.dome;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * What one walks on in a dome: three rings, the stairs between them and the feet of the cannons. The curves are those that are
 * drawn, cut into quarters of a block, so that nobody walks on air nor into a rail that nobody sees.
 */
public final class DomeWalk {
	/** The grating of the floors. */
	public static final double PLATE = 0.19;
	public static final double RAIL = 1.15;
	/** Nobody jumps over a rail by mistake. */
	private static final double RAIL_STOPS = 1.4;
	/** The lifts of light: how far from the middle, and how wide. */
	public static final double LIFT_AWAY = 47.9;
	public static final double LIFT_WIDE = 1.1;
	public static final int[] LIFTS = {3, 7};
	/** In front of a cannon, the ring goes further towards the middle: half of this balcony, and where it ends. Then the foot of the cannon. */
	public static final double BALCONY_SIDE = 4.4;
	public static final double BALCONY_NEAR = 42.4;
	public static final double FOOT_SIDE = 2.4;
	public static final double FOOT_NEAR = 45.8;
	public static final double FOOT_AWAY = 49.8;
	private static final double FOOT_HIGH = 3;
	/** What a step rises, and how far it goes. A player climbs it without a jump. */
	public static final double STEP = 0.5;
	private static final double TREAD = 0.8;
	private static final int CUTS = 4;
	/** Half of the grid of quarters of a block, and what it holds where there is no floor: nothing, or the light of a lift. */
	private static final int HALF = 56 * CUTS;
	private static final double[] NOWHERE = {};
	private static final double[] LIGHT = {};

	/** @param sector between two ribs: the first one is between the north and the north-east */
	public record Stairs(int sector, double from, double to, double near, double far) {
		public int steps() {
			return (int) Math.round((to - from) / STEP);
		}

		/** How much one step turns around the middle, in radians. */
		public double turn() {
			return TREAD / ((near + far) / 2);
		}

		/** Where the first step starts. */
		public double start() {
			return angleOfSector(sector) - steps() * turn() / 2;
		}

		/** The step at this place, or -1. */
		int at(double away, double angle) {
			if (away < near || away >= far) {
				return -1;
			}
			double turned = Mth.positiveModulo(angle - start(), 2 * Math.PI) / turn();
			return turned < steps() ? (int) turned : -1;
		}

		double height(int step) {
			return from + (step + 1) * STEP;
		}
	}

	public static final List<Stairs> STAIRS = stairs();

	/** By place, seen from the anchor. */
	private static final Long2ObjectMap<double[]> COLUMNS = new Long2ObjectOpenHashMap<>();
	private static final Long2ObjectMap<VoxelShape> SHAPES = new Long2ObjectOpenHashMap<>();
	private static final List<List<BlockPos>> BY_SIDE = new ArrayList<>();

	static {
		build();
	}

	private DomeWalk() {
	}

	private static List<Stairs> stairs() {
		List<Stairs> all = new ArrayList<>();
		for (int level = 0; level < 3; level++) {
			double below = level == 0 ? 0 : DomeShape.RINGS[level - 1][0] + PLATE;
			double edge = DomeShape.RINGS[level][2];
			for (int sector = level; sector < DomeShape.SIDES; sector += 4) {
				all.add(new Stairs(sector, below, DomeShape.RINGS[level][0] + PLATE, edge, edge + 2));
			}
		}
		return List.copyOf(all);
	}

	/** The middle of the space between two ribs. */
	public static double angleOfSector(int sector) {
		return Math.PI / 4 * (sector + 0.5);
	}

	/** The places that hold something to walk on around one rib, from the nearest one to the furthest. */
	public static List<BlockPos> places(int side) {
		return BY_SIDE.get(side);
	}

	public static boolean isPlace(BlockPos offset) {
		return COLUMNS.containsKey(offset.asLong());
	}

	/** What stops the feet at one place, or null when it holds nothing. */
	public static @Nullable VoxelShape shape(BlockPos offset) {
		long key = offset.asLong();
		double[] columns = COLUMNS.get(key);
		if (columns == null) {
			return null;
		}
		synchronized (SHAPES) {
			return SHAPES.computeIfAbsent(key, place -> join(columns));
		}
	}

	private static VoxelShape join(double[] columns) {
		VoxelShape shape = Shapes.empty();
		boolean[] done = new boolean[CUTS * CUTS];
		// Rows of columns of the same height are one box: a whole plate is one box, and not sixteen.
		for (int z = 0; z < CUTS; z++) {
			for (int x = 0; x < CUTS; x++) {
				int first = z * CUTS + x;
				if (done[first] || columns[first * 2 + 1] <= columns[first * 2]) {
					continue;
				}
				int wide = 1;
				while (x + wide < CUTS && !done[first + wide] && same(columns, first, first + wide)) {
					wide++;
				}
				int long_ = 1;
				while (z + long_ < CUTS && row(columns, done, first, first + long_ * CUTS, wide)) {
					long_++;
				}
				for (int row = 0; row < long_; row++) {
					for (int column = 0; column < wide; column++) {
						done[first + row * CUTS + column] = true;
					}
				}
				shape = Shapes.or(shape, Shapes.box((double) x / CUTS, columns[first * 2], (double) z / CUTS, (double) (x + wide) / CUTS, columns[first * 2 + 1], (double) (z + long_) / CUTS));
			}
		}
		return shape.optimize();
	}

	private static boolean row(double[] columns, boolean[] done, int first, int start, int wide) {
		for (int column = 0; column < wide; column++) {
			if (done[start + column] || !same(columns, first, start + column)) {
				return false;
			}
		}
		return true;
	}

	private static boolean same(double[] columns, int one, int other) {
		return columns[one * 2] == columns[other * 2] && columns[one * 2 + 1] == columns[other * 2 + 1];
	}

	// ---- The plan

	/** The floors above one point of the ground, from the lowest one. The last height is that of the solid foot of a cannon, on its own floor. */
	private static List<Double> floors(double x, double z) {
		double away = Math.sqrt(x * x + z * z);
		List<Double> floors = new ArrayList<>(4);
		if (!isNearRing(x, z)) {
			return floors;
		}
		double angle = DomeShape.angleOf(x, z);
		for (int level = 0; level < DomeShape.RINGS.length; level++) {
			double[] ring = DomeShape.RINGS[level];
			boolean there = away >= ring[1] && away < ring[2];
			if (level == DomeShape.MAIN) {
				double aside = away * Math.sin(DomeShape.between(angle, DomeShape.angle(DomeShape.side(angle))));
				there |= away < ring[1] && away * Math.cos(DomeShape.between(angle, DomeShape.angle(DomeShape.side(angle)))) >= BALCONY_NEAR && aside < BALCONY_SIDE;
			}
			boolean lift = inLift(x, z, LIFT_WIDE);
			// A landing between the light and the highest ring.
			there |= level == 2 && away >= ring[2] && away < LIFT_AWAY && inLift(x, z, LIFT_WIDE + 0.6);
			if (there && !lift) {
				floors.add(ring[0] + PLATE);
			}
		}
		for (Stairs stairs : STAIRS) {
			int step = stairs.at(away, angle);
			if (step >= 0) {
				floors.add(stairs.height(step));
			}
		}
		return floors;
	}

	private static boolean isNearRing(double x, double z) {
		double away = x * x + z * z;
		return away > 42 * 42 && away < 55 * 55;
	}

	private static boolean inLift(double x, double z, double wide) {
		for (int sector : LIFTS) {
			double angle = angleOfSector(sector);
			double dx = x - Math.sin(angle) * LIFT_AWAY;
			double dz = z + Math.cos(angle) * LIFT_AWAY;
			if (dx * dx + dz * dz < wide * wide) {
				return true;
			}
		}
		return false;
	}

	/** Whether the foot of a cannon stands there. */
	private static boolean solid(double x, double z) {
		double away = Math.sqrt(x * x + z * z);
		double angle = DomeShape.angleOf(x, z);
		return away >= FOOT_NEAR && away < FOOT_AWAY && away * Math.sin(DomeShape.between(angle, DomeShape.angle(DomeShape.side(angle)))) < FOOT_SIDE;
	}

	/** Whether one can go on from a floor towards the point beside it. */
	private static boolean goesOn(double floor, double[] beside) {
		if (floor < 1.2 || beside == LIGHT) {
			return true;
		}
		for (double other : beside) {
			if (Math.abs(other - floor) < STEP + 0.1) {
				return true;
			}
		}
		return false;
	}

	private static void build() {
		double cut = 1.0 / CUTS;
		// Every floor above every quarter of a block, looked for only once: the rails then ask their neighbours.
		double[][][] grid = new double[2 * HALF][2 * HALF][];
		for (int x = 0; x < 2 * HALF; x++) {
			for (int z = 0; z < 2 * HALF; z++) {
				double px = (x - HALF + 0.5) * cut;
				double pz = (z - HALF + 0.5) * cut;
				List<Double> floors = floors(px, pz);
				grid[x][z] = floors.isEmpty() ? isNearRing(px, pz) && inLift(px, pz, LIFT_WIDE) ? LIGHT : NOWHERE : floors.stream().mapToDouble(Double::doubleValue).toArray();
			}
		}
		for (int x = 1; x < 2 * HALF - 1; x++) {
			for (int z = 1; z < 2 * HALF - 1; z++) {
				for (double floor : grid[x][z]) {
					boolean rail = !goesOn(floor, grid[x + 1][z]) || !goesOn(floor, grid[x - 1][z]) || !goesOn(floor, grid[x][z + 1]) || !goesOn(floor, grid[x][z - 1]);
					boolean foot = Math.abs(floor - DomeShape.RINGS[DomeShape.MAIN][0] - PLATE) < 0.01 && solid((x - HALF + 0.5) * cut, (z - HALF + 0.5) * cut);
					// The middle of the dome is the middle of the anchor.
					int bx = Math.floorDiv(x - HALF + CUTS / 2, CUTS);
					int bz = Math.floorDiv(z - HALF + CUTS / 2, CUTS);
					int column = Math.floorMod(z - HALF + CUTS / 2, CUTS) * CUTS + Math.floorMod(x - HALF + CUTS / 2, CUTS);
					fill(bx, bz, column, floor - PLATE, floor + (foot ? FOOT_HIGH : rail ? RAIL_STOPS : 0));
				}
			}
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			BY_SIDE.add(new ArrayList<>());
		}
		for (long key : COLUMNS.keySet()) {
			BlockPos offset = BlockPos.of(key);
			BY_SIDE.get(DomeShape.side(DomeShape.angleOf(offset.getX(), offset.getZ()))).add(offset);
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			double middle = DomeShape.angle(side);
			BY_SIDE.get(side).sort(Comparator.<BlockPos>comparingDouble(offset -> DomeShape.between(DomeShape.angleOf(offset.getX(), offset.getZ()), middle)).thenComparingInt(BlockPos::getY).thenComparingLong(BlockPos::asLong));
		}
	}

	/** Writes one column into the blocks that it goes through. What stops the feet above a block belongs to it, as for a fence. */
	private static void fill(int x, int z, int column, double low, double high) {
		int first = (int) Math.floor(low + 1.0E-6);
		boolean tall = high - low > 2;
		int last = tall ? (int) Math.ceil(high) - 1 : first;
		for (int y = first; y <= last; y++) {
			double[] columns = COLUMNS.computeIfAbsent(BlockPos.asLong(x, y, z), key -> new double[CUTS * CUTS * 2]);
			double from = Math.max(0, low - y);
			double to = tall ? Math.min(1, high - y) : high - y;
			// Two floors in one block: the stairs, where they meet a ring.
			boolean empty = columns[column * 2 + 1] <= columns[column * 2];
			columns[column * 2] = empty ? from : Math.min(from, columns[column * 2]);
			columns[column * 2 + 1] = empty ? to : Math.max(to, columns[column * 2 + 1]);
		}
	}

	/** Whether a point is in the light of a lift. */
	public static boolean nearLift(double x, double z) {
		return inLift(x, z, LIFT_WIDE);
	}

	/** The floors that a pair of feet finds at one point, from the lowest one. For the tests and the automatic players. */
	public static List<Double> floorsAt(double x, double z) {
		List<Double> floors = floors(x, z);
		floors.sort(Comparator.naturalOrder());
		return floors;
	}
}
