package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.registry.ModBlocks;
import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

final class ModModelProvider extends FabricModelProvider {
	ModModelProvider(FabricPackOutput output) {
		super(output);
	}

	@Override
	public void generateBlockStateModels(BlockModelGenerators generators) {
		Identifier casing = ModelLocationUtils.getModelLocation(ModBlocks.MACHINE_CASING);
		generators.modelOutput.accept(casing, casing(casing));
		generators.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(ModBlocks.MACHINE_CASING, BlockModelGenerators.plainVariant(casing)));
	}

	@Override
	public void generateItemModels(ItemModelGenerators generators) {
	}

	/**
	 * Brass brackets flush with the block, steel beams half a pixel behind, enamel panel one more pixel behind.
	 * Recessed beams would leave a slit between two casings: a thin dark seal behind each beam closes it.
	 */
	private static BoxModel casing(Identifier texture) {
		double panel = 1.5;
		BoxModel model = new BoxModel().texture("particle", texture).texture("shell", texture);
		model.box(panel, panel, panel, 16 - panel, 16 - panel, 16 - panel, "shell");
		for (Direction.Axis along : Direction.Axis.values()) {
			Direction.Axis u = Direction.Axis.values()[(along.ordinal() + 1) % 3];
			Direction.Axis v = Direction.Axis.values()[(along.ordinal() + 2) % 3];
			for (Direction.AxisDirection uSide : Direction.AxisDirection.values()) {
				for (Direction.AxisDirection vSide : Direction.AxisDirection.values()) {
					beam(model, along, Direction.get(uSide, u), Direction.get(vSide, v));
				}
			}
		}
		for (int corner = 0; corner < 8; corner++) {
			double x = (corner & 1) == 0 ? 0 : 13;
			double y = (corner & 2) == 0 ? 0 : 13;
			double z = (corner & 4) == 0 ? 0 : 13;
			model.box(x, y, z, x + 3, y + 3, z + 3, "shell");
		}
		return model;
	}

	/** The beam running along an axis, on the edge shared by the two given sides, with its two seals. */
	private static void beam(BoxModel model, Direction.Axis along, Direction first, Direction second) {
		double[] from = new double[3];
		double[] to = new double[3];
		span(from, to, along, 3, 13);
		depth(from, to, first, 0.5, 3);
		depth(from, to, second, 0.5, 3);
		model.box(from, to, box -> box.all("shell")
				.without(Direction.get(Direction.AxisDirection.NEGATIVE, along), Direction.get(Direction.AxisDirection.POSITIVE, along)));
		seal(model, along, first, second);
		seal(model, along, second, first);
	}

	/** Fills the half pixel between the beam and the block edge on one side, two pixels behind the other side. */
	private static void seal(BoxModel model, Direction.Axis along, Direction edge, Direction facing) {
		double[] from = new double[3];
		double[] to = new double[3];
		span(from, to, along, 3, 13);
		depth(from, to, edge, 0, 0.5);
		depth(from, to, facing, 2, 2);
		model.box(from, to, box -> box.face(facing, "shell", 4, 12, 12, 13));
	}

	private static void span(double[] from, double[] to, Direction.Axis axis, double start, double end) {
		from[axis.ordinal()] = start;
		to[axis.ordinal()] = end;
	}

	/** Places a box between two depths, measured inwards from the given side of the block. */
	private static void depth(double[] from, double[] to, Direction side, double near, double far) {
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		span(from, to, side.getAxis(), positive ? 16 - far : near, positive ? 16 - near : far);
	}
}
