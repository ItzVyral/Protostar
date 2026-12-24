package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.cable.CableBlock;
import fr.vyral.protostar.cable.Flow;
import fr.vyral.protostar.client.render.StarTintSource;
import fr.vyral.protostar.gate.GateClawBlock;
import fr.vyral.protostar.gate.GateCoreBlock;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.pipe.FluidPipeBlock;
import fr.vyral.protostar.pipe.PipeContent;
import fr.vyral.protostar.plasma.ChamberGlassBlock;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailSide;
import fr.vyral.protostar.dome.DomeSocketBlock;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.water.SlickFireBlock;
import fr.vyral.protostar.star.PylonHeadBlock;
import fr.vyral.protostar.star.StarAnchorBlock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.client.color.item.Constant;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.client.renderer.block.dispatch.multipart.Condition;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.properties.select.DisplayContext;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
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

		generators.createTrivialCube(ModBlocks.ASH);
		// Turned at random: seen by the thousand, they must not look like a carpet. The ash is not: the wind made its waves.
		generators.createRotatedMirroredVariantBlock(ModBlocks.PALE_STONE);
		generators.createTrivialCube(ModBlocks.TORN_ROCK);
		generators.createRotatedVariantBlock(ModBlocks.BLACK_GLASS);
		generators.createTrivialCube(ModBlocks.GLOWING_VEIN);
		machine(generators, ModBlocks.FIREBOX_GENERATOR, MachineModels::fireboxGenerator);
		machine(generators, ModBlocks.ROLLER_MILL, MachineModels::rollerMill);
		machine(generators, ModBlocks.COIL_FURNACE, MachineModels::coilFurnace);
		BankModels.battery(generators, ModBlocks.BATTERY);
		BankModels.tank(generators, ModBlocks.FLUID_TANK);
		machine(generators, ModBlocks.HOSE_PUMP, MachineModels::hosePump);
		machine(generators, ModBlocks.ELECTROLYZER, MachineModels::electrolyzer);
		machine(generators, ModBlocks.CENTRIFUGE, MachineModels::centrifuge);
		machine(generators, ModBlocks.OUTFALL, MachineModels::outfall);
		generators.createParticleOnlyBlock(ModBlocks.CONTAMINATED_WATER);
		lakeFire(generators);
		cable(generators);
		pipe(generators);
		rail(generators);
		sorter(generators);
		chamber(generators);
		star(generators);
	}

	/** Two drawings turned four ways: no two flames next to each other look the same. */
	private static void lakeFire(BlockModelGenerators generators) {
		Block fire = ModBlocks.LAKE_FIRE;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(fire).with(PropertyDispatch.initial(SlickFireBlock.AGE).generate(age -> {
			List<Variant> variants = new ArrayList<>();
			for (boolean second : new boolean[] {false, true}) {
				Identifier model = ModelLocationUtils.getModelLocation(fire, "_" + age + (second ? "_b" : "_a"));
				generators.modelOutput.accept(model, MachineModels.lakeFire(age, second));
				Variant variant = BlockModelGenerators.plainModel(model);
				variants.addAll(List.of(variant, variant.with(BlockModelGenerators.Y_ROT_90), variant.with(BlockModelGenerators.Y_ROT_180), variant.with(BlockModelGenerators.Y_ROT_270)));
			}
			return BlockModelGenerators.variants(variants.toArray(Variant[]::new));
		})));
	}

	private static void star(BlockModelGenerators generators) {
		simplePart(generators, ModBlocks.PYLON_MAST, StarModels.mast());
		Block head = ModBlocks.PYLON_HEAD;
		MultiVariant lit = part(generators, head, "lit", StarModels.head(false, true));
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(head).with(PropertyDispatch.initial(PylonHeadBlock.PRIMED, PylonHeadBlock.LIT)
				.generate((primed, shining) -> shining ? lit : part(generators, head, primed ? "primed" : "empty", StarModels.head(primed, false)))));
		generators.registerSimpleItemModel(head, ModelLocationUtils.getModelLocation(head, "_primed"));
		Block anchor = ModBlocks.STAR_ANCHOR;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(anchor).with(PropertyDispatch.initial(StarAnchorBlock.BURNING, MachineBlock.SIGNAL)
				.generate((burning, signal) -> part(generators, anchor, (burning ? "burning_" : "") + signal.getSerializedName(), StarModels.anchor(burning, signal)))));
		generators.registerSimpleItemModel(anchor, ModelLocationUtils.getModelLocation(anchor, "_on"));
		machine(generators, ModBlocks.STAR_LENS, StarModels::lens);
		machine(generators, ModBlocks.STAR_FORGE, StellarModels::forge);
		machine(generators, ModBlocks.DOME_CORE, DomeModels::console);
		Block socket = ModBlocks.DOME_SOCKET;
		Map<String, MultiVariant> sockets = new HashMap<>();
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(socket).with(PropertyDispatch.initial(DomeSocketBlock.RIB, DomeSocketBlock.CANNON, DomeSocketBlock.LIT)
				.generate((rib, cannon, shining) -> sockets.computeIfAbsent((rib ? cannon ? "armed" : "rib" : "empty") + (shining ? "_lit" : ""), name -> part(generators, socket, name, DomeModels.socket(rib, rib && cannon, shining))))));
		generators.registerSimpleItemModel(socket, ModelLocationUtils.getModelLocation(socket, "_empty"));
		generators.createParticleOnlyBlock(ModBlocks.WALKWAY, ModBlocks.MACHINE_CASING);
		Identifier slag = ModelLocationUtils.getModelLocation(ModBlocks.SINGULAR_SLAG);
		generators.modelOutput.accept(slag, DomeModels.slag());
		generators.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(ModBlocks.SINGULAR_SLAG, BlockModelGenerators.plainVariant(slag)));
		Block core = ModBlocks.GATE_CORE;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(core).with(PropertyDispatch.initial(GateCoreBlock.OPEN)
				.generate(open -> part(generators, core, open ? "open" : "closed", StarModels.gateCore(open)))));
		generators.registerSimpleItemModel(core, ModelLocationUtils.getModelLocation(core, "_open"));
		Block claw = ModBlocks.GATE_CLAW;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(claw).with(PropertyDispatch.initial(GateClawBlock.OPEN)
				.generate(open -> part(generators, claw, open ? "open" : "closed", StarModels.gateClaw(open)))).with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING));
		generators.registerSimpleItemModel(claw, ModelLocationUtils.getModelLocation(claw, "_open"));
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

	/** Turns a model drawn towards the north. */
	private static VariantMutator towards(Direction side) {
		return switch (side) {
			case NORTH -> BlockModelGenerators.NOP;
			case EAST -> BlockModelGenerators.Y_ROT_90;
			case SOUTH -> BlockModelGenerators.Y_ROT_180;
			case WEST -> BlockModelGenerators.Y_ROT_270;
			case UP -> BlockModelGenerators.X_ROT_270;
			case DOWN -> BlockModelGenerators.X_ROT_90;
		};
	}

	private static MultiVariant part(BlockModelGenerators generators, Block block, String name, BoxModel shape) {
		Identifier model = ModelLocationUtils.getModelLocation(block, "_" + name);
		generators.modelOutput.accept(model, shape);
		return BlockModelGenerators.plainVariant(model);
	}

	private static void ports(MultiPartGenerator parts, BlockModelGenerators generators, Block block, double reach) {
		MultiVariant deliver = part(generators, block, "deliver", MagnetModels.railPort(true, reach));
		MultiVariant take = part(generators, block, "take", MagnetModels.railPort(false, reach));
		for (Direction side : Direction.values()) {
			parts.with(BlockModelGenerators.condition(RailBlock.SIDES.get(side), RailSide.DELIVER), deliver.with(towards(side)));
			parts.with(BlockModelGenerators.condition(RailBlock.SIDES.get(side), RailSide.TAKE), take.with(towards(side)));
		}
	}

	private static void rail(BlockModelGenerators generators) {
		Block block = ModBlocks.MAGNETIC_RAIL;
		MultiPartGenerator parts = MultiPartGenerator.multiPart(block);
		MultiVariant straight = part(generators, block, "straight", MagnetModels.railStraight());
		MultiVariant arm = part(generators, block, "arm", MagnetModels.railArm());
		MultiVariant pad = part(generators, block, "pad", MagnetModels.railPad());
		for (Direction side : new Direction[] {Direction.NORTH, Direction.EAST, Direction.UP}) {
			parts.with(MagnetModels.straight(side), straight.with(towards(side)));
		}
		parts.with(MagnetModels.node(), part(generators, block, "node", MagnetModels.railNode()));
		for (Direction side : Direction.values()) {
			parts.with(MagnetModels.connected(side), arm.with(towards(side)));
			parts.with(MagnetModels.closedSideOfNode(side), pad.with(towards(side)));
		}
		ports(parts, generators, block, 1.9);
		generators.blockStateOutput.accept(parts);
		part(generators, block, "item", MagnetModels.railItem());
		generators.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block, "_item"));
	}

	private static void sorter(BlockModelGenerators generators) {
		Block block = ModBlocks.RESONANCE_SORTER;
		MultiPartGenerator parts = MultiPartGenerator.multiPart(block);
		parts.with(part(generators, block, "cube", MagnetModels.sorter(false)));
		MultiVariant arm = part(generators, block, "arm", MagnetModels.railArm());
		for (Direction side : Direction.values()) {
			parts.with(MagnetModels.connected(side), arm.with(towards(side)));
		}
		// In front of the thick edges of the cube.
		ports(parts, generators, block, 1.15);
		generators.blockStateOutput.accept(parts);
		part(generators, block, "item", MagnetModels.sorter(true));
		generators.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block, "_item"));
	}

	private static void chamber(BlockModelGenerators generators) {
		chamberCore(generators);
		chamberPort(generators);
		chamberGlass(generators);
		simplePart(generators, ModBlocks.CONFINEMENT_COIL, PlasmaModels.coil());
		simplePart(generators, ModBlocks.RADIATOR, PlasmaModels.radiator());
		simplePart(generators, ModBlocks.WATER_JACKET, PlasmaModels.jacket());
		simplePart(generators, ModBlocks.THERMOPILE, PlasmaModels.thermopile());
	}

	private static void simplePart(BlockModelGenerators generators, Block block, BoxModel shape) {
		Identifier model = ModelLocationUtils.getModelLocation(block);
		generators.modelOutput.accept(model, shape);
		generators.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(block, BlockModelGenerators.plainVariant(model)));
		generators.registerSimpleItemModel(block, model);
	}

	private static void chamberCore(BlockModelGenerators generators) {
		Block block = ModBlocks.PLASMA_CORE;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(block, part(generators, block, "column", PlasmaModels.core(false))).with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING));
		part(generators, block, "item", PlasmaModels.core(true));
		generators.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block, "_item"));
	}

	private static void chamberPort(BlockModelGenerators generators) {
		Block block = ModBlocks.CHAMBER_PORT;
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(block)
				.with(PropertyDispatch.initial(ChamberPortBlock.SIGNAL).generate(signal -> part(generators, block, signal.getSerializedName(), PlasmaModels.port(signal))))
				.with(PropertyDispatch.modify(ChamberPortBlock.FACING).generate(ModModelProvider::towards)));
		generators.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block, "_on"));
	}

	/** Rims only where the window ends: each piece says which sides must be free of glass. */
	private static void chamberGlass(BlockModelGenerators generators) {
		Block block = ModBlocks.CHAMBER_GLASS;
		MultiPartGenerator parts = MultiPartGenerator.multiPart(block);
		for (Direction side : Direction.values()) {
			parts.with(free(List.of(side)), part(generators, block, side.getSerializedName(), PlasmaModels.glassPane(side)));
		}
		for (List<Direction> sides : PlasmaModels.rims()) {
			parts.with(free(sides), part(generators, block, "rim_" + names(sides), PlasmaModels.glassRim(sides.get(0), sides.get(1))));
		}
		for (List<Direction> sides : PlasmaModels.corners()) {
			parts.with(free(sides), part(generators, block, "corner_" + names(sides), PlasmaModels.glassCorner(sides.get(0), sides.get(1), sides.get(2))));
		}
		parts.with(new ConditionBuilder().term(ChamberGlassBlock.FLOOR, true).build(), part(generators, block, "floor", PlasmaModels.glassFloor()));
		generators.blockStateOutput.accept(parts);
		part(generators, block, "item", PlasmaModels.glassItem());
		generators.registerSimpleItemModel(block, ModelLocationUtils.getModelLocation(block, "_item"));
	}

	private static String names(List<Direction> sides) {
		return sides.stream().map(Direction::getSerializedName).collect(Collectors.joining("_"));
	}

	private static Condition free(List<Direction> sides) {
		ConditionBuilder condition = new ConditionBuilder();
		sides.forEach(side -> condition.term(PipeBlock.PROPERTY_BY_DIRECTION.get(side), false));
		return condition.build();
	}

	/** Drawn flat in the inventory, where a small 3D model would be hard to read, and in relief in the hand. */
	private static void inRelief(ItemModelGenerators generators, Item item, BoxModel shape) {
		Identifier relief = ModelLocationUtils.getModelLocation(item, "_in_hand");
		generators.modelOutput.accept(relief, shape);
		ItemModel.Unbaked flat = ItemModelUtils.plainModel(generators.createFlatItemModel(item, ModelTemplates.FLAT_ITEM));
		generators.itemModelOutput.accept(item, ItemModelUtils.select(new DisplayContext(), ItemModelUtils.plainModel(relief),
				ItemModelUtils.when(List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED, ItemDisplayContext.ON_SHELF), flat)));
	}

	/** The same, with the light in the colour of its star. */
	private static void hammer(ItemModelGenerators generators) {
		Item item = ModItems.ORBITAL_HAMMER;
		Identifier relief = ModelLocationUtils.getModelLocation(item, "_in_hand");
		generators.modelOutput.accept(relief, StellarModels.hammer());
		Identifier flat = generators.generateLayeredItem(item, TextureMapping.getItemTexture(item), TextureMapping.getItemTexture(item, "_glow"));
		generators.itemModelOutput.accept(item, ItemModelUtils.select(new DisplayContext(), ItemModelUtils.tintedModel(relief, StarTintSource.INSTANCE),
				ItemModelUtils.when(List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED, ItemDisplayContext.ON_SHELF), ItemModelUtils.tintedModel(flat, new Constant(-1), StarTintSource.INSTANCE))));
	}

	@Override
	public void generateItemModels(ItemModelGenerators generators) {
		generators.generateFlatItem(ModItems.STAR_CHART, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.TUNING_WRENCH, ModelTemplates.FLAT_HANDHELD_ITEM);
		generators.generateFlatItem(ModItems.JETPACK, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.DOME_RIB, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.DOME_CANNON, ModelTemplates.FLAT_HANDHELD_ITEM);
		generators.generateFlatItem(ModItems.HELM, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.COPPER_COIL, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.CONTAMINATED_WATER_BUCKET, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.MAGNET, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.LINK_TABLET, ModelTemplates.FLAT_ITEM);
		inRelief(generators, ModItems.GRAVITY_GLOVE, MagnetModels.glove());
		inRelief(generators, ModItems.PLASMA_LANCE, PlasmaModels.lance());
		generators.generateFlatItem(ModItems.EMPTY_AMPOULE, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.PLASMA_AMPOULE, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.IRON_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.COPPER_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.GOLD_DUST, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.STAR_AMPOULE, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.STAR_STEEL, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.EXOTIC_MATTER, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.QUASAR_SHARD, ModelTemplates.FLAT_ITEM);
		generators.generateFlatItem(ModItems.SPACE_THREAD, ModelTemplates.FLAT_ITEM);
		for (Item part : ModItems.SUIT_MODULES.values()) {
			generators.generateFlatItem(part, ModelTemplates.FLAT_ITEM);
		}
		for (Item seed : ModItems.SEEDS.values()) {
			generators.generateFlatItem(seed, ModelTemplates.FLAT_ITEM);
		}
		for (Item piece : List.of(ModItems.STELLAR_HELMET, ModItems.STELLAR_CHESTPLATE, ModItems.STELLAR_LEGGINGS, ModItems.STELLAR_BOOTS)) {
			generators.generateItemWithTintedOverlay(piece, "_glow", StarTintSource.INSTANCE);
		}
		hammer(generators);
		for (Item module : ModItems.MODULES.values()) {
			generators.generateFlatItem(module, ModelTemplates.FLAT_ITEM);
		}
	}
}
