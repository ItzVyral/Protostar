package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.machine.BankBlock;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.Signal;
import java.util.function.Consumer;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * Tanks and batteries that join: their frame is cut into small pieces, and each one is only there when the sides that it runs along are
 * free. Every piece is drawn towards the north and the east, then turned. Alone, a block looks exactly as it always did.
 */
final class BankModels {
	/** From the border of a drawing to its quiet part. */
	private static final double PLAIN = 3.5;
	/** How far the shine of a glass goes from its corner, in points of the drawing. */
	private static final double SHINE = 4;
	private static final Direction[] TURNS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private static final VariantMutator[] ROTATIONS = {BlockModelGenerators.NOP, BlockModelGenerators.Y_ROT_90, BlockModelGenerators.Y_ROT_180, BlockModelGenerators.Y_ROT_270};

	private final BlockModelGenerators generators;
	private final BankBlock block;
	private final String[] textures;
	private final MultiPartGenerator parts;

	private BankModels(BlockModelGenerators generators, BankBlock block, String... textures) {
		this.generators = generators;
		this.block = block;
		this.textures = textures;
		this.parts = MultiPartGenerator.multiPart(block);
	}

	/** Which sides must be free for a piece to be there, and which ones must be joined. North and east stand for the two sides of a corner. */
	private record When(String free, String joined) {
		private void read(ConditionBuilder condition, int turn) {
			read(condition, free, false, turn);
			read(condition, joined, true, turn);
		}

		private static void read(ConditionBuilder condition, String sides, boolean wanted, int turn) {
			for (char side : sides.toCharArray()) {
				Direction direction = switch (side) {
					case 'u' -> Direction.UP;
					case 'd' -> Direction.DOWN;
					case 'n' -> TURNS[turn];
					case 'e' -> TURNS[(turn + 1) % 4];
					default -> TURNS[(turn + 3) % 4];
				};
				condition.term(BankBlock.JOINED.get(direction), wanted);
			}
		}
	}

	private Identifier model(String name, Consumer<BoxModel> drawing) {
		BoxModel model = MachineModels.start(textures);
		drawing.accept(model);
		Identifier id = ModelLocationUtils.getModelLocation(block, "_" + name);
		generators.modelOutput.accept(id, model);
		return id;
	}

	/** The same piece on the four sides. */
	private void around(String name, When when, Consumer<BoxModel> drawing) {
		Identifier model = model(name, drawing);
		for (int turn = 0; turn < 4; turn++) {
			ConditionBuilder condition = new ConditionBuilder();
			when.read(condition, turn);
			parts.with(condition.build(), BlockModelGenerators.plainVariant(model).with(ROTATIONS[turn]));
		}
	}

	private void once(String name, When when, Consumer<BoxModel> drawing) {
		ConditionBuilder condition = new ConditionBuilder();
		when.read(condition, 0);
		parts.with(condition.build(), BlockModelGenerators.plainVariant(model(name, drawing)));
	}

	/** On the front only, where nobody is. */
	private void lamps(double z) {
		for (Signal signal : Signal.values()) {
			Identifier model = model("lamp_" + signal.getSerializedName(), drawing -> MachineModels.lamp(drawing, 7, z < 1 ? 0.7 : 0.6, z, signal));
			for (int turn = 0; turn < 4; turn++) {
				ConditionBuilder condition = new ConditionBuilder().term(MachineBlock.FACING, TURNS[turn]).term(MachineBlock.SIGNAL, signal).term(BankBlock.JOINED.get(TURNS[turn]), false).term(BankBlock.JOINED.get(Direction.DOWN), false);
				parts.with(condition.build(), BlockModelGenerators.plainVariant(model).with(ROTATIONS[turn]));
			}
		}
	}

	/** A floor or a ceiling, as wide as the sides let it be. */
	private void plate(String name, char side, double inset, double y1, double y2, String texture) {
		String free = String.valueOf(side);
		once(name, new When(free, ""), model -> model.box(inset, y1, inset, 16 - inset, y2, 16 - inset, texture));
		around(name + "_side", new When(free, "n"), model -> model.box(inset, y1, 0, 16 - inset, y2, inset, box -> box.all(texture).drawnAt(0, 0, PLAIN)));
		around(name + "_corner", new When(free, "ne"), model -> model.box(16 - inset, y1, 0, 16, y2, inset, box -> box.all(texture).drawnAt(-PLAIN, 0, PLAIN)));
	}

	/** The drawing of a window: where it lies on the texture, and on the block. Its border is one point wide. */
	private record Window(double inset, double low, double high, double z, double u1, double v1, double u2, double v2, boolean marked, String texture) {
		private double wide() {
			return (16 - 2 * inset) / (u2 - u1);
		}

		private double tall() {
			return (high - low) / (v2 - v1);
		}
	}

	/** The glass of each free side. Its border only runs where the whole group ends, its shine is in one corner of the whole pane, its marks along one edge. */
	private void glass(Window window) {
		double east = 16 - window.inset - window.wide();
		double west = window.inset + window.wide();
		double top = window.high - window.tall();
		double bottom = window.low + window.tall();
		double left = window.u1 + 1;
		double right = window.u2 - 1;
		double up = window.v1 + 1;
		double down = window.v2 - 1;
		sheet("shine", new When("nue", ""), window, east - SHINE * window.wide(), top - (SHINE + 1) * window.tall(), east, top, left, up, left + SHINE, up + SHINE + 1);
		if (window.marked) {
			sheet("marks", new When("nw", ""), window, west, bottom, west + window.wide(), top, right - 1, up, right, down);
		}
		for (boolean high : new boolean[] {true, false}) {
			String side = high ? "u" : "d";
			double y1 = high ? top : window.low;
			double y2 = high ? window.high : bottom;
			double v1 = high ? window.v1 : down;
			double v2 = high ? up : window.v2;
			sheet("line_" + side, new When("n" + side, ""), window, west, y1, east, y2, left, v1, right, v2);
			sheet("line_" + side + "_east", new When("n" + side, "e"), window, east, y1, 16, y2, left, v1, left + 1, v2);
			sheet("line_" + side + "_west", new When("n" + side, "w"), window, 0, y1, west, y2, right - 1, v1, right, v2);
			sheet("line_" + side + "e", new When("n" + side + "e", ""), window, east, y1, 16 - window.inset, y2, window.u1, v1, left, v2);
			sheet("line_" + side + "w", new When("n" + side + "w", ""), window, window.inset, y1, west, y2, right, v1, window.u2, v2);
		}
		for (boolean first : new boolean[] {true, false}) {
			String side = first ? "e" : "w";
			double x1 = first ? east : window.inset;
			double x2 = first ? 16 - window.inset : west;
			double u1 = first ? window.u1 : right;
			double u2 = first ? left : window.u2;
			sheet("line_" + side, new When("n" + side, ""), window, x1, bottom, x2, top, u1, up, u2, down);
			sheet("line_" + side + "_up", new When("n" + side, "u"), window, x1, top, x2, 16, u1, up, u2, up + 1);
			sheet("line_" + side + "_down", new When("n" + side, "d"), window, x1, 0, x2, bottom, u1, down - 1, u2, down);
		}
	}

	private void sheet(String name, When when, Window window, double x1, double y1, double x2, double y2, double u1, double v1, double u2, double v2) {
		around(name, when, model -> model.box(x1, y1, window.z, x2, y2, window.z, box -> box.face(Direction.NORTH, window.texture, u1, v1, u2, v2).face(Direction.SOUTH, window.texture, u2, v1, u1, v2)));
	}

	static void tank(BlockModelGenerators generators, BankBlock block) {
		BankModels bank = new BankModels(generators, block, "tank_glass");
		for (boolean high : new boolean[] {false, true}) {
			String side = high ? "u" : "d";
			String name = high ? "top" : "bottom";
			Direction edge = high ? Direction.UP : Direction.DOWN;
			bank.around(name + "_bracket", new When(side + "ne", ""), model -> model.box(13, high ? 13 : 0, 0, 16, high ? 16 : 3, 3, "shell"));
			bank.around(name + "_beam", new When(side + "n", ""), model -> MachineModels.beam(model, new double[] {16, 16, 16}, Direction.Axis.X, edge, Direction.NORTH, 3, 13));
			bank.around(name + "_beam_east", new When(side + "n", "e"), model -> MachineModels.beam(model, new double[] {16, 16, 16}, Direction.Axis.X, edge, Direction.NORTH, 13, 16));
			bank.around(name + "_beam_west", new When(side + "n", "w"), model -> MachineModels.beam(model, new double[] {16, 16, 16}, Direction.Axis.X, edge, Direction.NORTH, 0, 3));
			bank.plate(name, side.charAt(0), 1.5, high ? 13.5 : 0.5, high ? 15 : 2.5, "shell");
		}
		bank.around("post", new When("ne", ""), model -> model.box(13.9, 3, 0.6, 15.4, 13, 2.1, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.around("post_up", new When("ne", "u"), model -> model.box(13.9, 13, 0.6, 15.4, 16, 2.1, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.around("post_down", new When("ne", "d"), model -> model.box(13.9, 0, 0.6, 15.4, 3, 2.1, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.glass(new Window(1.2, 2.5, 13.5, 1.2, 2, 2, 14, 14, true, "tank_glass"));
		bank.lamps(0.5);
		generators.blockStateOutput.accept(bank.parts);
		item(generators, block, MachineModels.fluidTank(Signal.ON, true));
	}

	static void battery(BlockModelGenerators generators, BankBlock block) {
		BankModels bank = new BankModels(generators, block, "battery_glass");
		for (boolean high : new boolean[] {false, true}) {
			String side = high ? "u" : "d";
			String name = high ? "top" : "bottom";
			double y = high ? 13 : 0;
			bank.around(name + "_bracket", new When(side + "ne", ""), model -> model.box(11, y, 2, 14, y + 3, 5, box -> box.all("shell").drawnAt(2, 0, -2)));
			bank.plate(name, side.charAt(0), 2.5, high ? 13 : 0.5, high ? 15.5 : 3, "steel");
		}
		bank.once("knob", new When("u", ""), model -> model.box(6, 15.5, 6, 10, 16, 10, "brass"));
		bank.around("post", new When("ne", ""), model -> model.box(12, 3, 2.5, 13.5, 13, 4, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.around("post_up", new When("ne", "u"), model -> model.box(12, 13, 2.5, 13.5, 16, 4, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.around("post_down", new When("ne", "d"), model -> model.box(12, 0, 2.5, 13.5, 3, 4, box -> box.all("steel").without(Direction.UP, Direction.DOWN)));
		bank.glass(new Window(4, 3, 13, 4, 4, 3, 12, 13, false, "battery_glass"));
		// Where the cables plug in: on every free side but the front.
		Identifier plug = bank.model("plug", model -> model.box(6, 6, 0, 10, 10, 4, "steel"));
		for (int turn = 0; turn < 4; turn++) {
			ConditionBuilder condition = new ConditionBuilder().term(BankBlock.JOINED.get(TURNS[turn]), false).negatedTerm(MachineBlock.FACING, TURNS[turn]);
			bank.parts.with(condition.build(), BlockModelGenerators.plainVariant(plug).with(ROTATIONS[turn]));
		}
		bank.lamps(2.5);
		generators.blockStateOutput.accept(bank.parts);
		item(generators, block, MachineModels.battery(Signal.ON, true));
	}

	private static void item(BlockModelGenerators generators, BankBlock block, BoxModel model) {
		Identifier item = ModelLocationUtils.getModelLocation(block, "_item");
		generators.modelOutput.accept(item, model);
		generators.registerSimpleItemModel(block, item);
	}
}
