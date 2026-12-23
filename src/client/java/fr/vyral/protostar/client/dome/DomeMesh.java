package fr.vyral.protostar.client.dome;

import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.DomeWalk;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * Every wall of a dome, written once and for all. Each corner knows two places, and the shader takes it from the second one to the
 * first one as its part unfolds, closes or opens: nothing is computed again while it moves. See dome.vsh, which reads exactly this.
 */
final class DomeMesh {
	/** What a wall is made of: see dome.fsh. */
	static final int HOUSING = 0;
	static final int STRIP = 1;
	static final int LOUVRE = 2;
	static final int BRASS = 3;
	static final int PLATE = 4;
	static final int LATTICE = 5;
	static final int ARMOR = 6;
	static final int RING = 7;
	static final int EMBER = 8;
	static final int VIOLET = 9;
	static final int GRATE = 10;
	static final int RAIL = 11;
	static final int SHELL = 12;
	static final int DARK = 13;
	static final int GUIDE = 14;
	static final int SCREEN = 15;
	static final int GLIMMER = 16;

	/** What moves it: see dome.vsh. */
	static final int BY_RIB = 0;
	static final int BY_SHUTTER = 1;
	static final int BY_UPPER_CAP = 2;
	static final int BY_LOWER_CAP = 3;
	static final int BY_CANNON = 4;
	static final int BY_FOOT = 5;
	static final int BY_CROWN = 6;
	static final int BY_WALKWAY = 7;

	static final int VERTEX = 44;

	private static final int RIB_PIECES = 36;
	/** The ribs end inside the ring of the crown, never in its opening. */
	private static final double RIB_END = Math.toRadians(78.4);
	/** Where the doors with their slats end, and the plain plates start. */
	private static final double DOORS = 55;
	private static final int LEAVES = 6;
	private static final double SLAT = 1.7;
	static final double CAP_HEIGHT = 58;
	static final double CAP_RADIUS = 24;
	private static final int CAP_ROWS = 5;
	private static final int CAP_COLUMNS = 20;

	private ByteBuffer data = ByteBuffer.allocateDirect(1 << 22).order(ByteOrder.nativeOrder());
	private int material;
	private int group;
	private int side;
	private int order;
	/** What the strips give to it, and how deep it lies. */
	private double strip;
	private double open = 1;
	private int extra;
	/** The first corner of the shutters: they are not drawn at all while they are open. */
	private int shutters;

	private final double[] thetas = new double[RIB_PIECES + 1];
	private final double[] lengths = new double[RIB_PIECES + 1];

	private DomeMesh() {
	}

	/** @param shutters where the shutters start, in corners. They come last */
	record Built(ByteBuffer data, int corners, int shutters) {
	}

	static Built build() {
		DomeMesh mesh = new DomeMesh();
		mesh.measure();
		for (int side = 0; side < DomeShape.SIDES; side++) {
			mesh.rib(side);
		}
		mesh.crown();
		mesh.upperCap();
		mesh.lowerCap();
		mesh.desks();
		for (int side = 0; side < DomeShape.SIDES; side++) {
			mesh.cannon(side);
			mesh.foot(side);
		}
		mesh.walkways();
		mesh.shutters = mesh.corners();
		for (int side = 0; side < DomeShape.SIDES; side++) {
			mesh.shutter(side);
		}
		int corners = mesh.corners();
		mesh.data.flip();
		return new Built(mesh.data, corners, mesh.shutters);
	}

	private int corners() {
		return data.position() / VERTEX;
	}

	// ---- Writing

	private record Corner(Vec3 place, Vec3 before, double u, double v, double strip) {
	}

	private DomeMesh of(int material, int group, int side) {
		this.material = material;
		this.group = group;
		this.side = side;
		order = 0;
		strip = 0;
		open = 1;
		extra = 0;
		return this;
	}

	private DomeMesh with(int material) {
		this.material = material;
		return this;
	}

	private void write(Corner corner, Vec3 facing) {
		if (data.remaining() < VERTEX) {
			ByteBuffer larger = ByteBuffer.allocateDirect(data.capacity() * 2).order(ByteOrder.nativeOrder());
			data.flip();
			larger.put(data);
			data = larger;
		}
		data.putFloat((float) corner.place.x).putFloat((float) corner.place.y).putFloat((float) corner.place.z);
		data.putFloat((float) corner.before.x).putFloat((float) corner.before.y).putFloat((float) corner.before.z);
		data.put(signed(facing.x)).put(signed(facing.y)).put(signed(facing.z)).put((byte) 0);
		data.putFloat((float) corner.u).putFloat((float) corner.v);
		data.put((byte) material).put((byte) group).put((byte) side).put((byte) order);
		data.put(unsigned(corner.strip)).put(unsigned(open)).put((byte) extra).put((byte) 0);
	}

	private static byte signed(double value) {
		return (byte) Math.round(Math.clamp(value, -1, 1) * 127);
	}

	private static byte unsigned(double value) {
		return (byte) Math.round(Math.clamp(value, 0, 1) * 255);
	}

	private void quad(Corner a, Corner b, Corner c, Corner d) {
		quad(a, b, c, d, c.place.subtract(a.place).cross(d.place.subtract(b.place)).normalize());
	}

	private void quad(Corner a, Corner b, Corner c, Corner d, Vec3 facing) {
		write(a, facing);
		write(b, facing);
		write(c, facing);
		write(d, facing);
	}

	/** A straight beam between two points, in its two poses. {@code away} is roughly where its first face looks. */
	private void beam(Vec3 from, Vec3 to, Vec3 fromBefore, Vec3 toBefore, Vec3 away, double wide, double thick) {
		Vec3[] now = section(from, to, away, wide, thick);
		Vec3[] before = section(fromBefore, toBefore, away, wide, thick);
		double length = from.distanceTo(to);
		for (int face = 0; face < 4; face++) {
			Vec3 one = now[face];
			Vec3 two = now[(face + 1) % 4];
			Vec3 oneBefore = before[face];
			Vec3 twoBefore = before[(face + 1) % 4];
			double across = one.distanceTo(two);
			quad(new Corner(from.add(one), fromBefore.add(oneBefore), 0, 0, strip), new Corner(from.add(two), fromBefore.add(twoBefore), across, 0, strip),
					new Corner(to.add(two), toBefore.add(twoBefore), across, length, strip), new Corner(to.add(one), toBefore.add(oneBefore), 0, length, strip), one.add(two).normalize());
		}
	}

	private void beam(Vec3 from, Vec3 to, Vec3 away, double wide, double thick) {
		beam(from, to, from, to, away, wide, thick);
	}

	private static Vec3[] section(Vec3 from, Vec3 to, Vec3 away, double wide, double thick) {
		Vec3 along = to.subtract(from);
		along = along.lengthSqr() < 1.0E-6 ? new Vec3(0, 1, 0) : along.normalize();
		Vec3 aside = along.cross(away);
		aside = aside.lengthSqr() < 1.0E-6 ? along.cross(new Vec3(1, 0, 0.3)).normalize() : aside.normalize();
		Vec3 up = aside.cross(along).normalize().scale(thick / 2);
		aside = aside.scale(wide / 2);
		return new Vec3[] {up.add(aside), up.subtract(aside), up.scale(-1).subtract(aside), aside.subtract(up)};
	}

	private interface Place {
		Vec3 at(double x, double y, double z);
	}

	/** A box along three axes of its own, without the faces that nobody can see. */
	private void box(Place place, double x1, double y1, double z1, double x2, double y2, double z2) {
		Vec3 origin = place.at(0, 0, 0);
		Vec3 x = place.at(1, 0, 0).subtract(origin);
		Vec3 y = place.at(0, 1, 0).subtract(origin);
		Vec3 z = place.at(0, 0, 1).subtract(origin);
		face(place, new double[][] {{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}}, 0, 2, y);
		face(place, new double[][] {{x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}, {x1, y1, z2}}, 0, 2, y.scale(-1));
		face(place, new double[][] {{x1, y1, z1}, {x2, y1, z1}, {x2, y2, z1}, {x1, y2, z1}}, 0, 1, z.scale(-1));
		face(place, new double[][] {{x1, y1, z2}, {x2, y1, z2}, {x2, y2, z2}, {x1, y2, z2}}, 0, 1, z);
		face(place, new double[][] {{x1, y1, z1}, {x1, y1, z2}, {x1, y2, z2}, {x1, y2, z1}}, 2, 1, x.scale(-1));
		face(place, new double[][] {{x2, y1, z1}, {x2, y1, z2}, {x2, y2, z2}, {x2, y2, z1}}, 2, 1, x);
	}

	private void face(Place place, double[][] points, int u, int v, Vec3 facing) {
		Corner[] corners = new Corner[4];
		for (int point = 0; point < 4; point++) {
			Vec3 at = place.at(points[point][0], points[point][1], points[point][2]);
			corners[point] = new Corner(at, at, points[point][u], points[point][v], strip);
		}
		quad(corners[0], corners[1], corners[2], corners[3], facing);
	}

	// ---- The curve

	/** Cuts the ribs into pieces of the same length. */
	private void measure() {
		int steps = 4_000;
		double[] along = new double[steps + 1];
		for (int step = 1; step <= steps; step++) {
			double theta = RIB_END * (step - 0.5) / steps;
			along[step] = along[step - 1] + Math.hypot(DomeShape.WIDE * Math.sin(theta), DomeShape.HIGH * Math.cos(theta)) * RIB_END / steps;
		}
		int step = 0;
		for (int piece = 0; piece <= RIB_PIECES; piece++) {
			double wanted = along[steps] * piece / RIB_PIECES;
			while (step < steps && along[step] < wanted) {
				step++;
			}
			thetas[piece] = RIB_END * step / steps;
			lengths[piece] = wanted;
		}
	}

	/** Away from the axis and above the ground, for a point at some depth under the shell, counted inwards. */
	private static double[] profile(double theta, double depth) {
		double x = DomeShape.HIGH * Math.cos(theta);
		double y = DomeShape.WIDE * Math.sin(theta);
		double length = Math.hypot(x, y);
		return new double[] {DomeShape.WIDE * Math.cos(theta) - depth * x / length, DomeShape.HIGH * Math.sin(theta) - depth * y / length};
	}

	/** A point of a rib: beside its middle line, and under the shell. Below the ground, it goes straight down. */
	private static Vec3 onRib(double angle, double theta, double aside, double depth) {
		double[] place = profile(Math.max(0, theta), depth);
		Vec3 out = DomeShape.out(angle);
		return new Vec3(out.x * place[0] - out.z * aside, theta < 0 ? theta : place[1], out.z * place[0] + out.x * aside);
	}

	private static double thetaAt(double height) {
		return Math.asin(Math.clamp(height / DomeShape.HIGH, 0, 1));
	}

	// ---- The ribs

	/** Its section, from one side to the other: beside, inwards, then what it is made of up to the next point. */
	private static final double[][] INSIDE = {{3, 0.7, HOUSING}, {3, 1.6, HOUSING}, {2.35, 2.5, HOUSING}, {1.2, 2.5, DARK}, {0.9, 1.7, DARK}, {-0.9, 1.7, DARK}, {-1.2, 2.5, HOUSING}, {-2.35, 2.5, HOUSING}, {-3, 1.6, HOUSING}, {-3, 0.7, HOUSING}};
	private static final double[][] OUTSIDE = {{-3, 0.7, SHELL}, {-3, -1.2, SHELL}, {-2.2, -2.4, SHELL}, {-0.9, -2.4, BRASS}, {-0.6, -2.9, GLIMMER}, {0.6, -2.9, BRASS}, {0.9, -2.4, SHELL}, {2.2, -2.4, SHELL}, {3, -1.2, SHELL}, {3, 0.7, SHELL}};
	/** Behind the foot, which must stay in sight. */
	private static final double[][] BACK = {{-3, 0.7, SHELL}, {3, 0.7, SHELL}};
	private static final double[][] LIGHT = {{0.5, 1.7, STRIP}, {0.5, 2.1, STRIP}, {-0.5, 2.1, STRIP}, {-0.5, 1.7, STRIP}};
	private static final double[][] COLLAR = {{3.25, 0.5, BRASS}, {3.25, 1.75, BRASS}, {2.45, 2.75, BRASS}, {1.15, 2.75, BRASS}, {1.15, 2.4, BRASS}};
	/** The strips go this high, then end in a cap of brass. */
	private static final double LIGHT_END = 90;

	private void rib(int side) {
		double angle = DomeShape.angle(side);
		// Under the ground, for the bases that stand above a slope.
		rail(side, angle, -7, 0, -7, INSIDE, 0);
		rail(side, angle, -7, 0, -7, BACK, 0);
		double lightEnd = thetaAt(LIGHT_END);
		rail(side, angle, -7, 0, -7, LIGHT, 0);
		for (int piece = 0; piece < RIB_PIECES; piece++) {
			double from = thetas[piece];
			double to = thetas[piece + 1];
			rail(side, angle, from, to, lengths[piece], INSIDE, piece);
			rail(side, angle, from, to, lengths[piece], profile(from, 0)[1] < 8.2 ? BACK : OUTSIDE, piece);
			if (from < lightEnd) {
				rail(side, angle, from, Math.min(to, lightEnd), lengths[piece], LIGHT, piece);
			}
			if (piece % 6 == 5) {
				double half = (to - from) * 0.1;
				rail(side, angle, to - half, to + half, lengths[piece + 1], COLLAR, piece);
				rail(side, angle, to - half, to + half, lengths[piece + 1], mirrored(COLLAR), piece);
			}
		}
		// The end of the light.
		of(BRASS, BY_RIB, side);
		order = RIB_PIECES - 6;
		Vec3 up = onRib(angle, lightEnd + 0.012, 0, 0).subtract(onRib(angle, lightEnd, 0, 0)).normalize();
		Vec3 in = onRib(angle, lightEnd, 0, 1).subtract(onRib(angle, lightEnd, 0, 0));
		Vec3 aside = onRib(angle, lightEnd, 1, 0).subtract(onRib(angle, lightEnd, 0, 0));
		Vec3 middle = onRib(angle, lightEnd, 0, 2);
		box((x, y, z) -> middle.add(aside.scale(x)).add(up.scale(y)).add(in.scale(z)), -1.3, -0.2, -0.4, 1.3, 0.5, 0.75);
	}

	private static double[][] mirrored(double[][] section) {
		double[][] other = new double[section.length][];
		for (int point = 0; point < section.length; point++) {
			other[point] = new double[] {-section[point][0], section[point][1], section[point][2]};
		}
		return other;
	}

	/** One piece of a rib, or of what runs along it. It comes out of the piece below. */
	private void rail(int side, double angle, double from, double to, double along, double[][] section, int piece) {
		double length = onRib(angle, from, 0, 0).distanceTo(onRib(angle, to, 0, 0));
		double around = 0;
		for (int point = 0; point + 1 < section.length; point++) {
			double[] one = section[point];
			double[] two = section[point + 1];
			double wide = Math.hypot(two[0] - one[0], two[1] - one[1]);
			int made = (int) one[2];
			of(made, BY_RIB, side);
			order = piece;
			extra = section == OUTSIDE ? 7 : 0;
			double lightOne = made == SHELL || section == OUTSIDE ? 0 : glow(one[0], one[1]);
			double lightTwo = made == SHELL || section == OUTSIDE ? 0 : glow(two[0], two[1]);
			boolean straight = section == INSIDE && point == 4;
			double u1 = straight || section == LIGHT || made == GLIMMER ? -wide / 2 : around;
			Vec3 a = onRib(angle, from, one[0], one[1]);
			Vec3 b = onRib(angle, from, two[0], two[1]);
			Vec3 c = onRib(angle, to, two[0], two[1]);
			Vec3 d = onRib(angle, to, one[0], one[1]);
			Vec3 facing = b.subtract(a).cross(d.subtract(a)).normalize();
			quad(new Corner(a, a, u1, along, lightOne), new Corner(b, b, u1 + wide, along, lightTwo), new Corner(c, b, u1 + wide, along + length, lightTwo), new Corner(d, a, u1, along + length, lightOne), facing);
			around += wide;
		}
	}

	/** What the strip gives to a point of its own rib. */
	private static double glow(double aside, double depth) {
		double away = Math.hypot(Math.max(0, Math.abs(aside) - 0.5), Math.max(0, 1.9 - depth));
		return Math.exp(-away / 1.5);
	}

	/** What the strips give to something else inside: the closer to a rib, the more. */
	private static double stray(Vec3 place) {
		double angle = DomeShape.angleOf(place.x, place.z);
		double away = Math.hypot(place.x, place.z);
		double turn = DomeShape.between(angle, DomeShape.angle(DomeShape.side(angle)));
		double beside = Math.max(0, away * Math.sin(turn) - DomeShape.RIB_SIDE);
		double before = Math.max(0, DomeShape.shell(place.y) - away - 2);
		return 0.55 * Math.exp(-beside / 5.5) * Math.exp(-before / 9);
	}

	private void crown() {
		int pieces = 48;
		double[][] section = {{DomeShape.CROWN, 102, BRASS}, {DomeShape.CROWN, 102.7, PLATE}, {DomeShape.CROWN, 105.4, BRASS}, {DomeShape.CROWN, 106, BRASS}, {10.8, 106.3, SHELL}, {13.4, 106.3, SHELL}, {13.9, 105.6, SHELL}, {13.9, 101.6, BRASS}, {13.2, 100.6, PLATE}, {10.8, 101.2, BRASS}, {DomeShape.CROWN, 102, 0}};
		for (int piece = 0; piece < pieces; piece++) {
			double from = 2 * Math.PI * piece / pieces;
			double to = 2 * Math.PI * (piece + 1) / pieces;
			double around = 0;
			for (int point = 0; point + 1 < section.length; point++) {
				double[] one = section[point];
				double[] two = section[point + 1];
				of((int) one[2], BY_CROWN, 0);
				strip = 0.25;
				double wide = Math.hypot(two[0] - one[0], two[1] - one[1]);
				quad(new Corner(DomeShape.at(from, one[0], one[1]), DomeShape.at(from, one[0], one[1]), from * 12, around, strip), new Corner(DomeShape.at(to, one[0], one[1]), DomeShape.at(to, one[0], one[1]), to * 12, around, strip),
						new Corner(DomeShape.at(to, two[0], two[1]), DomeShape.at(to, two[0], two[1]), to * 12, around + wide, strip), new Corner(DomeShape.at(from, two[0], two[1]), DomeShape.at(from, two[0], two[1]), from * 12, around + wide, strip));
				around += wide;
			}
		}
	}

	// ---- The caps

	/** One knot of the upper cap. Above a giant, it is folded against the crown. */
	private static Vec3 capKnot(int row, double column, boolean folded) {
		double angle = 2 * Math.PI * (column + (row % 2) * 0.5) / CAP_COLUMNS;
		double part = (double) row / CAP_ROWS;
		if (folded) {
			double height = 88 + 12.5 * part;
			return DomeShape.at(angle, Math.max(DomeShape.CROWN + 0.6, DomeShape.shell(height) - 3.6), height);
		}
		double up = part * Math.acos((DomeShape.CROWN + 0.3) / CAP_RADIUS);
		return DomeShape.at(angle, CAP_RADIUS * Math.cos(up), CAP_HEIGHT + CAP_RADIUS * Math.sin(up));
	}

	private void upperCap() {
		for (int row = 0; row <= CAP_ROWS; row++) {
			boolean edge = row == 0 || row == CAP_ROWS;
			for (int column = 0; column < CAP_COLUMNS; column++) {
				of(edge ? BRASS : LATTICE, BY_UPPER_CAP, 0);
				knotted(row, column, row, column + 1, edge ? 0.8 : 0.36, edge ? 0.6 : 0.36);
				if (row < CAP_ROWS) {
					of(LATTICE, BY_UPPER_CAP, 0);
					// Each row is turned by half a triangle.
					int shift = row % 2;
					knotted(row, column, row + 1, column + shift, 0.36, 0.36);
					knotted(row, column, row + 1, column + shift - 1, 0.36, 0.36);
				}
			}
		}
		for (int cable = 0; cable < 10; cable++) {
			of(DARK, BY_UPPER_CAP, 0);
			double angle = 2 * Math.PI * (cable * 2 + 0.5) / CAP_COLUMNS;
			Vec3 up = DomeShape.at(angle, 11.4, 101.4);
			beam(capKnot(CAP_ROWS, cable * 2, false), up, capKnot(CAP_ROWS, cable * 2, true), up, DomeShape.out(angle), 0.16, 0.16);
		}
	}

	private void knotted(int row, double column, int otherRow, double otherColumn, double wide, double thick) {
		Vec3 from = capKnot(row, column, false);
		Vec3 to = capKnot(otherRow, otherColumn, false);
		Vec3 away = from.add(to).scale(0.5).subtract(0, CAP_HEIGHT, 0);
		beam(from, to, capKnot(row, column, true), capKnot(otherRow, otherColumn, true), away, wide, thick);
	}

	/** How far from the axis, how high and how wide each row of a petal is, open then closed. Between the pylons it stays low, above them it opens. Closed, it hangs above the console like a lantern. */
	private static final double[][] PETAL = {{6.8, 1.6, 1.6, 1.9, 5.2, 0.45}, {12.6, 5.6, 3.7, 2.9, 7, 0.95}, {17.4, 11.4, 5, 2.7, 9.4, 0.9}, {20.4, 17.4, 2.6, 1.5, 11.6, 0.4}};
	private static final int[] PETAL_KNOTS = {2, 3, 3, 2};

	private static Vec3 petalKnot(int petal, int row, int knot, boolean closed) {
		double[] place = PETAL[row];
		double angle = Math.PI / 4 * (petal + 0.5);
		int shift = closed ? 3 : 0;
		double aside = (2.0 * knot / (PETAL_KNOTS[row] - 1) - 1) * place[2 + shift];
		Vec3 out = DomeShape.out(angle);
		// The middle of a petal is hollow.
		double hollow = knot == 1 && PETAL_KNOTS[row] == 3 ? closed ? 0.25 : 1.1 : 0;
		return new Vec3(out.x * (place[shift] + hollow) - out.z * aside, place[1 + shift] - hollow * 0.5, out.z * (place[shift] + hollow) + out.x * aside);
	}

	private void lowerCap() {
		for (int petal = 0; petal < DomeShape.SIDES; petal++) {
			for (int row = 0; row < PETAL.length; row++) {
				for (int knot = 0; knot + 1 < PETAL_KNOTS[row]; knot++) {
					of(row == 0 || row == 3 ? BRASS : LATTICE, BY_LOWER_CAP, petal);
					petal(petal, row, knot, row, knot + 1, row == 3 ? 0.42 : 0.34);
				}
				if (row + 1 == PETAL.length) {
					continue;
				}
				for (int knot = 0; knot < PETAL_KNOTS[row]; knot++) {
					for (int other = 0; other < PETAL_KNOTS[row + 1]; other++) {
						double here = (double) knot / (PETAL_KNOTS[row] - 1);
						double there = (double) other / (PETAL_KNOTS[row + 1] - 1);
						boolean border = here == there && here != 0.5;
						if (Math.abs(here - there) <= 0.51 && !(row == 1 && here == 0.5 && there != 0.5)) {
							of(border ? BRASS : LATTICE, BY_LOWER_CAP, petal);
							petal(petal, row, knot, row + 1, other, border ? 0.4 : 0.3);
						}
					}
				}
			}
		}
		// The ring that they grow from.
		int pieces = 32;
		for (int piece = 0; piece < pieces; piece++) {
			double from = 2 * Math.PI * piece / pieces;
			double to = 2 * Math.PI * (piece + 1) / pieces;
			of(BRASS, BY_LOWER_CAP, 0);
			beam(DomeShape.at(from, 6.8, 1.5), DomeShape.at(to, 6.8, 1.5), DomeShape.at(from, 1.9, 5.1), DomeShape.at(to, 1.9, 5.1), new Vec3(0, 1, 0), 0.7, 0.4);
			of(RING, BY_LOWER_CAP, 0);
			extra = 3;
			beam(DomeShape.at(from, 6.4, 1.74), DomeShape.at(to, 6.4, 1.74), DomeShape.at(from, 1.6, 5.34), DomeShape.at(to, 1.6, 5.34), new Vec3(0, 1, 0), 0.16, 0.12);
		}
	}

	/** Between the petals, eight desks around the console: a foot, and a screen that leans back. Folded with the flower. */
	private void desks() {
		for (int desk = 0; desk < DomeShape.SIDES; desk++) {
			double angle = Math.PI / 4 * desk;
			Vec3 out = DomeShape.out(angle);
			Vec3 aside = new Vec3(-out.z, 0, out.x);
			of(DARK, BY_LOWER_CAP, desk);
			strip = 0.3;
			Vec3 foot = out.scale(5.6);
			Vec3 folded = out.scale(1.5).add(0, 5.3, 0);
			beam(foot, foot.add(0, 1.15, 0), folded, folded, out, 0.7, 0.4);
			with(HOUSING);
			beam(foot.subtract(aside.scale(1.25)).add(0, 1.2, 0), foot.add(aside.scale(1.25)).add(0, 1.2, 0), folded, folded, new Vec3(0, 1, 0), 0.9, 0.16);
			with(SCREEN);
			extra = desk;
			Vec3 low = foot.add(out.scale(-0.35)).add(0, 1.3, 0);
			Vec3 high = foot.add(out.scale(0.35)).add(0, 2.35, 0);
			Corner[] corners = new Corner[4];
			for (int corner = 0; corner < 4; corner++) {
				double beside = corner == 0 || corner == 3 ? -1.2 : 1.2;
				Vec3 at = (corner < 2 ? low : high).add(aside.scale(beside));
				corners[corner] = new Corner(at, folded, corner == 0 || corner == 3 ? 0 : 1, corner < 2 ? 1 : 0, 0.3);
			}
			quad(corners[0], corners[1], corners[2], corners[3]);
		}
	}

	private void petal(int petal, int row, int knot, int otherRow, int otherKnot, double wide) {
		Vec3 from = petalKnot(petal, row, knot, false);
		beam(from, petalKnot(petal, otherRow, otherKnot, false), petalKnot(petal, row, knot, true), petalKnot(petal, otherRow, otherKnot, true), DomeShape.out(Math.PI / 4 * (petal + 0.5)).scale(-1).add(0, 0.6, 0), wide, wide);
	}

	// ---- The cannons

	/**
	 * Along the barrel, from the back: how far from the turning point, how wide, what it is made of up to the next point, and which
	 * ring of light. Those with a last 1 slide with the barrel.
	 */
	private static final double[][] BARREL = {
			{-4.6, 0, DARK, 0, 0}, {-4.6, 1.3, DARK, 0, 0}, {-4.2, 1.75, ARMOR, 0, 0}, {-1.3, 1.85, DARK, 0, 0}, {-1.0, 1.7, DARK, 0, 0}, {-0.7, 1.7, DARK, 0, 0},
			{-0.7, 2.1, RING, 0, 0}, {0.7, 2.1, DARK, 0, 0}, {0.7, 1.75, DARK, 0, 0}, {1.1, 1.75, DARK, 0, 0},
			{1.1, 2.0, RING, 1, 0}, {2.0, 2.0, DARK, 0, 0}, {2.0, 1.8, DARK, 0, 0}, {2.35, 1.8, BRASS, 0, 0},
			{2.35, 2.2, EMBER, 0, 0}, {2.65, 2.2, ARMOR, 0, 0}, {2.65, 1.8, ARMOR, 0, 0}, {5.2, 1.8, BRASS, 0, 0}, {5.5, 1.65, BRASS, 0, 0}, {5.5, 1.4, DARK, 0, 0}};
	private static final double[][] TUBE = {
			{0.5, 1.4, ARMOR, 0, 1}, {9.6, 1.4, ARMOR, 0, 1}, {9.9, 1.8, ARMOR, 0, 1}, {10.4, 1.8, DARK, 0, 1}, {10.4, 1.9, EMBER, 1, 1}, {10.7, 1.9, ARMOR, 0, 1}, {10.7, 1.8, ARMOR, 0, 1}, {12.1, 1.8, DARK, 0, 1},
			{12.1, 1.88, EMBER, 1, 1}, {12.35, 1.88, ARMOR, 0, 1}, {12.35, 1.7, ARMOR, 0, 1}, {13, 1.6, DARK, 0, 1}, {13, 1.05, DARK, 0, 1}, {11.6, 0.95, RING, 2, 1}, {11.6, 0, DARK, 0, 1}};
	private static final int BARREL_SIDES = 14;

	private void cannon(int side) {
		lathe(side, BARREL);
		lathe(side, TUBE);
		// The breech: a block of armour as tall as a player and a half.
		Place local = Vec3::new;
		of(ARMOR, BY_CANNON, side);
		strip = 0.3;
		flat(local, -2.35, -1.5, -4.9, 2.35, 1.6, -1.5);
		flat(local, -1.5, 1.6, -4.6, 1.5, 2.3, -2);
		with(BRASS);
		flat(local, -2.4, 1.35, -4.95, 2.4, 1.62, -1.45);
		with(VIOLET);
		flat(local, -2.42, -0.3, -4.3, 2.42, 0.1, -2.2);
		with(ARMOR);
		// Two pipes along the sleeve.
		for (int one = -1; one <= 1; one += 2) {
			flat(local, one * 1.2 - 0.25, 1.35, 2.7, one * 1.2 + 0.25, 1.85, 5.4);
		}
	}

	/** Local places keep their second pose for what slides. */
	private void flat(Place place, double x1, double y1, double z1, double x2, double y2, double z2) {
		box(place, x1, y1, z1, x2, y2, z2);
		// Written with their own place as second pose: the shader reads it as "does not slide".
		int first = data.position() - 24 * VERTEX;
		for (int corner = 0; corner < 24; corner++) {
			data.putFloat(first + corner * VERTEX + 12, 0).putFloat(first + corner * VERTEX + 16, 0).putFloat(first + corner * VERTEX + 20, 0);
		}
	}

	private void lathe(int side, double[][] profile) {
		for (int point = 0; point + 1 < profile.length; point++) {
			double[] one = profile[point];
			double[] two = profile[point + 1];
			if (one[0] == two[0] && one[1] == two[1]) {
				continue;
			}
			of((int) one[2], BY_CANNON, side);
			extra = (int) one[3];
			strip = one[4] > 0 ? 0.08 : 0.25;
			Vec3 slides = new Vec3(one[4], 0, 0);
			double slope = Math.atan2(two[1] - one[1], two[0] - one[0]);
			// A wall that goes back inwards is the inside of the mouth.
			for (int piece = 0; piece < BARREL_SIDES; piece++) {
				double from = 2 * Math.PI * (piece - 0.5) / BARREL_SIDES;
				double to = 2 * Math.PI * (piece + 0.5) / BARREL_SIDES;
				double middle = (from + to) / 2;
				Vec3 facing = new Vec3(Math.sin(middle) * Math.cos(slope), Math.cos(middle) * Math.cos(slope), -Math.sin(slope));
				double around = middle * 1.9;
				quad(new Corner(turned(from, one), slides, around - 0.4, one[0] + one[1], strip), new Corner(turned(to, one), slides, around + 0.4, one[0] + one[1], strip),
						new Corner(turned(to, two), slides, around + 0.4, two[0] + two[1], strip), new Corner(turned(from, two), slides, around - 0.4, two[0] + two[1], strip), facing);
			}
		}
	}

	private static Vec3 turned(double angle, double[] point) {
		return new Vec3(Math.sin(angle) * point[1], Math.cos(angle) * point[1], point[0]);
	}

	/** What carries it, on the walkway: x beside, y above the turning point, z towards the middle. */
	private void foot(int side) {
		double floor = DomeShape.RINGS[DomeShape.MAIN][0] + DomeWalk.PLATE - DomeShape.CANNON_HEIGHT;
		Place local = Vec3::new;
		of(DARK, BY_FOOT, side);
		strip = 0.35;
		flat(local, -2.4, floor, -2.2, 2.4, floor + 0.35, 1.8);
		with(VIOLET);
		flat(local, -2.3, floor + 0.35, -2.1, 2.3, floor + 0.55, 1.7);
		with(ARMOR);
		flat(local, -2.35, floor + 0.55, -2.15, 2.35, floor + 1.1, 1.75);
		flat(local, -1.5, floor + 1.1, -1.7, 1.5, -1.8, 1.2);
		for (int one = -1; one <= 1; one += 2) {
			double near = one * 2.4;
			double far = one * 3;
			with(ARMOR);
			flat(local, Math.min(near, far), floor + 0.6, -1.5, Math.max(near, far), 0.9, 1.1);
			with(BRASS);
			flat(local, Math.min(near, far) - 0.05, 0.75, -1.55, Math.max(near, far) + 0.05, 1, 1.15);
			flat(local, one < 0 ? -3.2 : 2.9, -0.55, -0.75, one < 0 ? -2.9 : 3.2, 0.55, 0.35);
			with(VIOLET);
			flat(local, one < 0 ? -3.06 : 2.96, floor + 1.2, -0.45, one < 0 ? -2.96 : 3.06, floor + 2.4, 0.05);
			// The jointed arm, up to the rib.
			with(DARK);
			arm(new Vec3(one * 2.2, 0.9, -1.3), new Vec3(one * 2.5, 4.6, 0.6), 0.62);
			arm(new Vec3(one * 2.5, 4.6, 0.6), new Vec3(one * 2.1, 9.5, -2.6), 0.5);
			with(BRASS);
			flat(local, one * 2.5 - 0.45, 4.2, 0.15, one * 2.5 + 0.45, 5, 1.05);
		}
	}

	private void arm(Vec3 from, Vec3 to, double wide) {
		int first = data.position();
		beam(from, to, new Vec3(1, 0, 0), wide, wide);
		for (int corner = first; corner < data.position(); corner += VERTEX) {
			data.putFloat(corner + 12, 0).putFloat(corner + 16, 0).putFloat(corner + 20, 0);
		}
	}

	// ---- The walkways

	private static final double PANEL = 1.5;
	private static final double[] BARS = {0.42, 0.78, 1.12};

	/** Between two angles, what belongs to a rib grows from it. */
	private void onSide(int material, double angle) {
		int near = DomeShape.side(angle);
		of(material, BY_WALKWAY, near);
		order = (int) Math.round(255 * Math.min(1, DomeShape.between(angle, DomeShape.angle(near)) / (Math.PI / DomeShape.SIDES)));
	}

	private Corner floor(Vec3 place, double u, double v) {
		return new Corner(place, place, u, v, stray(place) * 0.8);
	}

	private void deck(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
		double wide = a.distanceTo(b);
		double long_ = b.distanceTo(c);
		// The holes never cross the edge of a panel.
		quad(floor(a, 0, 0), floor(b, 1, 0), floor(c, 1, 1), floor(d, 0, 1), new Vec3(0, 1, 0));
		int first = data.position() - 4 * VERTEX;
		for (int corner = 0; corner < 4; corner++) {
			// How many holes along each side, for the shader.
			data.put(first + corner * VERTEX + 42, (byte) Math.round(wide * 8)).put(first + corner * VERTEX + 43, (byte) Math.round(long_ * 8));
		}
	}

	private void wall(Vec3 a, Vec3 b, double low, double high) {
		double long_ = a.distanceTo(b);
		quad(floor(a.add(0, low, 0), 0, low), floor(b.add(0, low, 0), long_, low), floor(b.add(0, high, 0), long_, high), floor(a.add(0, high, 0), 0, high));
	}

	/** A piece of railing, and the post at its start. {@code beyond} is a point on the other side: when one can walk there, nothing stands. */
	private void railing(Vec3 a, Vec3 b, Vec3 beyond, double angle) {
		double height = (a.y + b.y) / 2;
		boolean free = DomeWalk.floorsAt(beyond.x, beyond.z).stream().anyMatch(floor -> Math.abs(floor - height) < 0.75) || DomeWalk.nearLift(beyond.x, beyond.z);
		if (free) {
			return;
		}
		onSide(RAIL, angle);
		for (double bar : BARS) {
			strip = stray(a) * 0.9;
			beam(a.add(0, bar, 0), b.add(0, bar, 0), new Vec3(0, 1, 0), bar > 1 ? 0.13 : 0.08, bar > 1 ? 0.09 : 0.08);
		}
		beam(a, a.add(0, 1.12, 0), DomeShape.out(angle), 0.11, 0.11);
	}

	private void walkways() {
		for (double[] ring : DomeShape.RINGS) {
			double height = ring[0] + DomeWalk.PLATE;
			int panels = (int) Math.round(2 * Math.PI * ring[2] / PANEL / 8) * 8;
			int rows = (int) Math.round((ring[2] - ring[1]) / 1.5);
			for (int panel = 0; panel < panels; panel++) {
				double from = 2 * Math.PI * panel / panels;
				double to = 2 * Math.PI * (panel + 1) / panels;
				double middle = (from + to) / 2;
				for (int row = 0; row < rows; row++) {
					double near = ring[1] + (ring[2] - ring[1]) * row / rows;
					double far = ring[1] + (ring[2] - ring[1]) * (row + 1) / rows;
					onSide(GRATE, middle);
					deck(DomeShape.at(from, near, height), DomeShape.at(to, near, height), DomeShape.at(to, far, height), DomeShape.at(from, far, height));
				}
				for (int edge = 1; edge <= 2; edge++) {
					onSide(HOUSING, middle);
					wall(DomeShape.at(from, ring[edge], height), DomeShape.at(to, ring[edge], height), -0.5, 0.06);
					double beyond = ring[edge] + (edge == 1 ? -0.3 : 0.3);
					double inset = ring[edge] + (edge == 1 ? 0.08 : -0.08);
					railing(DomeShape.at(from, inset, height), DomeShape.at(to, inset, height), DomeShape.at(middle, beyond, height), middle);
				}
				if (panel % 3 == 0) {
					onSide(DARK, middle);
					beam(DomeShape.at(from, ring[1], height - 0.35), DomeShape.at(from, ring[2], height - 0.35), new Vec3(0, 1, 0), 0.22, 0.36);
				}
			}
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			balcony(side);
			brackets(side);
		}
		DomeWalk.STAIRS.forEach(this::stairs);
		for (int sector : DomeWalk.LIFTS) {
			lift(sector);
		}
	}

	/** In front of the foot of a cannon, towards the middle: one passes there, under the barrel. */
	private void balcony(int side) {
		double angle = DomeShape.angle(side);
		double height = DomeShape.RINGS[DomeShape.MAIN][0] + DomeWalk.PLATE;
		double edge = DomeShape.RINGS[DomeShape.MAIN][1];
		double near = DomeWalk.BALCONY_NEAR;
		Vec3 out = DomeShape.out(angle);
		Place local = (x, y, z) -> new Vec3(out.x * z - out.z * x, y, out.z * z + out.x * x);
		int columns = 6;
		double wide = 2 * DomeWalk.BALCONY_SIDE / columns;
		for (int column = 0; column < columns; column++) {
			double x1 = -DomeWalk.BALCONY_SIDE + column * wide;
			// It ends on the curve of the ring.
			double far1 = Math.sqrt(edge * edge - x1 * x1);
			double far2 = Math.sqrt(edge * edge - (x1 + wide) * (x1 + wide));
			double half = (near + edge) / 2 - 0.1;
			of(GRATE, BY_WALKWAY, side);
			deck(local.at(x1, height, near), local.at(x1 + wide, height, near), local.at(x1 + wide, height, half), local.at(x1, height, half));
			deck(local.at(x1, height, half), local.at(x1 + wide, height, half), local.at(x1 + wide, height, far2), local.at(x1, height, far1));
			railing(local.at(x1, height, near + 0.08), local.at(x1 + wide, height, near + 0.08), local.at(x1 + wide / 2, height, near - 0.4), angle);
		}
		for (int one = -1; one <= 1; one += 2) {
			double x = one * DomeWalk.BALCONY_SIDE;
			double end = Math.sqrt(edge * edge - x * x);
			of(HOUSING, BY_WALKWAY, side);
			wall(local.at(x, height, near), local.at(x, height, end), -0.5, 0.06);
			for (int piece = 0; piece < 2; piece++) {
				double step = (end - near) / 2;
				railing(local.at(x - one * 0.08, height, near + piece * step), local.at(x - one * 0.08, height, near + (piece + 1) * step), local.at(x + one * 0.4, height, near + (piece + 0.5) * step), angle);
			}
			of(DARK, BY_WALKWAY, side);
			beam(local.at(one * 2.6, height - 0.35, near + 0.2), local.at(one * 2.6, height - 0.35, edge + 2), new Vec3(0, 1, 0), 0.4, 0.5);
		}
		of(HOUSING, BY_WALKWAY, side);
		wall(local.at(-DomeWalk.BALCONY_SIDE, height, near), local.at(DomeWalk.BALCONY_SIDE, height, near), -0.5, 0.06);
	}

	/** What holds the rings to a rib. */
	private void brackets(int side) {
		double angle = DomeShape.angle(side);
		Vec3 out = DomeShape.out(angle);
		for (double[] ring : DomeShape.RINGS) {
			double shell = DomeShape.shell(ring[0] - 2) - 1;
			for (int one = -1; one <= 1; one += 2) {
				Vec3 aside = new Vec3(-out.z, 0, out.x).scale(one * 2.6);
				of(DARK, BY_WALKWAY, side);
				strip = 0.4;
				Vec3 edge = out.scale(ring[2] - 0.4).add(aside).add(0, ring[0] - 0.35, 0);
				beam(edge, out.scale(shell).add(aside).add(0, ring[0] - 0.35, 0), new Vec3(0, 1, 0), 0.5, 0.45);
				beam(out.scale(ring[1] + 0.8).add(aside).add(0, ring[0] - 0.4, 0), out.scale(shell).add(aside).add(0, ring[0] - 4.2, 0), new Vec3(0, 1, 0), 0.34, 0.4);
			}
		}
	}

	private void stairs(DomeWalk.Stairs stairs) {
		double half = DomeWalk.STEP;
		for (int step = 0; step < stairs.steps(); step++) {
			double from = stairs.start() + step * stairs.turn();
			double to = from + stairs.turn();
			double middle = (from + to) / 2;
			double height = stairs.from() + (step + 1) * half;
			onSide(GRATE, middle);
			deck(DomeShape.at(from, stairs.near(), height), DomeShape.at(to, stairs.near(), height), DomeShape.at(to, stairs.far(), height), DomeShape.at(from, stairs.far(), height));
			for (int edge = 0; edge < 2; edge++) {
				double away = edge == 0 ? stairs.near() : stairs.far();
				Vec3 a = DomeShape.at(from, away, height - half / 2);
				Vec3 b = DomeShape.at(to, away, height + half / 2);
				onSide(HOUSING, middle);
				double long_ = a.distanceTo(b);
				quad(floor(a.add(0, -0.55, 0), 0, -0.5), floor(b.add(0, -0.55, 0), long_, -0.5), floor(b.add(0, 0.1, 0), long_, 0.06), floor(a.add(0, 0.1, 0), 0, 0.06));
				double inset = away + (edge == 0 ? 0.08 : -0.08);
				if (height > 1.2 && step % 2 == 0) {
					double end = to + stairs.turn();
					railing(DomeShape.at(from, inset, height - half / 2), DomeShape.at(end, inset, height + half * 1.5), DomeShape.at(middle, away + (edge == 0 ? -0.3 : 0.3), height), middle);
				}
			}
		}
	}

	/** A ring of light around the passage of a lift, on each floor and on the ground, and the landing of the highest one. */
	private void lift(int sector) {
		double angle = DomeWalk.angleOfSector(sector);
		Vec3 axis = DomeShape.at(angle, DomeWalk.LIFT_AWAY, 0);
		int pieces = 20;
		for (int floor = 0; floor <= DomeShape.RINGS.length; floor++) {
			double height = floor == 0 ? 0.08 : DomeShape.RINGS[floor - 1][0] + DomeWalk.PLATE;
			for (int piece = 0; piece < pieces; piece++) {
				double from = 2 * Math.PI * piece / pieces;
				double to = 2 * Math.PI * (piece + 1) / pieces;
				onSide(GUIDE, angle + 0.001);
				order = 255;
				beam(axis.add(DomeShape.at(from, DomeWalk.LIFT_WIDE + 0.1, height + 0.05)), axis.add(DomeShape.at(to, DomeWalk.LIFT_WIDE + 0.1, height + 0.05)), new Vec3(0, 1, 0), 0.2, 0.14);
			}
		}
		double height = DomeShape.RINGS[2][0] + DomeWalk.PLATE;
		double half = 1.7 / 46;
		onSide(GRATE, angle + 0.001);
		order = 255;
		deck(DomeShape.at(angle - half, 46, height), DomeShape.at(angle + half, 46, height), DomeShape.at(angle + half * 0.6, 47.6, height), DomeShape.at(angle - half * 0.6, 47.6, height));
	}

	// ---- The shutters

	private void shutter(int sector) {
		double start = DomeShape.angle(sector) + Math.toRadians(3.15);
		double wide = Math.toRadians(45 - 6.3) / LEAVES;
		double doorEnd = thetaAt(DOORS);
		double top = Math.toRadians(79);
		for (int leaf = 0; leaf < LEAVES; leaf++) {
			boolean first = leaf < LEAVES / 2;
			double from = start + leaf * wide;
			double rib = DomeShape.angle(first ? sector : sector + 1);
			// Behind their rib, one on the other.
			double turn = rib - (from + wide / 2);
			int layer = first ? LEAVES / 2 - 1 - leaf : leaf - LEAVES / 2;
			Leaf shape = new Leaf(sector, from, from + wide, turn, -0.45 * layer);
			slats(shape, thetaAt(1.4), doorEnd);
			plates(shape, doorEnd, top, PLATE, 0, 5.2);
			plates(shape, -5, thetaAt(1.4), PLATE, 0, 5.2);
			plates(shape, -5, top, SHELL, -0.55, 5.2);
			bar(shape, thetaAt(0.9), thetaAt(1.7), 0, 1);
			bar(shape, doorEnd - 0.004, doorEnd + 0.007, 0, 1);
			bar(shape, thetaAt(99), thetaAt(99.8), 0, 1);
			if (leaf == 0 || leaf == LEAVES - 1) {
				post(shape, leaf == 0 ? from : from + wide - 0.011, doorEnd);
			}
			if (leaf == LEAVES / 2 - 1 || leaf == LEAVES / 2) {
				edge(shape, first ? from + wide : from, top);
			}
		}
	}

	/** One of the six curved leaves between two ribs. It turns around the middle of the dome, so it keeps its shape. */
	private record Leaf(int sector, double from, double to, double turn, double behind) {
		Vec3 closed(double angle, double theta, double depth) {
			return place(angle, theta, depth);
		}

		Vec3 opened(double angle, double theta, double depth) {
			return place(angle + turn, theta, depth * 0.3 - 0.4 + behind);
		}

		private static Vec3 place(double angle, double theta, double depth) {
			double[] place = profile(Math.max(0, theta), depth);
			return DomeShape.at(angle, place[0], theta < 0 ? theta : place[1]);
		}
	}

	private Corner on(Leaf leaf, double angle, double theta, double depth, double v) {
		Vec3 place = leaf.closed(angle, theta, depth);
		double middle = DomeWalk.angleOfSector(leaf.sector);
		double away = Math.hypot(place.x, place.z);
		return new Corner(place, leaf.opened(angle, theta, depth), (angle - middle) * away, v, material == SHELL ? (angle - leaf.from) / (leaf.to - leaf.from) : stray(place));
	}

	private void slats(Leaf leaf, double from, double to) {
		double height = DomeShape.HIGH * Math.sin(from);
		double end = DomeShape.HIGH * Math.sin(to);
		int count = (int) Math.round((end - height) / SLAT);
		for (int slat = 0; slat < count; slat++) {
			double low = thetaAt(height + (end - height) * slat / count);
			double fold = thetaAt(height + (end - height) * (slat + 0.78) / count);
			double high = thetaAt(height + (end - height) * (slat + 1) / count);
			of(LOUVRE, BY_SHUTTER, leaf.sector);
			// It leans over the one below: its face looks a little down, and its edge catches the light from above.
			quad(on(leaf, leaf.from, low, 0.62, 0), on(leaf, leaf.to, low, 0.62, 0), on(leaf, leaf.to, fold, 0.22, 0.78), on(leaf, leaf.from, fold, 0.22, 0.78));
			open = 0.35;
			quad(on(leaf, leaf.from, fold, 0.22, 0.78), on(leaf, leaf.to, fold, 0.22, 0.78), on(leaf, leaf.to, high, 0.62, 1), on(leaf, leaf.from, high, 0.62, 1));
			open = 1;
		}
	}

	private void plates(Leaf leaf, double from, double to, int made, double depth, double size) {
		if (from < 0) {
			of(made, BY_SHUTTER, leaf.sector);
			double end = Math.min(to, 0);
			quad(on(leaf, leaf.from, from, depth, from), on(leaf, leaf.to, from, depth, from), on(leaf, leaf.to, end, depth, 0), on(leaf, leaf.from, end, depth, 0));
			from = 0;
		}
		double along = 0;
		double theta = from;
		while (theta < to - 1.0E-6) {
			double speed = Math.hypot(DomeShape.WIDE * Math.sin(theta), DomeShape.HIGH * Math.cos(theta));
			double next = Math.min(to, theta + size / speed);
			if (to - next < 0.4 * size / speed) {
				next = to;
			}
			of(made, BY_SHUTTER, leaf.sector);
			quad(on(leaf, leaf.from, theta, depth, along), on(leaf, leaf.to, theta, depth, along), on(leaf, leaf.to, next, depth, along + size), on(leaf, leaf.from, next, depth, along + size));
			along += size;
			theta = next;
		}
	}

	/** A bar of brass across a leaf. */
	private void bar(Leaf leaf, double low, double high, double from, double to) {
		double one = leaf.from + (leaf.to - leaf.from) * from;
		double two = leaf.from + (leaf.to - leaf.from) * to;
		of(BRASS, BY_SHUTTER, leaf.sector);
		double tall = (high - low) * DomeShape.HIGH;
		quad(on(leaf, one, low, 0.95, 0), on(leaf, two, low, 0.95, 0), on(leaf, two, high, 0.95, tall), on(leaf, one, high, 0.95, tall));
		quad(on(leaf, one, low, 0, 0), on(leaf, two, low, 0, 0), on(leaf, two, low, 0.95, 0.9), on(leaf, one, low, 0.95, 0.9));
		quad(on(leaf, one, high, 0, 0), on(leaf, two, high, 0, 0), on(leaf, two, high, 0.95, 0.9), on(leaf, one, high, 0.95, 0.9));
	}

	/** The upright of a door, along a rib. */
	private void post(Leaf leaf, double from, double top) {
		int pieces = 14;
		for (int piece = 0; piece < pieces; piece++) {
			double low = thetaAt(1.2 + (DOORS - 1.2) * piece / pieces);
			double high = piece == pieces - 1 ? top : thetaAt(1.2 + (DOORS - 1.2) * (piece + 1) / pieces);
			double v = piece * 3.8;
			of(BRASS, BY_SHUTTER, leaf.sector);
			quad(on(leaf, from, low, 0.95, v), on(leaf, from + 0.011, low, 0.95, v), on(leaf, from + 0.011, high, 0.95, v + 3.8), on(leaf, from, high, 0.95, v + 3.8));
			quad(on(leaf, from, low, 0, v), on(leaf, from, low, 0.95, v), on(leaf, from, high, 0.95, v + 3.8), on(leaf, from, high, 0, v + 3.8));
			quad(on(leaf, from + 0.011, low, 0, v), on(leaf, from + 0.011, low, 0.95, v), on(leaf, from + 0.011, high, 0.95, v + 3.8), on(leaf, from + 0.011, high, 0, v + 3.8));
		}
	}

	/** The front of a leaf that closes: this is what meets the other one. */
	private void edge(Leaf leaf, double angle, double top) {
		int pieces = 20;
		for (int piece = 0; piece < pieces; piece++) {
			double low = top * piece / pieces;
			double high = top * (piece + 1) / pieces;
			of(BRASS, BY_SHUTTER, leaf.sector);
			quad(on(leaf, angle, low, -0.55, piece), on(leaf, angle, low, 0.7, piece), on(leaf, angle, high, 0.7, piece + 1.0), on(leaf, angle, high, -0.55, piece + 1.0));
		}
	}

	static List<Vec3> strip(int side) {
		double end = thetaAt(LIGHT_END);
		int pieces = 26;
		return java.util.stream.IntStream.rangeClosed(0, pieces).mapToObj(piece -> onRib(DomeShape.angle(side), end * piece / pieces, 0, 2.2)).toList();
	}
}
