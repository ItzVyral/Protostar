package fr.vyral.protostar.aphelia;

/**
 * The land of Aphélie, as numbers only: what stands in each column, from the seed of the world. Slabs of land torn off and stopped
 * while they fell towards the Wound, a sea turned to glass in the middle of its storm, and one broken road that leads out.
 *
 * <p>No class of the game in here: the shapes can be drawn and checked without it. The generator, the Rift and the tests all ask
 * the same questions to the same numbers.
 */
public final class AphelionShape {
	/** What a piece of a column is made of. */
	public enum Kind {
		WOUND, SLAB, SEA, ROAD
	}

	/** Radius of the Wound, in blocks, where its edge is the closest. */
	public static final int WOUND = 206;
	private static final double WOUND_RAGGED = 26;
	/** The ground of its middle. */
	public static final int FLOOR = 60;
	/** From the middle of the Wound to the Rift. */
	public static final int RIFT_AWAY = 1_200;
	private static final double RIFT_PLACE = 30;
	private static final int SEA_LEVEL = 46;
	/** Between two waves. */
	private static final double SPACED = 138;
	/** The road is made of pieces this long, with a gap after each of them. */
	private static final int PIECE = 22;
	private static final int ROAD_STARTS = 190;
	private static final int ROAD_ENDS = RIFT_AWAY - 24;
	private static final int ROAD_LOW = 73;
	private static final int ROAD_HIGH = 92;
	private static final int HEADROOM = 9;

	/** The three sizes of slabs: how far apart, their radius, how high they hang, and how many of the places are taken close to the Wound, then far away. */
	private record Scale(int cell, double small, double big, double low, double high, double near, double far, int salt) {
	}

	private static final Scale[] SCALES = {new Scale(340, 84, 164, 30, 126, 0.92, 0.34, 11), new Scale(180, 26, 64, -10, 200, 0.62, 0.32, 12), new Scale(78, 6, 23, -34, 240, 0.52, 0.28, 13)};
	/** The longest side of a slab, as a part of its radius, with the most that its edge may wander. */
	private static final double LONG = 1.55;
	private static final double WANDERS = 1.4;

	/** A slab, once chosen. The first axis points to the Wound. */
	private record Slab(double x, double z, double y, double radius, double inX, double inZ, double dips, double leans, int seed, double cut, double dropped, int scale) {
	}

	/** What stands in one column, from the bottom up is not promised. The top of a piece is its last block. */
	public static final class Column {
		private static final int MOST = 24;
		public final int[] low;
		public final int[] high;
		public final Kind[] kind;
		/** How deep under its top the light shows, or -1. */
		public final int[] vein;
		/** Between 0 and 1: ash at 0, bare at 1. */
		public final float[] bare;
		public int count;

		public Column() {
			this(MOST);
		}

		public Column(int most) {
			low = new int[most];
			high = new int[most];
			kind = new Kind[most];
			vein = new int[most];
			bare = new float[most];
		}

		private void add(double from, double to, Kind what, int light, double naked) {
			int bottom = (int) Math.ceil(from);
			int top = (int) Math.floor(to);
			if (top >= bottom && count < MOST) {
				low[count] = bottom;
				high[count] = top;
				kind[count] = what;
				vein[count] = light;
				bare[count++] = (float) naked;
			}
		}

		/** Takes away everything between two heights. */
		private void open(int from, int to) {
			for (int piece = count - 1; piece >= 0; piece--) {
				if (low[piece] > to || high[piece] < from) {
					continue;
				}
				int top = high[piece];
				if (low[piece] < from) {
					high[piece] = from - 1;
					vein[piece] = -1;
					if (top > to && count < MOST) {
						low[count] = to + 1;
						high[count] = top;
						kind[count] = kind[piece];
						vein[count] = vein[piece];
						bare[count++] = bare[piece];
					}
				} else if (top > to) {
					low[piece] = to + 1;
				} else {
					count--;
					low[piece] = low[count];
					high[piece] = high[count];
					kind[piece] = kind[count];
					vein[piece] = vein[count];
					bare[piece] = bare[count];
				}
			}
		}

		/** The highest block of all, or a very low number when there is only the void. */
		public int top() {
			int found = Integer.MIN_VALUE;
			for (int piece = 0; piece < count; piece++) {
				found = Math.max(found, high[piece]);
			}
			return found;
		}
	}

	private final int seed;
	private final double riftAngle;
	private final double riftX;
	private final double riftZ;
	private final double seaAngle;
	private final int[] roadHeights;
	private final int[] roadGaps;

	public AphelionShape(int seed) {
		this.seed = seed;
		riftAngle = random(1, 2, 3) * Math.PI * 2;
		riftX = Math.cos(riftAngle);
		riftZ = Math.sin(riftAngle);
		seaAngle = random(4, 5, 6) * Math.PI * 2;
		int pieces = (ROAD_ENDS - ROAD_STARTS) / PIECE + 2;
		roadHeights = new int[pieces];
		roadGaps = new int[pieces];
		int height = ROAD_LOW;
		for (int piece = 0; piece < pieces; piece++) {
			// Never more than one step at a time, and it always arrives at the height of the Rift.
			double wanted = ROAD_LOW + (ROAD_HIGH - ROAD_LOW) * Math.min(1, piece / (pieces - 6.0)) + 5 * Math.sin(piece * 0.55) * Math.sin(Math.PI * Math.min(1, piece / (pieces - 5.0)));
			height += Integer.signum((int) Math.round(wanted) - height);
			roadHeights[piece] = piece >= pieces - 3 ? Math.max(height, ROAD_HIGH - Math.max(0, pieces - 3 - piece)) : height;
			roadGaps[piece] = piece < 2 || piece >= pieces - 3 ? 0 : 1 + (int) (2 * random(piece, 7, 8));
		}
	}

	// ---- Numbers

	private double random(int x, int z, int salt) {
		int hash = (x * 734_287 ^ z * 912_271 ^ salt * 438_289) + seed;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		hash = (hash ^ hash >>> 15) * 1_103_515_245;
		return ((hash ^ hash >>> 16) & 0xFFFFFF) / 16_777_216.0;
	}

	/** Between 0 and 1, soft from one whole place to the next. */
	private double noise(double x, double z, int salt) {
		int cellX = (int) Math.floor(x);
		int cellZ = (int) Math.floor(z);
		double inX = x - cellX;
		double inZ = z - cellZ;
		inX = inX * inX * (3 - 2 * inX);
		inZ = inZ * inZ * (3 - 2 * inZ);
		double near = random(cellX, cellZ, salt) + (random(cellX + 1, cellZ, salt) - random(cellX, cellZ, salt)) * inX;
		double far = random(cellX, cellZ + 1, salt) + (random(cellX + 1, cellZ + 1, salt) - random(cellX, cellZ + 1, salt)) * inX;
		return near + (far - near) * inZ;
	}

	/** Sharp crests: 1 on a line, less on both sides of it. */
	private double ridge(double x, double z, int salt) {
		return 1 - Math.abs(2 * noise(x, z, salt) - 1);
	}

	private static double smooth(double value, double from, double to) {
		double t = Math.clamp((value - from) / (to - from), 0, 1);
		return t * t * (3 - 2 * t);
	}

	// ---- Where things are

	public double riftX() {
		return riftX * RIFT_AWAY;
	}

	public double riftZ() {
		return riftZ * RIFT_AWAY;
	}

	/** The ground in front of the Rift. */
	public int riftFloor() {
		return ROAD_HIGH;
	}

	/** How much of a sea a place is: a coast is around 0. */
	public double sea(double x, double z) {
		double away = Math.hypot(x, z);
		if (away < 420) {
			return -1;
		}
		// No sea across the road: it would be a second way out, and the first one would look poor.
		double along = x * riftX + z * riftZ;
		double aside = Math.abs(-x * riftZ + z * riftX);
		double kept = along > 0 && along < RIFT_AWAY + 300 ? 1 - smooth(aside, 170, 330) : 0;
		return noise(x / 880, z / 880, 21) * 0.7 + noise(x / 310, z / 310, 22) * 0.3 - 0.54 - kept - 0.3 * (1 - smooth(away, 420, 600));
	}

	// ---- One column

	/** @param out what stands there, in place of what it held */
	public void column(int x, int z, Column out) {
		out.count = 0;
		double away = Math.hypot(x, z);
		double sea = sea(x, z);
		if (sea > -0.012) {
			glass(x, z, sea, out);
		}
		if (away > WOUND - 40) {
			for (int index = 0; index < SCALES.length; index++) {
				slabs(x, z, index, out);
			}
		}
		if (away < WOUND + WOUND_RAGGED * 1.2) {
			wound(x, z, away, out);
		}
		double along = x * riftX + z * riftZ;
		if (along > ROAD_STARTS - 20 && along < RIFT_AWAY + 80) {
			road(x, z, along, out);
		}
	}

	private void wound(int x, int z, double away, Column out) {
		double turn = Math.atan2(z, x);
		// Whole pieces of its edge have fallen off.
		double edge = WOUND + WOUND_RAGGED * (noise(x / 47.0 + 40, z / 47.0 + 40, 31) - 0.35) + 12 * (noise(x / 9.0, z / 9.0, 32) - 0.5);
		if (away > edge) {
			return;
		}
		double near = away / edge;
		// Rays of what splashed when it opened: high and sharp close to the edge.
		double ray = Math.pow(ridge(turn * 9 + 60, away / 210, 33), 5);
		double top = FLOOR + 15 * smooth(away, 62, 196) - 5 * Math.exp(-away * away / 700) + 1.3 * Math.sin(away * 0.24 + 2.5 * noise(x / 40.0, z / 40.0, 34)) * smooth(away, 20, 60)
				+ ray * 11 * smooth(away, 90, 190) + 9 * Math.pow(ridge(x / 21.0, z / 21.0, 35), 3) * smooth(near, 0.84, 0.96) + 2.2 * (noise(x / 15.0, z / 15.0, 36) - 0.5);
		double under = FLOOR + 6 - 62 * Math.pow(1 - near * near, 1.25) - 12 * noise(x / 13.0, z / 13.0, 42) - (26 + 44 * (1 - near)) * Math.pow(ridge(x / 15.0, z / 15.0, 37), 5);
		// The floor is split from the middle outwards, and one sees what burns below.
		double wobble = 0.35 * noise(away / 34, turn * 2 + 20, 38);
		double line = Math.abs(((turn / (Math.PI * 2) * 11 + wobble) % 1 + 1) % 1 - 0.5) * Math.PI * 2 * away / 11;
		int light = -1;
		if (away > 46 && away < edge - 9 && line < 1.1 + 1.2 * noise(x / 13.0, z / 13.0, 39)) {
			double deep = 4 + 9 * noise(x / 11.0, z / 11.0, 40);
			top -= deep;
			light = 0;
		}
		// Where the road leaves, somebody can walk: a plain slope, up to its first stone.
		double fromRoad = x * riftX + z * riftZ > 0 ? Math.abs(-x * riftZ + z * riftX) : 90;
		if (fromRoad < 34) {
			double wild = smooth(fromRoad, 7, 34);
			double calm = FLOOR + (ROAD_LOW - FLOOR) * smooth(away, 56, ROAD_STARTS) - 5 * Math.exp(-away * away / 700);
			top = calm + (top - calm) * wild;
			light = wild < 0.6 ? -1 : light;
		}
		out.add(under, top, Kind.WOUND, light, Math.max(ray * 1.6 * smooth(away, 48, 100), noise(x / 26.0, z / 26.0, 41) * 0.62 + 0.5 * Math.exp(-away * away / 2_600)));
	}

	private void slabs(int x, int z, int index, Column out) {
		Scale scale = SCALES[index];
		int cellX = Math.floorDiv(x, scale.cell);
		int cellZ = Math.floorDiv(z, scale.cell);
		for (int nextX = -1; nextX <= 1; nextX++) {
			for (int nextZ = -1; nextZ <= 1; nextZ++) {
				Slab slab = slab(cellX + nextX, cellZ + nextZ, index);
				if (slab != null) {
					double farX = x - slab.x;
					double farZ = z - slab.z;
					double most = slab.radius * LONG * WANDERS;
					if (farX * farX + farZ * farZ < most * most) {
						slab(x, z, farX, farZ, slab, out);
					}
				}
			}
		}
	}

	private Slab slab(int cellX, int cellZ, int index) {
		Scale scale = SCALES[index];
		int salt = scale.salt * 100;
		double x = (cellX + 0.5 + 0.62 * (random(cellX, cellZ, salt) - 0.5)) * scale.cell;
		double z = (cellZ + 0.5 + 0.62 * (random(cellX, cellZ, salt + 1) - 0.5)) * scale.cell;
		double away = Math.hypot(x, z);
		double far = smooth(away, 500, 5_000);
		if (random(cellX, cellZ, salt + 2) > scale.near + (scale.far - scale.near) * far) {
			return null;
		}
		double size = random(cellX, cellZ, salt + 3);
		double radius = (scale.small + (scale.big - scale.small) * size * size) * (1 - 0.45 * far);
		double y = scale.low + (scale.high - scale.low) * random(cellX, cellZ, salt + 4);
		// The Wound stays alone in the middle of its hole, and the sea only has what still flies over it.
		if (away - radius * LONG < WOUND + 34 || sea(x, z) > -0.05 && (index < 2 || y < 124)) {
			return null;
		}
		double inX = -x / away;
		double inZ = -z / away;
		// Its nose is lower than its tail: it was falling.
		double dips = 0.08 + 0.36 * random(cellX, cellZ, salt + 5);
		double leans = 0.4 * (random(cellX, cellZ, salt + 6) - 0.5);
		boolean broken = index < 2 && random(cellX, cellZ, salt + 7) < 0.55;
		return new Slab(x, z, y, radius, inX, inZ, dips, leans, salt + (cellX * 31 ^ cellZ * 17) % 97, broken ? 0.7 * (random(cellX, cellZ, salt + 8) - 0.5) : 9, broken ? 5 + 15 * random(cellX, cellZ, salt + 9) : 0, index);
	}

	private void slab(int x, int z, double farX, double farZ, Slab slab, Column out) {
		double along = farX * slab.inX + farZ * slab.inZ;
		double aside = -farX * slab.inZ + farZ * slab.inX;
		double nose = along / (slab.radius * LONG);
		double wide = slab.radius * 0.92 * (1 - 0.45 * Math.clamp(nose, 0, 1));
		double wander = 0.4 * (noise(farX / slab.radius * 2.6 + 50, farZ / slab.radius * 2.6 + 50, slab.seed) - 0.5) + 0.2 * (noise(farX / 13 + 70, farZ / 13 + 70, slab.seed + 1) - 0.5);
		// The tail is torn into long fingers: that is where it was held.
		wander += 0.5 * smooth(-nose, 0.35, 1) * (ridge(aside / (slab.radius * 0.16), 3.3, slab.seed + 2) - 0.55);
		// Broken like a plate: straight edges first, then what the fall has eaten of them.
		double beside = aside / wide;
		double broken = 0;
		for (int side = 0; side < 7; side++) {
			double turn = (side + 0.8 * random(side, slab.seed, 60)) * Math.PI * 2 / 7;
			broken = Math.max(broken, (nose * Math.cos(turn) + beside * Math.sin(turn)) / (0.68 + 0.3 * random(side, slab.seed, 61)));
		}
		double out_ = broken * 0.8 + 0.2 * Math.sqrt(nose * nose + beside * beside) - wander;
		if (out_ >= 1) {
			return;
		}
		double plane = slab.y - slab.dips * along + slab.leans * aside;
		double crack = nose - slab.cut - 0.1 * (noise(aside / 17 + 90, 1.5, slab.seed + 3) - 0.5) - 0.12 * aside / slab.radius;
		double gap = (3 + 0.05 * slab.radius) / (slab.radius * LONG);
		if (slab.cut < 1) {
			if (Math.abs(crack) < gap) {
				return;
			}
			// The half that broke off is a little further down.
			plane -= crack > 0 ? slab.dropped : 0;
		}
		double inner = 1 - Math.max(0, out_) * Math.max(0, out_);
		double hills = slab.scale == 2 ? 3 * noise(x / 9.0, z / 9.0, 51) : 17 * noise(x / 58.0, z / 58.0, 51) + 10 * Math.pow(ridge(x / 44.0, z / 44.0, 52), 3) + 3 * noise(x / 12.0, z / 12.0, 53);
		double top = plane + (hills - (slab.scale == 2 ? 1 : 9)) - 5 * Math.pow(Math.max(0, out_), 9);
		double thick = slab.radius * (0.07 + 0.2 * inner);
		// Below, what tore: long teeth, thicker where the slab was the thickest.
		double teeth = (0.5 * slab.radius + 10) * Math.pow(ridge(x / 13.0, z / 13.0, 54), 4) * (0.25 + 0.75 * inner) * noise(x / 41.0, z / 41.0, 62) * 1.7 + 8 * noise(x / 6.0, z / 6.0, 55);
		double under = plane - 3 - thick - teeth;
		int light = -1;
		if (slab.scale < 2 && out_ < 0.8) {
			double line = Math.abs(noise(x / 37.0, z / 37.0, 56) - 0.5) + 0.35 * Math.abs(noise(x / 11.0, z / 11.0, 57) - 0.5) * 0.12;
			if (line < 0.016) {
				top -= (5 + 12 * noise(x / 23.0, z / 23.0, 58)) * smooth(0.8 - out_, 0, 0.12);
				light = 0;
			}
		}
		out.add(under, top, Kind.SLAB, light, 0.35 * noise(x / 19.0, z / 19.0, 59) + 0.9 * smooth(out_, 0.72, 1));
	}

	/** A plain of glass, and waves that were about to break. Each of them is a slope, a crest that leans over, and the hollow under it. */
	private void glass(int x, int z, double sea, Column out) {
		double shore = smooth(sea, -0.012, 0.03);
		if (shore < noise(x / 12.0, z / 12.0, 61) * 0.98) {
			return;
		}
		double u = x * Math.cos(seaAngle) + z * Math.sin(seaAngle);
		double v = -x * Math.sin(seaAngle) + z * Math.cos(seaAngle);
		double under = SEA_LEVEL - 9 - 7 * noise(x / 21.0, z / 21.0, 62) - 24 * Math.pow(ridge(x / 14.0, z / 14.0, 63), 5);
		double swell = SEA_LEVEL + 2.2 * Math.sin(u / 11 + 3 * noise(x / 60.0, z / 60.0, 64)) + 2.5 * noise(x / 27.0, z / 27.0, 65);
		double bent = u + 46 * (noise(v / 170, 4.4, 66) - 0.5) + 9 * noise(v / 31, 5.5, 67);
		int row = (int) Math.floor(bent / SPACED);
		double at = bent - row * SPACED;
		double strength = noise(v / 128 + row * 7.7, row * 3.1, 68);
		double tall = (24 + 42 * random(row, 9, 69)) * smooth(strength, 0.32, 0.6) * smooth(sea, 0.02, 0.09);
		double crest = 92;
		double slope = Math.min(crest, tall * 2.2);
		if (tall < 7) {
			out.add(under, swell + tall * Math.exp(-(at - crest) * (at - crest) / 300), Kind.SEA, -1, 1);
			return;
		}
		double tube = tall * 0.37;
		double tubeAt = crest + tall * 0.27;
		double tubeHigh = SEA_LEVEL + tall * 0.43;
		double tip = tubeAt + tube * (0.75 + 0.5 * noise(v / 7, 8.8, 70));
		double rise = Math.clamp((at - (crest - slope)) / slope, 0, 1);
		double water = swell + tall * rise * rise * (1.75 - 0.75 * rise);
		if (at > crest) {
			double over = (at - crest) / (tip - crest);
			water = over >= 1 ? swell : SEA_LEVEL + tall * (1 - 0.42 * over * over) + 3 * noise(x / 3.0, z / 3.0, 71) * over;
		}
		double across = at - tubeAt;
		if (Math.abs(across) >= tube || water <= swell) {
			// In front of the wave there is only the sea.
			out.add(under, at > tubeAt + tube ? swell : water, Kind.SEA, -1, 1);
			return;
		}
		double hollow = Math.sqrt(tube * tube - across * across);
		out.add(under, across > 0 ? swell : Math.max(swell, tubeHigh - hollow), Kind.SEA, -1, 1);
		out.add(tubeHigh + hollow, water, Kind.SEA, -1, 1);
	}

	/** Where the middle of the road is, aside from the straight line. */
	private double bend(double along) {
		double free = smooth(along, ROAD_STARTS, ROAD_STARTS + 90) * (1 - smooth(along, ROAD_ENDS - 90, ROAD_ENDS));
		return free * (24 * Math.sin(along / 97 + random(1, 1, 81) * 6) + 9 * Math.sin(along / 37 + random(2, 2, 81) * 6));
	}

	private void road(int x, int z, double along, Column out) {
		double aside = -x * riftZ + z * riftX;
		double fromRift = Math.hypot(along - RIFT_AWAY, aside);
		if (fromRift < RIFT_PLACE * 2.6) {
			// Nothing stands between the eye and the Rift.
			out.open(ROAD_HIGH - 26, 400);
		}
		double edge = RIFT_PLACE + 8 * (noise(x / 8.0, z / 8.0, 82) - 0.5);
		if (fromRift < edge) {
			double near = fromRift / edge;
			out.add(ROAD_HIGH - 5 - 30 * Math.pow(1 - near * near, 0.7) - 13 * Math.pow(ridge(x / 6.0, z / 6.0, 83), 4), ROAD_HIGH - (near > 0.86 ? 1 : 0), Kind.ROAD, -1, noise(x / 9.0, z / 9.0, 84));
			return;
		}
		if (along < ROAD_STARTS || along > RIFT_AWAY) {
			return;
		}
		double off = Math.abs(aside - bend(along));
		int piece = (int) ((along - ROAD_STARTS) / PIECE);
		double at = along - ROAD_STARTS - piece * PIECE;
		double wide = 4.2 + 3.6 * random(piece, 3, 85) + 1.6 * (noise(x / 4.0, z / 4.0, 86) - 0.5);
		int height = roadHeights[piece];
		if (off < wide + 3) {
			out.open(height + 1, height + HEADROOM);
		}
		if (off < wide && at < PIECE - roadGaps[piece]) {
			double near = off / wide;
			double end = Math.min(at, PIECE - at) / PIECE;
			out.add(height - 2.5 - 7 * Math.sqrt(1 - near * near) * (0.4 + 2 * end) - 6 * Math.pow(ridge(x / 5.0, z / 5.0, 87), 3), height, Kind.ROAD, -1, noise(x / 7.0, z / 7.0, 88));
		}
	}
}
