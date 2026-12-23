package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.Signal;
import net.minecraft.core.Direction;

/** The shapes of the Ignition tier: slender pylons, seen against the sky, and an anchor that keeps low under the base. */
final class StarModels {
	private StarModels() {
	}

	/** A column that stacks without a seam, with a line of magnetism on its four sides and a collar in the middle. */
	static BoxModel mast() {
		BoxModel model = MachineModels.start("pylon_mast", "magnet_light", "core_winding");
		model.box(4.5, 0, 4.5, 11.5, 16, 11.5, box -> box.all("pylon_mast").face(Direction.UP, "steel").face(Direction.DOWN, "steel"));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean alongX = side.getAxis() == Direction.Axis.Z;
			double near = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 11.5 : 4.3;
			model.box(alongX ? 7.4 : near, 0, alongX ? near : 7.4, alongX ? 8.6 : near + 0.2, 16, alongX ? near + 0.2 : 8.6, box -> box.face(side, "magnet_light").glowing(5));
		}
		for (double y : new double[] {0, 14.5}) {
			model.box(3.5, y, 3.5, 12.5, y + 1.5, 12.5, "steel");
		}
		model.box(3.75, 6.5, 3.75, 12.25, 9.5, 12.25, "core_winding");
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 2.75 : 11.75;
			double z = (corner & 2) == 0 ? 2.75 : 11.75;
			model.box(x, 1.5, z, x + 1.5, 14.5, z + 1.5, box -> box.all("brass").without(Direction.UP, Direction.DOWN));
		}
		return model;
	}

	/** Four claws around a cradle. An ampoule waits in it, then the field shines through. */
	static BoxModel head(boolean primed, boolean lit) {
		BoxModel model = MachineModels.start("pylon_mast", "magnet_light", "core_winding", "lance_light", "chamber_glass", "plasma_heart");
		model.box(3.5, 0, 3.5, 12.5, 1.5, 12.5, "steel");
		model.box(2, 1.5, 2, 14, 4, 14, box -> box.all("shell").face(Direction.UP, "steel").drawnAt(0, 6, 0));
		model.box(1.5, 2.25, 1.5, 14.5, 3.25, 14.5, box -> box.all("brass").without(Direction.UP, Direction.DOWN));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			// Each claw goes out, up, then bends towards the middle.
			claw(model, side, 0.5, 3, 4, 11.5, "steel");
			claw(model, side, 1.5, 4, 11, 13.5, "steel");
			claw(model, side, 3, 5.5, 13, 15.5, "brass");
			claw(model, side, 0.3, 0.5, 5, 10.5, lit ? "magnet_light" : "seal");
		}
		model.box(5.5, 4, 5.5, 10.5, 5, 10.5, "core_winding");
		if (lit) {
			model.box(6.25, 5, 6.25, 9.75, 13, 9.75, box -> box.all("magnet_light").glowing(15));
			model.box(5.25, 7, 5.25, 10.75, 8, 10.75, box -> box.all("magnet_light").glowing(15));
			model.box(5.25, 10, 5.25, 10.75, 11, 10.75, box -> box.all("magnet_light").glowing(15));
		} else if (primed) {
			model.box(6.25, 5, 6.25, 9.75, 6, 9.75, "brass");
			model.box(6.75, 6, 6.75, 9.25, 10.5, 9.25, box -> box.all("lance_light").glowing(14));
			model.box(6.25, 10.5, 6.25, 9.75, 11.5, 9.75, "brass");
		} else {
			model.box(6.25, 5, 6.25, 9.75, 5.5, 9.75, "brass");
			model.box(7.25, 5.5, 7.25, 8.75, 6.25, 8.75, box -> box.all("magnet_light").glowing(4));
		}
		return model;
	}

	/** A bar of a claw: two depths from its side, and two heights. */
	private static void claw(BoxModel model, Direction side, double near, double far, double y1, double y2, String texture) {
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		double from = positive ? 16 - far : near;
		double to = positive ? 16 - near : far;
		boolean glow = texture.equals("magnet_light");
		if (side.getAxis() == Direction.Axis.X) {
			model.box(from, y1, 6.75, to, y2, 9.25, box -> box.all(texture).glowing(glow ? 13 : 0));
		} else {
			model.box(6.75, y1, from, 9.25, y2, to, box -> box.all(texture).glowing(glow ? 13 : 0));
		}
	}

	/** A low table of magnets around a well, from which the light rises. */
	static BoxModel anchor(boolean burning, Signal signal) {
		BoxModel model = MachineModels.start("anchor_top", "magnet_light", "core_winding", "lance_light");
		MachineModels.frame(model, 7, sides -> true);
		model.box(1.5, 1.5, 1.5, 14.5, 6.5, 14.5, box -> box.all("shell").without(Direction.UP));
		model.box(0.75, 6.25, 0.75, 15.25, 7, 15.25, box -> box.all("steel").face(Direction.UP, "anchor_top"));
		int u = signal.ordinal() * 4;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			double from = positive ? 11 : 3;
			double to = positive ? 13 : 5;
			boolean alongX = side.getAxis() == Direction.Axis.X;
			model.box(alongX ? from : 6, 7, alongX ? 6 : from, alongX ? to : 10, 11, alongX ? 10 : to, box -> box.all("core_winding").without(Direction.DOWN));
			model.box(alongX ? from - 0.25 : 5.75, 11, alongX ? 5.75 : from - 0.25, alongX ? to + 0.25 : 10.25, 12, alongX ? 10.25 : to + 0.25, "brass");
			// A lamp on each side: nobody should have to walk around it.
			double lampFrom = positive ? 14.4 : 1;
			model.box(alongX ? lampFrom : 7, 3, alongX ? 7 : lampFrom, alongX ? lampFrom + 0.6 : 9, 5, alongX ? 9 : lampFrom + 0.6, box -> {
				for (Direction face : Direction.values()) {
					box.face(face, "lamps", u, 0, u + 4, 4);
				}
				box.glowing(signal == Signal.OFF ? 0 : 15);
			});
		}
		if (burning) {
			model.box(6, 7, 6, 10, 10, 10, box -> box.all("lance_light").without(Direction.DOWN).glowing(15));
		} else {
			model.box(7, 7, 7, 9, 8.5, 9, box -> box.all("magnet_light").without(Direction.DOWN).glowing(8));
		}
		return model;
	}

	/** The plate of a gate, flush with the floor around it. The well in its middle shines while space is open. */
	static BoxModel gateCore(boolean open) {
		BoxModel model = MachineModels.start("gate_plate", "magnet_light", "core_winding", "stellar_plate");
		model.box(0, 0, 0, 16, 3, 16, "steel");
		model.box(1, 3, 1, 15, 11, 15, box -> box.all("core_winding").without(Direction.UP, Direction.DOWN));
		model.box(0, 11, 0, 16, 16, 16, box -> box.all("shell").face(Direction.UP, "gate_plate"));
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 0.25 : 13.25;
			double z = (corner & 2) == 0 ? 0.25 : 13.25;
			model.box(x, 3, z, x + 2.5, 11, z + 2.5, box -> box.all("brass").without(Direction.UP, Direction.DOWN));
		}
		if (open) {
			model.box(5, 15.5, 5, 11, 16.05, 11, box -> box.face(Direction.UP, "magnet_light").glowing(15));
		}
		return model;
	}

	/** It leaves its mast straight up, then bends over the floor towards the corner opposite to it. */
	static BoxModel gateClaw(boolean open) {
		BoxModel model = MachineModels.start("pylon_mast", "magnet_light", "core_winding", "stellar_plate", "seal");
		model.box(2, 0, 2, 14, 2, 14, "brass");
		model.box(3, 2, 3, 12, 6, 12, "steel");
		model.box(2.25, 3, 2.25, 12.75, 4.5, 12.75, box -> box.all("core_winding").without(Direction.UP, Direction.DOWN));
		model.box(5, 6, 5, 14, 10, 14, "stellar_plate");
		model.box(4.5, 6, 4.5, 6.5, 11.5, 6.5, "brass");
		model.box(8.5, 9, 8.5, 16.5, 12.5, 16.5, "steel");
		model.box(8, 10, 8, 10, 14, 10, "brass");
		model.box(12.5, 11, 12.5, 19.5, 14, 19.5, "stellar_plate");
		model.box(17, 10, 17, 22, 13.25, 22, "brass");
		model.box(20, 8.5, 20, 23.5, 11.5, 23.5, box -> box.all(open ? "magnet_light" : "seal").glowing(open ? 15 : 0));
		return model;
	}

	/** A small mount on three steps. The eye that it carries turns towards its star: the renderer draws it. */
	static BoxModel lens(Signal signal, boolean item) {
		BoxModel model = MachineModels.start("core_winding", "star_eye", "magnet_light");
		model.box(2, 0, 2, 14, 2, 14, box -> box.all("shell").face(Direction.UP, "steel"));
		model.box(3.5, 2, 3.5, 12.5, 3, 12.5, "brass");
		model.box(6, 3, 6, 10, 4.5, 10, "steel");
		for (double x : new double[] {1.5, 13}) {
			model.box(x, 2, 7, x + 1.5, 11, 9, "steel");
			model.box(x - 0.25, 9, 6.5, x + 1.75, 11, 9.5, "brass");
		}
		int u = signal.ordinal() * 4;
		model.box(7, 0.5, 1.6, 9, 1.75, 2, box -> box.face(Direction.NORTH, "lamps", u, 0, u + 4, 4).glowing(signal == Signal.OFF ? 0 : 15));
		if (item) {
			eye(model);
		}
		return model;
	}

	/** The same eye as in the world, looking up at the front. */
	private static void eye(BoxModel model) {
		model.box(3.5, 5.5, 7, 12.5, 14.5, 9, box -> box.all("brass").face(Direction.NORTH, "star_eye").face(Direction.SOUTH, "star_eye"));
	}
}
