package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailSide;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.renderer.block.dispatch.multipart.CombinedCondition;
import net.minecraft.client.renderer.block.dispatch.multipart.Condition;
import net.minecraft.core.Direction;

/**
 * The shapes of the Magnetism tier. A rail is open on all sides: four thin rods, and one electromagnet per block
 * that the items fly through. Everything is drawn towards the north, and turned by the block state.
 */
final class MagnetModels {
	/** Half the opening left to the items, between the rods. */
	private static final double INSIDE = 3.75;
	private static final double ROD = 1.25;

	private MagnetModels() {
	}

	private static BoxModel start() {
		return MachineModels.start().texture("rod", MachineModels.block("rail_rod")).texture("coil", MachineModels.block("magnet_coil")).texture("light", MachineModels.block("magnet_light"));
	}

	/** Four rods along the z axis. */
	private static void rods(BoxModel model, double z1, double z2) {
		for (int corner = 0; corner < 4; corner++) {
			double x = (corner & 1) == 0 ? 8 - INSIDE - ROD : 8 + INSIDE;
			double y = (corner & 2) == 0 ? 8 - INSIDE - ROD : 8 + INSIDE;
			model.box(x, y, z1, x + ROD, y + ROD, z2, box -> {
				box.all("rod").face(Direction.UP, "rod", z1, 0, z2, ROD, 90).face(Direction.DOWN, "rod", z1, 3 - ROD, z2, 3, 90);
				if (z1 > 0) {
					box.without(Direction.NORTH);
				}
				if (z2 < 16) {
					box.without(Direction.SOUTH);
				}
			});
		}
	}

	/** A square electromagnet around the z axis, with four lights turned towards what flies through. */
	private static void hoop(BoxModel model, double z1, double z2) {
		double out = 2.25;
		double in = 3.75;
		model.box(out, 16 - in, z1, 16 - out, 16 - out, z2, "coil");
		model.box(out, out, z1, 16 - out, in, z2, "coil");
		model.box(out, in, z1, in, 16 - in, z2, box -> box.all("coil").without(Direction.UP, Direction.DOWN));
		model.box(16 - in, in, z1, 16 - out, 16 - in, z2, box -> box.all("coil").without(Direction.UP, Direction.DOWN));
		double middle = (z1 + z2) / 2;
		railLight(model, 6, 16 - in - 0.4, middle - 0.75, 10, 16 - in, middle + 0.75);
		railLight(model, 6, in, middle - 0.75, 10, in + 0.4, middle + 0.75);
		railLight(model, in, 6, middle - 0.75, in + 0.4, 10, middle + 0.75);
		railLight(model, 16 - in - 0.4, 6, middle - 0.75, 16 - in, 10, middle + 0.75);
		// A thread of light also runs outside, so that a line of rails reads from afar.
		railLight(model, 7, 16 - out, middle - 0.75, 9, 16 - out + 0.3, middle + 0.75);
		railLight(model, 7, out - 0.3, middle - 0.75, 9, out, middle + 0.75);
		railLight(model, out - 0.3, 7, middle - 0.75, out, 9, middle + 0.75);
		railLight(model, 16 - out, 7, middle - 0.75, 16 - out + 0.3, 9, middle + 0.75);
	}

	private static void light(BoxModel model, double x1, double y1, double z1, double x2, double y2, double z2) {
		model.box(x1, y1, z1, x2, y2, z2, box -> box.all("light").glowing(15));
	}

	/** Half asleep, so that the flash of what flies by stands out in the dark. */
	private static void railLight(BoxModel model, double x1, double y1, double z1, double x2, double y2, double z2) {
		model.box(x1, y1, z1, x2, y2, z2, box -> box.all("light").glowing(6));
	}

	// ---- Rails

	static BoxModel railStraight() {
		BoxModel model = start();
		rods(model, 3, 13);
		hoop(model, 6.6, 9.4);
		return model;
	}

	static BoxModel railArm() {
		BoxModel model = start();
		rods(model, 0, 3);
		return model;
	}

	/** Corners and crossings: an open cube, whose closed sides each get a {@link #railPad}. */
	static BoxModel railNode() {
		BoxModel model = start();
		double low = 2.75;
		double thick = 1.75;
		cube(model, low, thick, "rod");
		return model;
	}

	/** The twelve edges of a cube, with a block of steel at each corner. */
	private static void cube(BoxModel model, double low, double thick, String edge) {
		double high = 16 - low;
		double[] starts = {low, high - thick};
		for (double a : starts) {
			for (double b : starts) {
				model.box(low + thick, a, b, high - thick, a + thick, b + thick, box -> box.all(edge).without(Direction.WEST, Direction.EAST));
				model.box(a, low + thick, b, a + thick, high - thick, b + thick, box -> box.all(edge).without(Direction.UP, Direction.DOWN));
				model.box(a, b, low + thick, a + thick, b + thick, high - thick, box -> box.all(edge).without(Direction.NORTH, Direction.SOUTH));
				for (double c : starts) {
					model.box(a - 0.25, b - 0.25, c - 0.25, a + thick + 0.25, b + thick + 0.25, c + thick + 0.25, box -> box.all("steel").drawnAt(-a, 13.5 - b, -c));
				}
			}
		}
	}

	/** On the closed sides of a corner: a small magnet that bends the way of the items. */
	static BoxModel railPad() {
		BoxModel model = start();
		model.box(4.5, 7.25, 3.25, 11.5, 8.75, 4.25, "rod");
		model.box(7.25, 4.5, 3.25, 8.75, 11.5, 4.25, "rod");
		model.box(5.75, 5.75, 2.75, 10.25, 10.25, 4.5, box -> box.all("coil").drawnAt(0, 0, 0));
		railLight(model, 6.75, 6.75, 2.5, 9.25, 9.25, 4.75);
		return model;
	}

	/**
	 * The collar against a chest or a machine. Its arrows show which way the items go.
	 *
	 * @param reach how far from the side of the block the arrows lie: they must stay in front of the frame around them
	 */
	static BoxModel railPort(boolean delivers, double reach) {
		BoxModel model = start().texture("port", MachineModels.block("rail_port")).texture("arrow", MachineModels.block(delivers ? "rail_arrow_in" : "rail_arrow_out"));
		double depth = 4.5;
		model.box(2, 11.5, 0, 14, 14, depth, "port");
		model.box(2, 2, 0, 14, 4.5, depth, "port");
		model.box(2, 4.5, 0, 4.5, 11.5, depth, box -> box.all("port").without(Direction.UP, Direction.DOWN));
		model.box(11.5, 4.5, 0, 14, 11.5, depth, box -> box.all("port").without(Direction.UP, Direction.DOWN));
		// The arrow lies on the four outer sides, its point towards the north, or towards the rail.
		double v1 = delivers ? 1 : 5;
		double v2 = delivers ? 5 : 1;
		model.box(4, reach, 0.25, 12, 16 - reach, 4.25, box -> box.face(Direction.UP, "arrow", 3, v1, 11, v2).face(Direction.DOWN, "arrow", 3, v1, 11, v2, 180).glowing(12));
		model.box(reach, 4, 0.25, 16 - reach, 12, 4.25, box -> box.face(Direction.WEST, "arrow", 3, v1, 11, v2, 270).face(Direction.EAST, "arrow", 3, v1, 11, v2, 90).glowing(12));
		return model;
	}

	static BoxModel railItem() {
		BoxModel model = start();
		rods(model, 0, 16);
		hoop(model, 1.5, 5);
		hoop(model, 11, 14.5);
		// Thin rods: larger than other blocks in the inventory, to stay readable.
		model.display("gui", new double[] {30, 225, 0}, new double[] {0, 0, 0}, 0.78);
		return model;
	}

	// ---- Sorter

	/** A heavy cube around the rings that the renderer turns. */
	static BoxModel sorter(boolean item) {
		BoxModel model = start().texture("crystal", MachineModels.block("resonance_crystal"));
		cube(model, 1.25, 2.25, "coil");
		for (int corner = 0; corner < 8; corner++) {
			double x = (corner & 1) == 0 ? 0.5 : 13;
			double y = (corner & 2) == 0 ? 0.5 : 13;
			double z = (corner & 4) == 0 ? 0.5 : 13;
			model.box(x, y, z, x + 2.5, y + 2.5, z + 2.5, box -> box.all("brass").drawnAt(-x, 13.5 - y, -z));
		}
		if (item) {
			ring(model, 3.6, 7.4, 8.6);
			shards(model);
		}
		return model;
	}

	private static void ring(BoxModel model, double low, double z1, double z2) {
		double high = 16 - low;
		model.box(low, high - 1.2, z1, high, high, z2, "light");
		model.box(low, low, z1, high, low + 1.2, z2, "light");
		model.box(low, low + 1.2, z1, low + 1.2, high - 1.2, z2, "light");
		model.box(high - 1.2, low + 1.2, z1, high, high - 1.2, z2, "light");
	}

	private static void shards(BoxModel model) {
		model.box(6.5, 5.5, 6.5, 9.5, 10.5, 9.5, "crystal");
		model.box(7.25, 4.25, 7.25, 8.75, 11.75, 8.75, "crystal");
	}

	// ---- Glove

	/**
	 * A gauntlet pointing north: a cuff, a plate on the back of the hand, and three magnetic fingers around a light.
	 * Seen from the wrist by its owner.
	 */
	static BoxModel glove() {
		BoxModel model = start().ambientOcclusion(false).texture("leather", MachineModels.block("glove_leather")).texture("plate", MachineModels.block("glove_plate"));
		// Cuff, with two brass rings.
		model.box(5, 5, 10, 11, 11, 15.6, "leather");
		model.box(4.6, 4.6, 14.4, 11.4, 11.4, 15.8, "brass");
		model.box(5.6, 5.6, 15.8, 10.4, 10.4, 15.9, box -> box.face(Direction.SOUTH, "seal"));
		model.box(4.6, 4.6, 9.6, 11.4, 11.4, 10.6, "brass");
		// Hand, and the enamel plate that covers it.
		model.box(4.5, 5.5, 4, 11.5, 10, 9.6, "leather");
		model.box(4.2, 9.6, 4.4, 11.8, 11, 9.6, "plate");
		model.box(6.75, 11, 5.4, 9.25, 11.8, 8, "coil");
		light(model, 7.25, 11.2, 4.9, 8.75, 12.1, 8.5);
		// Fingers: two above, one below, with bright tips.
		for (double x : new double[] {4.4, 9.6}) {
			model.box(x, 8.6, 0.6, x + 2, 10.4, 4.4, "plate");
			light(model, x + 0.25, 8.4, -0.2, x + 1.75, 10, 0.8);
		}
		model.box(7, 5, 0.6, 9, 6.8, 4.4, "plate");
		light(model, 7.25, 5.4, -0.2, 8.75, 7, 0.8);
		// The heart of the palm.
		light(model, 6.75, 7.1, 3.2, 9.25, 9, 4.1);
		model.box(3.6, 6.4, 5, 4.6, 8.4, 8.6, "coil");
		model.box(11.4, 6.4, 5, 12.4, 8.4, 8.6, "coil");
		model.display("firstperson_righthand", new double[] {12, 13, 0}, new double[] {2.6, 1.8, -2.6}, 0.68);
		model.display("firstperson_lefthand", new double[] {12, -13, 0}, new double[] {2.6, 1.8, -2.6}, 0.68);
		// Worn over the forearm like a sleeve, and shorter than in first person: the fingers end just past the hand.
		for (String hand : new String[] {"thirdperson_righthand", "thirdperson_lefthand"}) {
			model.display(hand, new double[] {0, 0, 0}, new double[] {0, -2.1, 1.8}, new double[] {0.9, 0.9, 0.6});
		}
		return model;
	}

	// ---- When to show each part

	static Condition connected(Direction side) {
		return new ConditionBuilder().negatedTerm(RailBlock.SIDES.get(side), RailSide.NONE).build();
	}

	/** Two opposite sides and nothing else: the items fly straight through. */
	static Condition straight(Direction side) {
		ConditionBuilder condition = new ConditionBuilder();
		for (Direction each : Direction.values()) {
			if (each.getAxis() == side.getAxis()) {
				condition.negatedTerm(RailBlock.SIDES.get(each), RailSide.NONE);
			} else {
				condition.term(RailBlock.SIDES.get(each), RailSide.NONE);
			}
		}
		return condition.build();
	}

	/** Anything that is not straight: an end, a corner, a crossing, or a rail alone. */
	static Condition node() {
		List<Condition> cases = new ArrayList<>();
		ConditionBuilder alone = new ConditionBuilder();
		for (Direction side : Direction.values()) {
			alone.term(RailBlock.SIDES.get(side), RailSide.NONE);
			cases.add(new ConditionBuilder().negatedTerm(RailBlock.SIDES.get(side), RailSide.NONE).term(RailBlock.SIDES.get(side.getOpposite()), RailSide.NONE).build());
			for (Direction other : Direction.values()) {
				if (side.getAxis().ordinal() < other.getAxis().ordinal()) {
					cases.add(new ConditionBuilder().negatedTerm(RailBlock.SIDES.get(side), RailSide.NONE).negatedTerm(RailBlock.SIDES.get(other), RailSide.NONE).build());
				}
			}
		}
		cases.add(alone.build());
		return new CombinedCondition(CombinedCondition.Operation.OR, cases);
	}

	static Condition closedSideOfNode(Direction side) {
		return new CombinedCondition(CombinedCondition.Operation.AND, List.of(new ConditionBuilder().term(RailBlock.SIDES.get(side), RailSide.NONE).build(), node()));
	}
}
