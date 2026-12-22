package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.Signal;
import net.minecraft.core.Direction;

/** The shapes of the Stellar tier: a forge that opens like a hand, and a hammer that holds a small star. */
final class StellarModels {
	private StellarModels() {
	}

	/** A low table with a well in its middle, and four claws that lean out, then bend over it. */
	static BoxModel forge(Signal signal, boolean item) {
		BoxModel model = MachineModels.start("forge_deck", "magnet_light", "core_winding", "lance_light", "stellar_plate");
		MachineModels.frame(model, 6, sides -> true);
		model.box(1.5, 1, 1.5, 14.5, 5.5, 14.5, box -> box.all("stellar_plate").without(Direction.UP));
		model.box(0.75, 5.25, 0.75, 15.25, 6, 15.25, box -> box.all("steel").face(Direction.UP, "forge_deck"));
		boolean on = signal == Signal.ON;
		// The rim of the well, and what sleeps in it.
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			boolean alongX = side.getAxis() == Direction.Axis.X;
			double near = positive ? 11 : 4;
			model.box(alongX ? near : 5, 6, alongX ? 5 : near, alongX ? near + 1 : 11, 7.5, alongX ? 11 : near + 1, "core_winding");
			model.box(alongX ? near - 0.15 : 4.85, 7.5, alongX ? 4.85 : near - 0.15, alongX ? near + 1.15 : 11.15, 8, alongX ? 11.15 : near + 1.15, "brass");
			// A lamp on each side.
			double lamp = positive ? 14.4 : 1;
			int u = signal.ordinal() * 4;
			model.box(alongX ? lamp : 7, 2.2, alongX ? 7 : lamp, alongX ? lamp + 0.6 : 9, 4.2, alongX ? 9 : lamp + 0.6, box -> {
				for (Direction face : Direction.values()) {
					box.face(face, "lamps", u, 0, u + 4, 4);
				}
				box.glowing(signal == Signal.OFF ? 0 : 15);
			});
		}
		model.box(5, 6.1, 5, 11, on ? 7 : 6.4, 11, box -> box.all(on ? "lance_light" : "magnet_light").without(Direction.DOWN).glowing(on ? 15 : 3));
		for (int corner = 0; corner < 4; corner++) {
			boolean east = (corner & 1) != 0;
			boolean south = (corner & 2) != 0;
			claw(model, east, south, 1.5, 4.5, 6, 8, "steel", 0);
			claw(model, east, south, 0.75, 3.5, 8, 11.5, "stellar_plate", 0);
			claw(model, east, south, 0.5, 3.75, 10.5, 11.25, "brass", 0);
			claw(model, east, south, 1.5, 4, 11.5, 13.75, "steel", 0);
			claw(model, east, south, 2.75, 5.25, 13.25, 15, "brass", 0);
			// The magnets, on the inside where they pull.
			claw(model, east, south, 3.4, 3.7, 8.4, 10.3, "magnet_light", on ? 15 : 7);
			claw(model, east, south, 4.75, 5.5, 13.6, 14.6, "magnet_light", on ? 15 : 7);
		}
		if (item) {
			model.box(6.5, 9.5, 6.5, 9.5, 12.5, 9.5, box -> box.all("lance_light").glowing(15));
			model.box(6, 10.25, 6, 10, 11.75, 10, box -> box.all("lance_light").glowing(15));
		}
		return model;
	}

	/** A bar of a claw, given from its corner towards the middle. */
	private static void claw(BoxModel model, boolean east, boolean south, double near, double far, double y1, double y2, String texture, int glow) {
		model.box(east ? 16 - far : near, y1, south ? 16 - far : near, east ? 16 - near : far, y2, south ? 16 - near : far, box -> box.all(texture).glowing(glow));
	}

	/** Upright: the handle goes down, the two heads look left and right, and the star floats between them. */
	static BoxModel hammer() {
		BoxModel model = MachineModels.start("stellar_plate", "magnet_light", "core_winding", "star_glow", "glove_leather").ambientOcclusion(false);
		// The handle.
		model.box(7.1, -9, 7.1, 8.9, 9, 8.9, box -> box.all("steel").drawnAt(0, 9, 0));
		model.box(6.8, -7, 6.8, 9.2, -1.5, 9.2, box -> box.all("glove_leather").drawnAt(0, 9, 0));
		for (double y : new double[] {-10, -1.5, 5.5}) {
			model.box(6.5, y, 6.5, 9.5, y + 1.2, 9.5, box -> box.all("brass").drawnAt(0, 9, 0));
		}
		// The cradle.
		model.box(5.5, 8, 6, 10.5, 9.25, 10, "brass");
		model.box(5.5, 15.75, 6, 10.5, 17, 10, box -> box.all("brass").drawnAt(0, -4, 0));
		for (double z : new double[] {6, 9.25}) {
			model.box(7.4, 9.25, z, 8.6, 15.75, z + 0.75, "brass");
		}
		for (int side = 0; side < 2; side++) {
			boolean right = side == 1;
			head(model, right, 0.5, 4.75, 9, 16, 4.5, 11.5, "stellar_plate");
			head(model, right, 0.25, 1.75, 8.5, 16.5, 4, 12, "steel");
			head(model, right, 3.75, 5.75, 8.75, 16.25, 4.25, 11.75, "brass");
			head(model, right, 2.2, 3.2, 9.8, 15.2, 4.3, 11.7, "core_winding");
			model.box(right ? 15.7 : 0, 10.5, 6, right ? 16 : 0.3, 14.5, 10, box -> box.all("star_glow").tinted().glowing(14));
		}
		// The star itself, in the colour of the real one.
		model.box(6, 10.5, 6, 10, 14.5, 10, box -> box.all("star_glow").tinted().glowing(15));
		model.box(5.6, 11.2, 6.7, 10.4, 13.8, 9.3, box -> box.all("star_glow").tinted().glowing(15));
		model.box(6.7, 11.2, 5.6, 9.3, 13.8, 10.4, box -> box.all("star_glow").tinted().glowing(15));
		model.display("firstperson_righthand", new double[] {8, -28, 10}, new double[] {1.2, 2.6, -0.5}, 0.34);
		model.display("firstperson_lefthand", new double[] {8, 28, -10}, new double[] {1.2, 2.6, -0.5}, 0.34);
		model.display("thirdperson_righthand", new double[] {0, -90, 40}, new double[] {0, 9, 2.5}, 0.8);
		model.display("thirdperson_lefthand", new double[] {0, 90, -40}, new double[] {0, 9, 2.5}, 0.8);
		return model;
	}

	private static void head(BoxModel model, boolean right, double from, double to, double y1, double y2, double z1, double z2, String texture) {
		model.box(right ? 16 - to : from, y1, z1, right ? 16 - from : to, y2, z2, texture);
	}
}
