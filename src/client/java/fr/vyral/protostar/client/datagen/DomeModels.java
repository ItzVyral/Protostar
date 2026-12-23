package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.Signal;
import net.minecraft.core.Direction;

/** The two blocks of the dome that are worked by hand. All the rest unfolds from them, and is far too big for a model. */
final class DomeModels {
	private DomeModels() {
	}

	/** Four screens that lean back on a narrow foot, around a lens where the whole dome can be read. */
	static BoxModel console(Signal signal, boolean item) {
		BoxModel model = MachineModels.start("dome_screen", "magnet_light", "core_winding", "lance_light", "star_eye");
		model.box(3, 0, 3, 13, 1.5, 13, "steel");
		model.box(4.5, 1.5, 4.5, 11.5, 7, 11.5, box -> box.all("core_winding").without(Direction.UP, Direction.DOWN));
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 3.5 : 11;
			double z = (corner & 2) == 0 ? 3.5 : 11;
			model.box(x, 1.5, z, x + 1.5, 8, z + 1.5, box -> box.all("brass").without(Direction.UP, Direction.DOWN));
		}
		model.box(1.5, 7, 1.5, 14.5, 9, 14.5, "shell");
		model.box(1, 8.4, 1, 15, 9, 15, "brass");
		boolean on = signal == Signal.ON;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			boolean alongX = side.getAxis() == Direction.Axis.X;
			// Three steps: a slope, in the blocks of this mod.
			for (int step = 0; step < 3; step++) {
				double near = 1.4 + step * 1.3;
				double y = 9 + step * 1.4;
				double from = positive ? 16 - near - 1.3 : near;
				double to = from + 1.3;
				double inset = 1.4 + step * 1.3;
				int top = 10 - step * 5;
				model.box(alongX ? from : inset, y, alongX ? inset : from, alongX ? to : 16 - inset, y + 1.4, alongX ? 16 - inset : to, box -> box.all("steel").face(side, "dome_screen", 1, top, 15, top + 5)
						.face(Direction.UP, "steel").glowing(on ? 15 : 4));
			}
		}
		model.box(5.3, 9, 5.3, 10.7, 13.4, 10.7, box -> box.all("steel").without(Direction.DOWN));
		model.box(5.8, 13.4, 5.8, 10.2, 14, 10.2, box -> box.all("brass").face(Direction.UP, "star_eye", 3, 3, 13, 13).glowing(on ? 15 : 6));
		int u = signal.ordinal() * 4;
		model.box(7, 7.2, 1.2, 9, 8.3, 1.5, box -> box.face(Direction.NORTH, "lamps", u, 0, u + 4, 4).glowing(signal == Signal.OFF ? 0 : 15));
		return model;
	}

	/** A heavy clot, bigger than a block, that sank into the grating. */
	static BoxModel slag() {
		BoxModel model = MachineModels.start("slag");
		model.box(-3, -13, -2, 15, -6, 17, "slag");
		model.box(1, -9, 1, 17, 2, 15, "slag");
		model.box(-1, -4, 4, 10, 6, 18, "slag");
		model.box(5, 0, -1, 14, 9, 9, "slag");
		model.box(3, 6, 5, 9, 12, 12, box -> box.all("slag").glowing(6));
		model.box(12, -10, 10, 19, -3, 18, box -> box.all("slag").glowing(4));
		return model;
	}

	/** A jaw that waits for its rib: open while it holds nothing, closed on its light afterwards. */
	static BoxModel socket(boolean rib, boolean cannon, boolean lit) {
		BoxModel model = MachineModels.start("pylon_mast", "magnet_light", "core_winding", "lance_light", "stellar_plate");
		model.box(2, 0, 2, 14, 2, 14, "brass");
		model.box(1, 2, 1, 15, 6, 15, box -> box.all("shell").face(Direction.UP, "steel"));
		model.box(0.6, 3.2, 0.6, 15.4, 4.4, 15.4, box -> box.all("core_winding").without(Direction.UP, Direction.DOWN));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			boolean alongX = side.getAxis() == Direction.Axis.X;
			double back = rib ? 1.6 : 0.2;
			double from = positive ? 16 - back - 2.6 : back;
			model.box(alongX ? from : 5, 6, alongX ? 5 : from, alongX ? from + 2.6 : 11, 14, alongX ? 11 : from + 2.6, "stellar_plate");
			model.box(alongX ? from - 0.2 : 4.6, 13, alongX ? 4.6 : from - 0.2, alongX ? from + 2.8 : 11.4, 15, alongX ? 11.4 : from + 2.8, "brass");
			double light = positive ? 16 - back - 0.1 : back - 0.15;
			model.box(alongX ? light : 7.2, 7, alongX ? 7.2 : light, alongX ? light + 0.25 : 8.8, 12.4, alongX ? 8.8 : light + 0.25, box -> box.all(cannon || lit ? "lance_light" : "seal").glowing(lit ? 15 : cannon ? 7 : 0));
		}
		if (rib) {
			model.box(5, 6, 5, 11, 16, 11, box -> box.all("steel").without(Direction.DOWN));
			model.box(4.8, 9, 4.8, 11.2, 11, 11.2, box -> box.all(lit ? "lance_light" : "core_winding").without(Direction.UP, Direction.DOWN).glowing(lit ? 15 : 0));
		} else {
			model.box(6.5, 6, 6.5, 9.5, 8, 9.5, box -> box.all("magnet_light").glowing(6));
		}
		return model;
	}
}
