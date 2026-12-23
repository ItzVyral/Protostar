package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.cable.Flow;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.pipe.PipeContent;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * The shapes of the blocks, all facing north. They share one skeleton (brass brackets, steel beams, enamel panels)
 * and each machine opens it in its own way, to be recognised by its silhouette alone.
 * Moving parts are left out: the block entity renderers draw them. The "item" variants show them standing still.
 */
final class MachineModels {
	private MachineModels() {
	}

	static Identifier block(String name) {
		return Protostar.id("block/" + name);
	}

	static BoxModel start(String... textures) {
		BoxModel model = new BoxModel().texture("particle", block("machine_casing")).texture("shell", block("machine_casing"))
				.texture("steel", block("steel")).texture("brass", block("brass")).texture("lamps", block("lamps")).texture("seal", block("seal")).ambientOcclusion(false);
		for (String texture : textures) {
			model.texture(texture, block(texture));
		}
		return model;
	}

	// ---- Skeleton

	/**
	 * Brass brackets flush with the block, steel beams half a pixel behind.
	 * Recessed beams would leave a slit between two casings: a thin dark seal behind each beam closes it.
	 */
	static void frame(BoxModel model, double height, Predicate<Direction[]> hasBeam) {
		double[] top = {16, height, 16};
		for (Direction.Axis along : Direction.Axis.values()) {
			Direction.Axis u = Direction.Axis.values()[(along.ordinal() + 1) % 3];
			Direction.Axis v = Direction.Axis.values()[(along.ordinal() + 2) % 3];
			for (Direction.AxisDirection uSide : Direction.AxisDirection.values()) {
				for (Direction.AxisDirection vSide : Direction.AxisDirection.values()) {
					Direction[] sides = {Direction.get(uSide, u), Direction.get(vSide, v)};
					if (hasBeam.test(sides)) {
						beam(model, top, along, sides[0], sides[1]);
					}
				}
			}
		}
		for (int corner = 0; corner < 8; corner++) {
			double x = (corner & 1) == 0 ? 0 : 13;
			boolean high = (corner & 2) != 0;
			double z = (corner & 4) == 0 ? 0 : 13;
			double y = high ? height - 3 : 0;
			model.box(x, y, z, x + 3, y + 3, z + 3, box -> box.all("shell").drawnAt(0, high ? 16 - height : 0, 0));
		}
	}

	/** The beam running along an axis, on the edge shared by the two given sides, with its two seals. */
	private static void beam(BoxModel model, double[] top, Direction.Axis along, Direction first, Direction second) {
		beam(model, top, along, first, second, 3, top[along.ordinal()] - 3);
	}

	/** A part of it only, between two places along its axis. */
	static void beam(BoxModel model, double[] top, Direction.Axis along, Direction first, Direction second, double start, double end) {
		double[] from = new double[3];
		double[] to = new double[3];
		span(from, to, along, start, end);
		depth(from, to, top, first, 0.5, 3);
		depth(from, to, top, second, 0.5, 3);
		double lift = first == Direction.UP || second == Direction.UP ? 16 - top[1] : 0;
		// The ends of the drawing are the brackets of a corner: a piece that carries on into the next block shows its middle.
		double slide = start == 3 ? 0 : start > 3 ? -5 : 5;
		model.box(from, to, box -> box.all("shell").drawnAt(along == Direction.Axis.X ? slide : 0, lift + (along == Direction.Axis.Y ? slide : 0), along == Direction.Axis.Z ? slide : 0)
				.without(Direction.get(Direction.AxisDirection.NEGATIVE, along), Direction.get(Direction.AxisDirection.POSITIVE, along)));
		seal(model, top, along, first, second, start, end);
		seal(model, top, along, second, first, start, end);
	}

	/** Fills the half pixel between the beam and the block edge on one side, two pixels behind the other side. */
	private static void seal(BoxModel model, double[] top, Direction.Axis along, Direction edge, Direction facing, double start, double end) {
		double[] from = new double[3];
		double[] to = new double[3];
		span(from, to, along, start, end);
		depth(from, to, top, edge, 0, 0.5);
		depth(from, to, top, facing, 2, 2);
		model.box(from, to, box -> box.face(facing, "seal"));
	}

	private static void span(double[] from, double[] to, Direction.Axis axis, double start, double end) {
		from[axis.ordinal()] = start;
		to[axis.ordinal()] = end;
	}

	/** Places a box between two depths, measured inwards from the given side of the machine. */
	private static void depth(double[] from, double[] to, double[] top, Direction side, double near, double far) {
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		double end = top[side.getAxis().ordinal()];
		span(from, to, side.getAxis(), positive ? end - far : near, positive ? end - near : far);
	}

	/** The status lamp: dark, cyan or orange. */
	static void lamp(BoxModel model, double x, double y, double z, Signal signal) {
		int u = signal.ordinal() * 4;
		model.box(x - 0.4, y - 0.4, z - 0.3, x + 2.4, y + 2.4, z + 0.5, "brass");
		model.box(x, y, z - 0.6, x + 2, y + 2, z, box -> {
			for (Direction side : Direction.values()) {
				box.face(side, "lamps", u, 0, u + 4, 4);
			}
			box.without(Direction.SOUTH).glowing(signal == Signal.OFF ? 0 : 15);
		});
	}

	// ---- Blocks

	static BoxModel casing() {
		BoxModel model = start().ambientOcclusion(true);
		model.box(1.5, 1.5, 1.5, 14.5, 14.5, 14.5, "shell");
		frame(model, 16, sides -> true);
		return model;
	}

	/** A low stove with a barred window on the fire, and behind it a hood with a chimney and two pistons. */
	static BoxModel fireboxGenerator(Signal signal, boolean item) {
		BoxModel model = start("firebox_chamber", "coal_bed", "vent");
		frame(model, 12, sides -> true);
		// The chamber is hollow: a back, two walls, a floor and a ceiling lined with bricks.
		model.box(1.5, 1.5, 8, 14.5, 10.5, 14.5, box -> box.all("shell").drawnAt(0, 2, 0).face(Direction.NORTH, "firebox_chamber").without(Direction.UP));
		model.box(1.5, 1.5, 1.5, 3, 10.5, 8, box -> box.all("shell").drawnAt(0, 2, 0).face(Direction.EAST, "firebox_chamber"));
		model.box(13, 1.5, 1.5, 14.5, 10.5, 8, box -> box.all("shell").drawnAt(0, 2, 0).face(Direction.WEST, "firebox_chamber"));
		model.box(3, 1.5, 1.5, 13, 3, 8, box -> box.all("shell").face(Direction.UP, "firebox_chamber").without(Direction.WEST, Direction.EAST));
		model.box(3, 9, 1.5, 13, 10.5, 8, box -> box.all("shell").face(Direction.DOWN, "firebox_chamber").without(Direction.WEST, Direction.EAST).face(Direction.UP, "vent", 3, 3.5, 13, 10));
		model.box(3, 3, 2.5, 13, 4.2, 8, box -> box.face(Direction.UP, "coal_bed").face(Direction.NORTH, "coal_bed"));
		for (double x : new double[] {5, 7.7, 10.4}) {
			model.box(x, 3, 0.9, x + 0.6, 9, 1.4, "steel");
		}
		model.box(4.8, 5.6, 0.4, 11.2, 6.4, 0.9, "brass");
		// Hood, chimney, and the two sockets where the pistons slide.
		model.box(1, 10.5, 8, 15, 14, 15, box -> box.all("steel").without(Direction.DOWN));
		model.box(10.5, 14, 9.5, 14.5, 16, 13.5, box -> box.all("steel").face(Direction.UP, "lamps", 12, 0, 16, 4));
		model.box(10, 14, 9, 15, 14.6, 14, "brass");
		for (double x : new double[] {2, 6}) {
			model.box(x, 14, 9.75, x + 3.5, 14.5, 13.25, box -> box.all("brass").face(Direction.UP, "lamps", 12, 0, 16, 4));
			if (item) {
				piston(model, x + 0.75);
			}
		}
		if (item) {
			model.texture("flame", block("flame")).texture("ember_glow", block("ember_glow"));
			model.box(3, 4, 5, 13, 9, 5, box -> box.face(Direction.NORTH, "flame", 0, 4, 16, 16).glowing(15));
			model.box(3, 4.25, 2.5, 13, 4.25, 8, box -> box.face(Direction.UP, "ember_glow").glowing(15));
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	private static void piston(BoxModel model, double x) {
		model.box(x + 0.5, 14.5, 11, x + 1.5, 15.2, 12, "steel");
		model.box(x, 15.2, 10.5, x + 2, 16, 12.5, "brass");
	}

	/** A heavy base and two towers holding the rollers in the open: items are seen being crushed. */
	static BoxModel rollerMill(Signal signal, boolean item) {
		BoxModel model = start("mill_deck", "mill_roller");
		model.texture("dark", block("furnace_inside"));
		frame(model, 16, sides -> sides[0] == Direction.DOWN || sides[1] == Direction.DOWN);
		// The base is hollow at the front: the dust falls into a real chute.
		model.box(1.5, 1.5, 5, 14.5, 8, 14.5, box -> box.all("shell").drawnAt(0, 3, 0).face(Direction.NORTH, "dark").without(Direction.UP));
		model.box(1.5, 1.5, 1.5, 4, 8, 5, box -> box.all("shell").drawnAt(0, 3, 0).face(Direction.EAST, "dark").without(Direction.UP));
		model.box(12, 1.5, 1.5, 14.5, 8, 5, box -> box.all("shell").drawnAt(0, 3, 0).face(Direction.WEST, "dark").without(Direction.UP));
		model.box(4, 6.8, 1.5, 12, 8, 5, box -> box.all("steel").face(Direction.DOWN, "dark").without(Direction.UP));
		model.box(4, 1.5, 1.5, 12, 3.2, 5, box -> box.all("steel").face(Direction.UP, "dark"));
		model.box(0.5, 8, 0.5, 15.5, 9, 15.5, box -> box.all("steel").face(Direction.UP, "mill_deck"));
		for (double x : new double[] {0, 13}) {
			double outside = x == 0 ? 0.5 : 13;
			model.box(outside, 9, 1, outside + 2.5, 15, 15, box -> box.all("steel").without(Direction.DOWN));
			double leg = x == 0 ? 0.5 : 14.5;
			model.box(leg, 3, 1, leg + 1, 8, 3, "steel");
			model.box(leg, 3, 13, leg + 1, 8, 15, "steel");
			double plate = x == 0 ? 0 : 15.5;
			for (double z : new double[] {3.25, 9.75}) {
				model.box(plate, 10.75, z, plate + 0.5, 13.75, z + 3, box -> box.all("brass").drawnAt(0, 0, -z));
			}
		}
		// The chute where the dust comes out.
		model.box(3.5, 6.8, 0.6, 12.5, 7.5, 1.5, "brass");
		model.box(3.5, 2.8, 0, 12.5, 3.4, 1.5, "brass");
		if (item) {
			model.box(3, 9.6, 1.9, 13, 14.9, 7.2, "mill_roller");
			model.box(3, 9.6, 8.6, 13, 14.9, 13.9, "mill_roller");
		}
		lamp(model, 7, 0.4, 0.5, signal);
		return model;
	}

	/** A wide oven, open at the front: three items cook on a rack under the coils. */
	static BoxModel coilFurnace(Signal signal, boolean item) {
		BoxModel model = start("furnace_inside", "furnace_grid");
		frame(model, 16, sides -> !(sides[0].getAxis() != Direction.Axis.Y && sides[1].getAxis() != Direction.Axis.Y
				&& (sides[0] == Direction.NORTH || sides[1] == Direction.NORTH)));
		for (double x : new double[] {0.5, 14}) {
			model.box(x, 3, 0.5, x + 1.5, 13, 3, box -> box.all("steel").without(Direction.UP, Direction.DOWN));
		}
		model.box(1.5, 1.5, 12, 14.5, 14.5, 14.5, box -> box.all("shell").face(Direction.NORTH, "furnace_inside"));
		model.box(1.5, 1.5, 1.5, 2, 14.5, 12, box -> box.all("shell").face(Direction.EAST, "furnace_inside"));
		model.box(14, 1.5, 1.5, 14.5, 14.5, 12, box -> box.all("shell").face(Direction.WEST, "furnace_inside"));
		model.box(2, 1.5, 1.5, 14, 4, 12, box -> box.all("shell").face(Direction.UP, "furnace_inside").face(Direction.NORTH, "steel").without(Direction.WEST, Direction.EAST));
		// A grate instead of a roof: the glow of the coils is seen from above.
		model.box(2, 14.5, 1.5, 14, 14.5, 12, box -> box.face(Direction.UP, "furnace_grid").face(Direction.DOWN, "furnace_grid"));
		model.box(2, 12.5, 1.5, 14, 14.5, 2.2, "steel");
		model.box(2, 5.6, 2, 14, 5.6, 12, box -> box.face(Direction.UP, "furnace_grid").face(Direction.DOWN, "furnace_grid"));
		model.box(2, 5.2, 1.6, 14, 6, 2.2, "steel");
		if (item) {
			model.texture("coil", block("item_coil"));
			for (double z : new double[] {3, 6, 9}) {
				model.box(2, 10.4, z, 14, 11.8, z + 1.4, "coil");
			}
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	/** A glass column between two heavy caps. */
	static BoxModel battery(Signal signal, boolean item) {
		BoxModel model = start("battery_glass", "energy");
		for (double y : new double[] {0, 13}) {
			boolean high = y > 0;
			model.box(2.5, high ? 13 : 0.5, 2.5, 13.5, high ? 15.5 : 3, 13.5, "steel");
			for (int corner = 0; corner < 4; corner++) {
				double x = (corner & 1) == 0 ? 2 : 11;
				double z = (corner & 2) == 0 ? 2 : 11;
				model.box(x, y, z, x + 3, y + 3, z + 3, box -> box.all("shell").drawnAt(x == 2 ? -2 : 2, 0, z == 2 ? -2 : 2));
			}
		}
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 2.5 : 12;
			double z = (corner & 2) == 0 ? 2.5 : 12;
			model.box(x, 3, z, x + 1.5, 13, z + 1.5, box -> box.all("steel").without(Direction.UP, Direction.DOWN));
		}
		model.box(6, 15.5, 6, 10, 16, 10, "brass");
		// Where the cables plug in.
		model.box(0, 6, 6, 4, 10, 10, "steel");
		model.box(12, 6, 6, 16, 10, 10, "steel");
		model.box(6, 6, 12, 10, 10, 16, "steel");
		model.box(4, 3, 4, 12, 13, 12, box -> box.all("battery_glass").without(Direction.UP, Direction.DOWN));
		if (item) {
			model.box(5, 3, 5, 11, 8, 11, box -> box.all("energy").without(Direction.DOWN).glowing(15));
		}
		lamp(model, 7, 0.6, 2.5, signal);
		return model;
	}

	// ---- Cable

	private static String suffix(Flow flow) {
		return "_" + flow.getSerializedName();
	}

	static BoxModel cableCore(Flow flow) {
		String core = flow == Flow.NONE ? "cable_core" : "cable_core" + suffix(flow);
		return start().texture("core", block(core)).box(5, 5, 5, 11, 11, 11, box -> box.all("core").glowing(flow == Flow.NONE ? 0 : 6));
	}

	/**
	 * Half a cable: the northern one goes from the edge to the core, the southern one from the core to the edge.
	 * The light is placed along the whole block, so that pulses run from cable to cable without a jump.
	 */
	static BoxModel cableArm(Flow flow, boolean south) {
		BoxModel model = start("cable_arm").texture("light", block("cable_light" + suffix(flow)));
		arm(model, flow, south);
		return model;
	}

	private static void arm(BoxModel model, Flow flow, boolean south) {
		double z1 = south ? 11 : 0;
		double z2 = south ? 16 : 5;
		double ring = south ? 15 : 0;
		Direction inside = south ? Direction.NORTH : Direction.SOUTH;
		model.box(6, 6, z1, 10, 10, z2, box -> {
			alongRows(box, "cable_arm", 0, 4, z1, z2);
			box.face(inside.getOpposite(), "steel", 6, 6, 10, 10);
		});
		int glow = flow == Flow.NONE ? 0 : 15;
		model.box(7, 5.95, z1, 9, 10.05, z2, box -> {
			alongRows(box, "light", 0, 2, z1, z2);
			box.without(Direction.WEST, Direction.EAST).glowing(glow);
		});
		model.box(5.95, 7, z1, 10.05, 9, z2, box -> {
			alongRows(box, "light", 0, 2, z1, z2);
			box.without(Direction.UP, Direction.DOWN).glowing(glow);
		});
		model.box(5.5, 5.5, ring, 10.5, 10.5, ring + 1, "brass");
	}

	/** Turns the texture so that its rows follow the z axis on the four long sides. */
	private static void alongRows(BoxModel.Box box, String texture, double u1, double u2, double z1, double z2) {
		box.face(Direction.UP, texture, u1, z1, u2, z2)
				.face(Direction.DOWN, texture, u1, z1, u2, z2, 180)
				.face(Direction.WEST, texture, u1, z1, u2, z2, 270)
				.face(Direction.EAST, texture, u1, z1, u2, z2, 90);
	}

	static BoxModel cableItem() {
		BoxModel model = start("cable_arm").texture("light", block("cable_light" + suffix(Flow.LOW))).texture("core", block("cable_core_low"));
		model.box(5, 5, 5, 11, 11, 11, "core");
		arm(model, Flow.LOW, false);
		arm(model, Flow.LOW, true);
		return model;
	}


	// ---- Pressure

	/** Glass from top to bottom: the fluid is the decoration. */
	static BoxModel fluidTank(Signal signal, boolean item) {
		BoxModel model = start("tank_glass");
		frame(model, 16, sides -> sides[0].getAxis() == Direction.Axis.Y || sides[1].getAxis() == Direction.Axis.Y);
		model.box(1.5, 0.5, 1.5, 14.5, 2.5, 14.5, "shell");
		model.box(1.5, 13.5, 1.5, 14.5, 15, 14.5, "shell");
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 0.6 : 13.9;
			double z = (corner & 2) == 0 ? 0.6 : 13.9;
			model.box(x, 3, z, x + 1.5, 13, z + 1.5, box -> box.all("steel").without(Direction.UP, Direction.DOWN));
		}
		model.box(1.2, 2.5, 1.2, 14.8, 13.5, 14.8, MachineModels::window);
		if (item) {
			model.texture("flow", block("pipe_flow_water"));
			model.box(2, 2.5, 2, 14, 9, 14, box -> box.all("flow").without(Direction.DOWN));
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	private static void window(BoxModel.Box box) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			box.face(side, "tank_glass", 2, 2, 14, 14);
		}
	}

	/** Open at the front on a drum of hose, which unwinds as the pump looks for liquid. */
	static BoxModel hosePump(Signal signal, boolean item) {
		BoxModel model = start("hose", "hose_coil");
		openFront(model, "seal");
		for (double x : new double[] {2, 12.6}) {
			model.box(x, 4, 6.5, x + 1.4, 11, 9.5, "steel");
			model.box(x - 0.1, 7.2, 6.9, x + 1.5, 9.4, 9.1, "brass");
		}
		model.box(6, 0, 6, 10, 0.6, 10, "brass");
		model.box(5.5, 4, 5.5, 10.5, 4.6, 10.5, "brass");
		if (item) {
			// Three crossed boxes stand for the octagon that the renderer can turn.
			octagon(model, "hose_coil", 4, 12, 3.2);
			octagon(model, "brass", 3.4, 4.2, 3.7);
			octagon(model, "brass", 11.8, 12.6, 3.7);
			model.box(7, 4, 7, 9, 8, 9, "hose");
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	private static void octagon(BoxModel model, String texture, double x1, double x2, double radius) {
		for (double[] half : new double[][] {{1, 0.414}, {0.72, 0.72}, {0.414, 1}}) {
			model.box(x1, 8.3 - radius * half[0], 8 - radius * half[1], x2, 8.3 + radius * half[0], 8 + radius * half[1], texture);
		}
	}

	/** Two bubbling columns: hydrogen on the left, oxygen on the right. They rise through the lid, so the gases are seen from afar. */
	static BoxModel electrolyzer(Signal signal, boolean item) {
		BoxModel model = start("column_glass", "polished");
		openFront(model, "seal", 13);
		for (double x : new double[] {2.6, 8.6}) {
			model.box(x, 4, 3, x + 4.8, 15.5, 7.8, box -> {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					box.face(side, "column_glass", 0, 0, 4.8, 11.5);
				}
			});
			model.box(x - 0.2, 3.9, 2.8, x + 5, 4.7, 8, "brass");
			// A ring where the column goes through the lid. Hollow, or the brass would be seen through the gas.
			model.box(x - 0.4, 11.5, 2.6, x + 5.2, 12.2, 3, "brass");
			model.box(x - 0.4, 11.5, 7.8, x + 5.2, 12.2, 8.2, "brass");
			model.box(x - 0.4, 11.5, 3, x, 12.2, 7.8, "brass");
			model.box(x + 4.8, 11.5, 3, x + 5.2, 12.2, 7.8, "brass");
			model.box(x - 0.2, 15.3, 2.8, x + 5, 16, 8, "brass");
			// The electrode, between the glass and the water that would hide it.
			model.box(x + 2.1, 4.7, 3.05, x + 2.7, 7.6, 3.35, "polished");
		}
		if (item) {
			model.texture("water", block("pipe_flow_water")).texture("hydrogen", block("pipe_flow_hydrogen")).texture("oxygen", block("pipe_flow_oxygen"));
			for (double x : new double[] {3, 9}) {
				model.box(x, 4.8, 3.4, x + 4, 8.6, 7.4, box -> box.all("water").glowing(8));
				model.box(x, 8.7, 3.4, x + 4, 15.2, 7.4, box -> box.all(x == 9 ? "hydrogen" : "oxygen").glowing(12));
			}
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	/** A cabinet hollow at the front, between a base and a lid. */
	private static void openFront(BoxModel model, String inside) {
		openFront(model, inside, 16);
	}

	private static void openFront(BoxModel model, String inside, double height) {
		model.texture(inside, block(inside));
		frame(model, height, sides -> !(sides[0].getAxis() != Direction.Axis.Y && sides[1].getAxis() != Direction.Axis.Y
				&& (sides[0] == Direction.NORTH || sides[1] == Direction.NORTH)));
		for (double x : new double[] {0.5, 14}) {
			model.box(x, 3, 0.5, x + 1.5, height - 3, 3, box -> box.all("steel").without(Direction.UP, Direction.DOWN));
		}
		// A lower cabinet keeps the emblem in the middle of its panels.
		double lift = (16 - height) / 2;
		double lid = height - 1.5;
		model.box(1.5, 1.5, 12, 14.5, lid, 14.5, box -> box.all("shell").drawnAt(0, lift, 0).face(Direction.NORTH, inside));
		model.box(1.5, 1.5, 1.5, 2, lid, 12, box -> box.all("shell").drawnAt(0, lift, 0).face(Direction.EAST, inside));
		model.box(14, 1.5, 1.5, 14.5, lid, 12, box -> box.all("shell").drawnAt(0, lift, 0).face(Direction.WEST, inside));
		model.box(2, 1.5, 1.5, 14, 4, 12, box -> box.all("shell").face(Direction.UP, "steel").face(Direction.NORTH, "steel").without(Direction.WEST, Direction.EAST));
		model.box(2, lid - 2, 1.5, 14, lid, 12, box -> box.all("shell").face(Direction.DOWN, inside).face(Direction.NORTH, "steel").without(Direction.WEST, Direction.EAST));
	}

	/** A low drum, with the arms spinning above its rim. */
	static BoxModel centrifuge(Signal signal, boolean item) {
		BoxModel model = start("vent", "hose");
		frame(model, 12, sides -> true);
		model.box(1.5, 1.5, 1.5, 14.5, 10.5, 14.5, box -> box.all("shell").drawnAt(0, 2, 0).face(Direction.UP, "vent"));
		model.box(5.5, 10.5, 5.5, 10.5, 11.6, 10.5, "steel");
		model.box(6, 11.6, 6, 10, 12.2, 10, "brass");
		if (item) {
			model.texture("polished", block("polished"));
			model.box(7, 12, 7, 9, 15.6, 9, "brass");
			model.box(5.4, 13.4, 7.2, 10.6, 14.4, 8.8, "polished");
			bucket(model, 1);
			bucket(model, 10.6);
		}
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	/** Like the helmet of a diver: a brass grille on each side, and nothing behind but the dark. */
	static BoxModel outfall(Signal signal, boolean item) {
		BoxModel model = start("outfall_grille");
		frame(model, 16, sides -> true);
		for (Direction side : Direction.values()) {
			double[] from = {1.5, 1.5, 1.5};
			double[] to = {14.5, 14.5, 14.5};
			int axis = side.getAxis().ordinal();
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			from[axis] = positive ? 14.4 : 1.6;
			to[axis] = from[axis];
			model.box(from, to, box -> box.face(side, "outfall_grille").face(side.getOpposite(), "outfall_grille"));
			// The rim of the mouth, in relief.
			rim(model, side);
		}
		model.box(5.5, 5.5, 5.5, 10.5, 10.5, 10.5, box -> {
			box.all("seal");
			if (item || signal != Signal.OFF) {
				box.all("glow").glowing(13);
			}
		});
		model.texture("glow", block("pipe_flow_hydrogen"));
		lamp(model, 7, 0.7, 0.5, signal);
		return model;
	}

	private static void rim(BoxModel model, Direction side) {
		int axis = side.getAxis().ordinal();
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		int across = (axis + 1) % 3;
		int along = (axis + 2) % 3;
		for (double[] piece : new double[][] {{5, 1.9, 11, 3}, {5, 13, 11, 14.1}, {1.9, 5, 3, 11}, {13, 5, 14.1, 11}, {3, 3, 5, 4.1}, {11, 3, 13, 4.1}, {3, 11.9, 5, 13}, {11, 11.9, 13, 13}, {3, 4.1, 4.1, 5}, {11.9, 4.1, 13, 5}, {3, 11, 4.1, 11.9}, {11.9, 11, 13, 11.9}}) {
			double[] from = new double[3];
			double[] to = new double[3];
			from[axis] = positive ? 14.3 : 0.6;
			to[axis] = positive ? 15.4 : 1.7;
			from[across] = piece[0];
			from[along] = piece[1];
			to[across] = piece[2];
			to[along] = piece[3];
			model.box(from, to, box -> box.all("brass").without(side.getOpposite()));
		}
	}

	/** Two crossed pairs of sheets of fire. The front is two blocks high. */
	static BoxModel lakeFire(int age, boolean second) {
		String texture = age == 0 ? "lake_fire_front" : "lake_fire";
		BoxModel model = new BoxModel().texture("particle", block(texture)).texture("fire", block(texture)).ambientOcclusion(false);
		double u = second ? 8 : 0;
		double v = age == 2 ? 8 : 0;
		double high = age == 0 ? 32 : 16;
		double tall = age == 0 ? 16 : 8;
		// The surface of the water is two pixels under the block that burns.
		double low = -1.8;
		for (double depth : new double[] {3.5, 12.5}) {
			model.box(0, low, depth, 16, high + low, depth, box -> box.face(Direction.NORTH, "fire", u, v, u + 8, v + tall).face(Direction.SOUTH, "fire", u + 8, v, u, v + tall).glowing(15));
			model.box(depth, low, 0, depth, high + low, 16, box -> box.face(Direction.WEST, "fire", u + 8, v, u, v + tall).face(Direction.EAST, "fire", u, v, u + 8, v + tall).glowing(15));
		}
		return model;
	}

	/** The same open bucket as the one drawn by the renderer. */
	private static void bucket(BoxModel model, double x) {
		model.box(x, 12.6, 5.8, x + 4.4, 13.2, 10.2, "polished");
		for (boolean rim : new boolean[] {false, true}) {
			String texture = rim ? "brass" : "polished";
			double bottom = rim ? 14 : 13.2;
			double top = rim ? 14.8 : 14;
			model.box(x, bottom, 5.8, x + 0.6, top, 10.2, texture);
			model.box(x + 3.8, bottom, 5.8, x + 4.4, top, 10.2, texture);
			model.box(x + 0.6, bottom, 5.8, x + 3.8, top, 6.4, texture);
			model.box(x + 0.6, bottom, 9.6, x + 3.8, top, 10.2, texture);
		}
	}

	/** What flows in a pipe can be read at night, and lava is as bright as anywhere else. */
	private static int glow(PipeContent content) {
		return content == PipeContent.LAVA ? 13 : content == PipeContent.CONTAMINATED_WATER ? 11 : 8;
	}

	static BoxModel pipeCore(PipeContent content) {
		String core = content == PipeContent.NONE ? "pipe_core" : "pipe_core_" + content.getSerializedName();
		BoxModel model = start(core).box(4, 4, 4, 12, 12, 12, core);
		if (content != PipeContent.NONE) {
			// The same drawing again, a hair in front of each window: only the fluid glows, not the steel around it.
			model.box(6, 6, 3.95, 10, 10, 12.05, box -> box.face(Direction.NORTH, core).face(Direction.SOUTH, core).glowing(glow(content)));
			model.box(3.95, 6, 6, 12.05, 10, 10, box -> box.face(Direction.WEST, core).face(Direction.EAST, core).glowing(glow(content)));
			model.box(6, 3.95, 6, 10, 12.05, 10, box -> box.face(Direction.UP, core).face(Direction.DOWN, core).glowing(glow(content)));
		}
		return model;
	}

	/** Like the arms of a cable, but wider, and with a window on the real fluid. */
	static BoxModel pipeArm(PipeContent content, boolean south) {
		BoxModel model = start("pipe_arm");
		pipeArm(model, content, south);
		return model;
	}

	private static void pipeArm(BoxModel model, PipeContent content, boolean south) {
		double z1 = south ? 12 : 0;
		double z2 = south ? 16 : 4;
		model.box(4, 4, z1, 12, 12, z2, box -> {
			alongRows(box, "pipe_arm", 0, 8, z1, z2);
			box.face(south ? Direction.SOUTH : Direction.NORTH, "steel", 4, 4, 12, 12);
		});
		if (content != PipeContent.NONE) {
			model.texture("flow", block("pipe_flow_" + content.getSerializedName()));
			model.box(7, 3.95, z1, 9, 12.05, z2, box -> {
				alongRows(box, "flow", 0, 2, z1, z2);
				box.without(Direction.WEST, Direction.EAST).glowing(glow(content));
			});
			model.box(3.95, 7, z1, 12.05, 9, z2, box -> {
				alongRows(box, "flow", 0, 2, z1, z2);
				box.without(Direction.UP, Direction.DOWN).glowing(glow(content));
			});
		}
		// Thin collars: the window is what must be seen.
		double ring = south ? 15.5 : 0;
		model.box(3.6, 3.6, ring, 12.4, 12.4, ring + 0.5, "brass");
	}

	static BoxModel pipeItem() {
		BoxModel model = pipeCore(PipeContent.HYDROGEN).texture("pipe_arm", block("pipe_arm"));
		pipeArm(model, PipeContent.HYDROGEN, false);
		pipeArm(model, PipeContent.HYDROGEN, true);
		return model;
	}

	static String modelSuffix(Signal signal) {
		return signal == Signal.OFF ? "" : "_" + signal.name().toLowerCase(Locale.ROOT);
	}
}
