package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.cable.CableBlock;
import fr.vyral.protostar.cable.Flow;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.PipeBlock;

final class ModModelProvider extends FabricModelProvider {
	ModModelProvider(FabricPackOutput output) {
		super(output);
	}

	@Override
	public void generateBlockStateModels(BlockModelGenerators generators) {
		Identifier casing = ModelLocationUtils.getModelLocation(ModBlocks.MACHINE_CASING);
		generators.modelOutput.accept(casing, MachineModels.casing());
		generators.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(ModBlocks.MACHINE_CASING, BlockModelGenerators.plainVariant(casing)));

		machine(generators, ModBlocks.FIREBOX_GENERATOR, MachineModels::fireboxGenerator);
		machine(generators, ModBlocks.ROLLER_MILL, MachineModels::rollerMill);
		machine(generators, ModBlocks.COIL_FURNACE, MachineModels::coilFurnace);
		machine(generators, ModBlocks.BATTERY, MachineModels::battery);
		cable(generators);
	}

	private static void machine(BlockModelGenerators generators, MachineBlock block, BiFunction<Signal, Boolean, BoxModel> shape) {
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
				.with(PropertyDispatch.initial(MachineBlock.SIGNAL).generate(signal -> {
					Identifier model = ModelLocationUtils.getModelLocation(block, MachineModels.modelSuffix(signal));
					generators.modelOutput.accept(model, shape.apply(signal, false));
					return BlockModelGenerators.plainVariant(model);
				}))
				.with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING));
		Identifier item = ModelLocationUtils.getModelLocation(block, "_item");
		generators.modelOutput.accept(item, shape.apply(Signal.ON, true));
		generators.registerSimpleItemModel(block, item);
	}

	private static void cable(BlockModelGenerators generators) {
		MultiPartGenerator parts = MultiPartGenerator.multiPart(ModBlocks.ENERGY_CABLE);
		for (Flow flow : Flow.values()) {
			Identifier core = ModelLocationUtils.getModelLocation(ModBlocks.ENERGY_CABLE, "_core_" + flow.getSerializedName());
			Identifier north = ModelLocationUtils.getModelLocation(ModBlocks.ENERGY_CABLE, "_north_" + flow.getSerializedName());
			Identifier south = ModelLocationUtils.getModelLocation(ModBlocks.ENERGY_CABLE, "_south_" + flow.getSerializedName());
			generators.modelOutput.accept(core, MachineModels.cableCore(flow));
			generators.modelOutput.accept(north, MachineModels.cableArm(flow, false));
			generators.modelOutput.accept(south, MachineModels.cableArm(flow, true));
			parts.with(BlockModelGenerators.condition(CableBlock.FLOW, flow), BlockModelGenerators.plainVariant(core));
			// Each axis turns both halves the same way, so that the light crosses the block in one direction.
			arm(parts, flow, Direction.NORTH, north, BlockModelGenerators.NOP);
			arm(parts, flow, Direction.SOUTH, south, BlockModelGenerators.NOP);
			arm(parts, flow, Direction.EAST, north, BlockModelGenerators.Y_ROT_90);
			arm(parts, flow, Direction.WEST, south, BlockModelGenerators.Y_ROT_90);
			arm(parts, flow, Direction.UP, north, BlockModelGenerators.X_ROT_270);
			arm(parts, flow, Direction.DOWN, south, BlockModelGenerators.X_ROT_270);
		}
		generators.blockStateOutput.accept(parts);
		Identifier item = ModelLocationUtils.getModelLocation(ModBlocks.ENERGY_CABLE, "_item");
		generators.modelOutput.accept(item, MachineModels.cableItem());
		generators.registerSimpleItemModel(ModBlocks.ENERGY_CABLE, item);
	}

	private static void arm(MultiPartGenerator parts, Flow flow, Direction side, Identifier model, VariantMutator turn) {
		MultiVariant variant = BlockModelGenerators.plainVariant(model).with(turn);
		parts.with(BlockModelGenerators.condition(CableBlock.FLOW, flow).term(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true), variant);
	}

	@Override
	public void generateItemModels(ItemModelGenerators generators) {
		generators.generateFlatItem(ModItems.STAR_CHART, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.TUNING_WRENCH, ModelTemplates.FLAT_HANDHELD_ITEM);
		generators.generateFlatItem(ModItems.COPPER_COIL, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.IRON_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.COPPER_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.GOLD_DUST, ModelTemplates.FLAT_ITEM);
		for (Item module : ModItems.MODULES.values()) {
			generators.generateFlatItem(module, ModelTemplates.FLAT_ITEM);
		}
	}
}
