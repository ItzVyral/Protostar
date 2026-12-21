package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.cable.CableBlock;
import fr.vyral.protostar.cable.Flow;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.pipe.FluidPipeBlock;
import fr.vyral.protostar.pipe.PipeContent;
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
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.properties.EnumProperty;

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
		machine(generators, ModBlocks.FLUID_TANK, MachineModels::fluidTank);
		machine(generators, ModBlocks.HOSE_PUMP, MachineModels::hosePump);
		machine(generators, ModBlocks.ELECTROLYZER, MachineModels::electrolyzer);
		machine(generators, ModBlocks.CENTRIFUGE, MachineModels::centrifuge);
		cable(generators);
		pipe(generators);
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
			arms(parts, CableBlock.FLOW, flow, north, south);
		}
		generators.blockStateOutput.accept(parts);
		Identifier item = ModelLocationUtils.getModelLocation(ModBlocks.ENERGY_CABLE, "_item");
		generators.modelOutput.accept(item, MachineModels.cableItem());
		generators.registerSimpleItemModel(ModBlocks.ENERGY_CABLE, item);
	}

	private static void pipe(BlockModelGenerators generators) {
		MultiPartGenerator parts = MultiPartGenerator.multiPart(ModBlocks.FLUID_PIPE);
		for (PipeContent content : PipeContent.values()) {
			Identifier core = ModelLocationUtils.getModelLocation(ModBlocks.FLUID_PIPE, "_core_" + content.getSerializedName());
			generators.modelOutput.accept(core, MachineModels.pipeCore(content));
			parts.with(BlockModelGenerators.condition(FluidPipeBlock.CONTENT, content), BlockModelGenerators.plainVariant(core));
			Identifier north = ModelLocationUtils.getModelLocation(ModBlocks.FLUID_PIPE, "_north_" + content.getSerializedName());
			Identifier south = ModelLocationUtils.getModelLocation(ModBlocks.FLUID_PIPE, "_south_" + content.getSerializedName());
			generators.modelOutput.accept(north, MachineModels.pipeArm(content, false));
			generators.modelOutput.accept(south, MachineModels.pipeArm(content, true));
			arms(parts, FluidPipeBlock.CONTENT, content, north, south);
		}
		generators.blockStateOutput.accept(parts);
		Identifier item = ModelLocationUtils.getModelLocation(ModBlocks.FLUID_PIPE, "_item");
		generators.modelOutput.accept(item, MachineModels.pipeItem());
		generators.registerSimpleItemModel(ModBlocks.FLUID_PIPE, item);
	}

	/** Each axis turns both halves the same way, so that what flows crosses the block in one direction. */
	private static <T extends Enum<T> & StringRepresentable> void arms(MultiPartGenerator parts, EnumProperty<T> look, T value, Identifier north, Identifier south) {
		arm(parts, look, value, Direction.NORTH, north, BlockModelGenerators.NOP);
		arm(parts, look, value, Direction.SOUTH, south, BlockModelGenerators.NOP);
		arm(parts, look, value, Direction.EAST, north, BlockModelGenerators.Y_ROT_90);
		arm(parts, look, value, Direction.WEST, south, BlockModelGenerators.Y_ROT_90);
		arm(parts, look, value, Direction.UP, north, BlockModelGenerators.X_ROT_270);
		arm(parts, look, value, Direction.DOWN, south, BlockModelGenerators.X_ROT_270);
	}

	private static <T extends Enum<T> & StringRepresentable> void arm(MultiPartGenerator parts, EnumProperty<T> look, T value, Direction side, Identifier model, VariantMutator turn) {
		MultiVariant variant = BlockModelGenerators.plainVariant(model).with(turn);
		parts.with(BlockModelGenerators.condition(look, value).term(PipeBlock.PROPERTY_BY_DIRECTION.get(side), true), variant);
	}

	@Override
	public void generateItemModels(ItemModelGenerators generators) {
		generators.generateFlatItem(ModItems.STAR_CHART, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.TUNING_WRENCH, ModelTemplates.FLAT_HANDHELD_ITEM);
		generators.generateFlatItem(ModItems.JETPACK, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.COPPER_COIL, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.IRON_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.COPPER_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.GOLD_DUST, ModelTemplates.FLAT_ITEM);
		for (Item module : ModItems.MODULES.values()) {
			generators.generateFlatItem(module, ModelTemplates.FLAT_ITEM);
		}
	}
}
