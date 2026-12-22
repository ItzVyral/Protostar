package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.Signal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * The shapes of the Plasma tier. The parts of the chamber have no front: they look right from the four sides, so that
 * the player only has to put them in the right place. What glows with the heat is drawn over them by the renderer.
 */
final class PlasmaModels {
	private static final double RIM = 2;

	private PlasmaModels() {
	}

	// ---- Glass: rims only where the window ends

	/** One side of the glass, set back behind the rims. */
	static BoxModel glassPane(Direction side) {
		BoxModel model = glass();
		pane(model, side);
		return model;
	}

	/** The rim between two sides that touch no other glass. */
	static BoxModel glassRim(Direction first, Direction second) {
		BoxModel model = glass();
		rim(model, first, second);
		return model;
	}

	/** The brass bracket where three rims meet. */
	static BoxModel glassCorner(Direction x, Direction y, Direction z) {
		BoxModel model = glass();
		corner(model, x, y, z);
		return model;
	}

	static BoxModel glassItem() {
		BoxModel model = glass();
		for (Direction side : Direction.values()) {
			pane(model, side);
		}
		rims().forEach(sides -> rim(model, sides.get(0), sides.get(1)));
		corners().forEach(sides -> corner(model, sides.get(0), sides.get(1), sides.get(2)));
		return model;
	}

	private static BoxModel glass() {
		return MachineModels.start().texture("glass", MachineModels.block("chamber_glass")).texture("rim", MachineModels.block("chamber_glass_rim"));
	}

	/** The twelve edges of a block, each given by its two sides. */
	static List<List<Direction>> rims() {
		List<List<Direction>> rims = new ArrayList<>();
		for (Direction first : Direction.values()) {
			for (Direction second : Direction.values()) {
				if (first.getAxis().ordinal() < second.getAxis().ordinal()) {
					rims.add(List.of(first, second));
				}
			}
		}
		return rims;
	}

	/** The eight corners of a block, each given by its three sides. */
	static List<List<Direction>> corners() {
		List<List<Direction>> corners = new ArrayList<>();
		for (Direction x : List.of(Direction.WEST, Direction.EAST)) {
			for (Direction y : List.of(Direction.DOWN, Direction.UP)) {
				for (Direction z : List.of(Direction.NORTH, Direction.SOUTH)) {
					corners.add(List.of(x, y, z));
				}
			}
		}
		return corners;
	}

	private static void against(double[] from, double[] to, Direction side, double near, double far) {
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int axis = side.getAxis().ordinal();
		from[axis] = positive ? 16 - far : near;
		to[axis] = positive ? 16 - near : far;
	}

	private static void pane(BoxModel model, Direction side) {
		double[] from = {0, 0, 0};
		double[] to = {16, 16, 16};
		against(from, to, side, 1, 1);
		model.box(from, to, box -> box.face(side, "glass"));
	}

	private static void rim(BoxModel model, Direction first, Direction second) {
		double[] from = {0, 0, 0};
		double[] to = {16, 16, 16};
		against(from, to, first, 0, RIM);
		against(from, to, second, 0, RIM);
		Direction.Axis along = Direction.Axis.values()[3 - first.getAxis().ordinal() - second.getAxis().ordinal()];
		model.box(from, to, box -> box.all("rim").without(Direction.get(Direction.AxisDirection.NEGATIVE, along), Direction.get(Direction.AxisDirection.POSITIVE, along)));
	}

	private static void corner(BoxModel model, Direction x, Direction y, Direction z) {
		double[] from = new double[3];
		double[] to = new double[3];
		for (Direction side : new Direction[] {x, y, z}) {
			against(from, to, side, -0.2, 3);
		}
		double shiftX = x == Direction.WEST ? 0.2 : -0.2;
		double shiftY = y == Direction.DOWN ? 0.2 : -0.2;
		double shiftZ = z == Direction.NORTH ? 0.2 : -0.2;
		model.box(from, to, box -> box.all("shell").drawnAt(shiftX, shiftY, shiftZ));
	}

	// ---- The core

	/** A magnetic column cut in the middle, where the heart hangs. The plasma turns around it. */
	static BoxModel core(boolean item) {
		BoxModel model = MachineModels.start("magnet_light", "plasma_heart", "core_winding");
		for (boolean top : new boolean[] {false, true}) {
			layer(model, top, 0, 1.25, 3.5, "brass");
			layer(model, top, 1.25, 2.5, 4.25, "steel");
			layer(model, top, 2.5, 4.5, 5, "core_winding");
			layer(model, top, 4.5, 5.25, 4.5, "steel");
			double y = top ? 16 - 3.75 : 3.25;
			model.box(4.8, y, 4.8, 11.2, y + 0.5, 11.2, box -> box.all("magnet_light").without(Direction.UP, Direction.DOWN).glowing(7));
		}
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 4.75 : 10.25;
			double z = (corner & 2) == 0 ? 4.75 : 10.25;
			model.box(x, 5.25, z, x + 1, 10.75, z + 1, box -> box.all("brass").without(Direction.UP, Direction.DOWN));
		}
		if (item) {
			model.box(6.25, 6.25, 6.25, 9.75, 9.75, 9.75, box -> box.all("plasma_heart").glowing(10));
		}
		return model;
	}

	/** A square slab of the column, given from the bottom, and mirrored for the top. */
	private static void layer(BoxModel model, boolean top, double y1, double y2, double inset, String texture) {
		model.box(inset, top ? 16 - y2 : y1, inset, 16 - inset, top ? 16 - y1 : y2, 16 - inset, texture);
	}

	// ---- Floor

	/** A magnet lying on its back: a hoop of copper around a pad of light. */
	static BoxModel coil() {
		BoxModel model = MachineModels.start("confinement_coil", "magnet_light");
		MachineModels.frame(model, 16, sides -> true);
		model.box(1.5, 1.5, 1.5, 14.5, 13, 14.5, box -> box.all("shell").face(Direction.UP, "steel"));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			double[] from = {0, 13, 0};
			double[] to = {16, 15.5, 16};
			against(from, to, side, 3, 5.5);
			// Two bars go all the way, the two others fit between them.
			int along = side.getAxis() == Direction.Axis.X ? 2 : 0;
			double inset = side.getAxis() == Direction.Axis.X ? 5.5 : 3;
			from[along] = inset;
			to[along] = 16 - inset;
			model.box(from, to, box -> box.all("confinement_coil").without(Direction.DOWN));
		}
		model.box(6.5, 13, 6.5, 9.5, 14.25, 9.5, box -> box.all("magnet_light").without(Direction.DOWN).glowing(5));
		return model;
	}

	/** A flange looking north, with four lamps around the opening. */
	static BoxModel port(Signal signal) {
		BoxModel model = MachineModels.start("port_socket");
		model.box(1.5, 1.5, 1.5, 14.5, 14.5, 14.5, box -> box.all("shell").without(Direction.NORTH));
		// The opening is a real hole.
		model.box(1.5, 1.5, 4, 14.5, 14.5, 4, box -> box.face(Direction.NORTH, "port_socket"));
		MachineModels.frame(model, 16, sides -> true);
		ring(model, 3, 0.6, 4, "steel");
		ring(model, 4.5, 0, 2, "brass");
		int u = signal.ordinal() * 4;
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 3.2 : 11.8;
			double y = (corner & 2) == 0 ? 3.2 : 11.8;
			model.box(x, y, 0.2, x + 1, y + 1, 1, box -> {
				for (Direction side : Direction.values()) {
					box.face(side, "lamps", u, 0, u + 4, 4);
				}
				box.without(Direction.SOUTH).glowing(signal == Signal.OFF ? 0 : 15);
			});
		}
		return model;
	}

	/** A square ring in the plane of the north side, 1.5 pixels wide. */
	private static void ring(BoxModel model, double inset, double z1, double z2, String texture) {
		double far = 16 - inset;
		model.box(inset, far - 1.5, z1, far, far, z2, texture);
		model.box(inset, inset, z1, far, inset + 1.5, z2, texture);
		model.box(inset, inset + 1.5, z1, inset + 1.5, far - 1.5, z2, box -> box.all(texture).without(Direction.UP, Direction.DOWN));
		model.box(far - 1.5, inset + 1.5, z1, far, far - 1.5, z2, box -> box.all(texture).without(Direction.UP, Direction.DOWN));
	}

	// ---- Crown

	/** Wide plates around a copper heart, which reddens with the plasma. */
	static BoxModel radiator() {
		BoxModel model = MachineModels.start("radiator_fin", "radiator_core");
		model.box(5, 0, 5, 11, 16, 11, box -> box.all("radiator_core"));
		for (int plate = 0; plate < 5; plate++) {
			double y = 0.5 + plate * 3.25;
			double inset = plate == 0 ? 0.5 : 1;
			model.box(inset, y, inset, 16 - inset, y + 1, 16 - inset, "radiator_fin");
		}
		posts(model, 2, 1, 15, "steel");
		model.box(4, 14.5, 4, 12, 15.5, 12, "brass");
		return model;
	}

	private static void posts(BoxModel model, double inset, double y1, double y2, String texture) {
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? inset : 16 - inset - 1.5;
			double z = (corner & 2) == 0 ? inset : 16 - inset - 1.5;
			model.box(x, y1, z, x + 1.5, y2, z + 1.5, box -> box.all(texture).without(Direction.UP, Direction.DOWN));
		}
	}

	/** Water running behind thick glass, under a valve. */
	static BoxModel jacket() {
		BoxModel model = MachineModels.start("jacket", "copper_pipe");
		for (double y : new double[] {0, 11}) {
			model.box(0.5, y, 0.5, 15.5, y + 2.5, 15.5, box -> box.all("shell").face(Direction.UP, "steel").face(Direction.DOWN, "steel").drawnAt(0, y == 0 ? 0 : 2.5, 0));
		}
		model.box(2, 2.5, 2, 14, 11, 14, box -> box.all("jacket").without(Direction.UP, Direction.DOWN).glowing(3));
		posts(model, 1, 2.5, 11, "brass");
		for (Direction side : Direction.Plane.HORIZONTAL) {
			double[] from = {7, 2.5, 7};
			double[] to = {9, 11, 9};
			against(from, to, side, 0.75, 2.25);
			model.box(from, to, box -> box.all("copper_pipe").without(Direction.UP, Direction.DOWN));
		}
		// The valve on top.
		model.box(7, 13.5, 7, 9, 15, 9, "steel");
		model.box(4, 14.75, 7.25, 12, 15.75, 8.75, "copper_pipe");
		model.box(7.25, 14.75, 4, 8.75, 15.75, 12, "copper_pipe");
		return model;
	}

	/** Pillars of two metals between a hot plate and a cold one: the difference makes the current. */
	static BoxModel thermopile() {
		BoxModel model = MachineModels.start("thermopile", "thermopile_glow", "copper_pipe", "vent");
		model.box(0.5, 0, 0.5, 15.5, 2, 15.5, box -> box.all("copper_pipe"));
		for (int x = 0; x < 3; x++) {
			for (int z = 0; z < 3; z++) {
				double px = 1.75 + x * 4.75;
				double pz = 1.75 + z * 4.75;
				double u = (x + z) % 2 == 0 ? 0 : 8;
				model.box(px, 2, pz, px + 3, 10, pz + 3, box -> {
					for (Direction side : Direction.Plane.HORIZONTAL) {
						box.face(side, "thermopile", u, 0, u + 6, 16);
					}
				});
			}
		}
		model.box(1, 10, 1, 15, 11, 15, box -> box.all("thermopile_glow").glowing(6));
		model.box(0.5, 11, 0.5, 15.5, 14, 15.5, box -> box.all("shell").face(Direction.UP, "vent").face(Direction.DOWN, "steel").drawnAt(0, 2, 0));
		return model;
	}
}
