package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.cable.CableBlock;
import fr.vyral.protostar.dome.DomeCoreBlock;
import fr.vyral.protostar.dome.DomeCoreItem;
import fr.vyral.protostar.dome.DomeSocketBlock;
import fr.vyral.protostar.dome.WalkwayBlock;
import fr.vyral.protostar.item.MachineBlockItem;
import fr.vyral.protostar.gate.GateClawBlock;
import fr.vyral.protostar.gate.GateCoreBlock;
import fr.vyral.protostar.gate.GateCoreItem;
import fr.vyral.protostar.machine.BankBlock;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.pipe.FluidPipeBlock;
import fr.vyral.protostar.plasma.ChamberGlassBlock;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.plasma.PlasmaCoreBlock;
import fr.vyral.protostar.plasma.PlasmaCoreItem;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.SorterBlock;
import fr.vyral.protostar.star.PylonHeadBlock;
import fr.vyral.protostar.star.StarAnchorBlock;
import fr.vyral.protostar.star.StarAnchorItem;
import fr.vyral.protostar.star.StarForgeBlock;
import fr.vyral.protostar.star.StarLensBlock;
import fr.vyral.protostar.water.ContaminatedWaterBlock;
import fr.vyral.protostar.water.SlickFireBlock;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ModBlocks {
	public static final Block MACHINE_CASING = register(ModBlockItemIds.MACHINE_CASING, PartBlock::new, metal().requiresCorrectToolForDrops(), BlockItem::new);

	/** The ground of Aphélie: what is left when a world has burnt. */
	public static final Block ASH = register(ModBlockItemIds.ASH, Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.6F).sound(BlockSoundSets.SAND), BlockItem::new);
	public static final Block PALE_STONE = register(ModBlockItemIds.PALE_STONE, Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.8F, 6).sound(BlockSoundSets.CALCITE).requiresCorrectToolForDrops(), BlockItem::new);
	public static final Block TORN_ROCK = register(ModBlockItemIds.TORN_ROCK, Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).strength(2.2F, 6).sound(BlockSoundSets.TUFF).requiresCorrectToolForDrops(), BlockItem::new);
	/** A sea, once. Nobody sees through it. */
	public static final Block BLACK_GLASS = register(ModBlockItemIds.BLACK_GLASS, Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.2F, 4).sound(BlockSoundSets.GLASS).requiresCorrectToolForDrops(), BlockItem::new);
	public static final Block GLOWING_VEIN = register(ModBlockItemIds.GLOWING_VEIN, Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(2.2F, 6).sound(BlockSoundSets.TUFF).lightLevel(state -> 12).requiresCorrectToolForDrops(), BlockItem::new);

	public static final MachineBlock FIREBOX_GENERATOR = machine(ModBlockItemIds.FIREBOX_GENERATOR, MachineKind.FIREBOX_GENERATOR,
			() -> ModBlockEntities.FIREBOX_GENERATOR, 13, Shapes.or(Block.box(0, 0, 0, 16, 12, 16), Block.box(1, 12, 8, 15, 16, 15)));
	public static final MachineBlock ROLLER_MILL = machine(ModBlockItemIds.ROLLER_MILL, MachineKind.ROLLER_MILL,
			() -> ModBlockEntities.ROLLER_MILL, 0, Shapes.or(Block.box(0, 0, 0, 16, 9, 16), Block.box(0, 9, 0, 3, 16, 16), Block.box(13, 9, 0, 16, 16, 16)));
	public static final MachineBlock COIL_FURNACE = machine(ModBlockItemIds.COIL_FURNACE, MachineKind.COIL_FURNACE,
			() -> ModBlockEntities.COIL_FURNACE, 10, Shapes.block());
	public static final BankBlock BATTERY = bank(ModBlockItemIds.BATTERY, MachineKind.BATTERY, () -> ModBlockEntities.BATTERY, 6, 2);

	public static final Block ENERGY_CABLE = register(ModBlockItemIds.ENERGY_CABLE, CableBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.8F, 3).sound(BlockSoundSets.COPPER_GRATE).noOcclusion(), MachineBlockItem::new);

	public static final BankBlock FLUID_TANK = bank(ModBlockItemIds.FLUID_TANK, MachineKind.FLUID_TANK, () -> ModBlockEntities.FLUID_TANK, 0, 1);
	public static final Block FLUID_PIPE = register(ModBlockItemIds.FLUID_PIPE, FluidPipeBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.8F, 3).sound(BlockSoundSets.COPPER_GRATE).noOcclusion(), MachineBlockItem::new);

	public static final MachineBlock HOSE_PUMP = machine(ModBlockItemIds.HOSE_PUMP, MachineKind.HOSE_PUMP, () -> ModBlockEntities.HOSE_PUMP, 0, Shapes.block());
	public static final MachineBlock ELECTROLYZER = machine(ModBlockItemIds.ELECTROLYZER, MachineKind.ELECTROLYZER, () -> ModBlockEntities.ELECTROLYZER, 7,
			Shapes.or(Block.box(0, 0, 0, 16, 13, 16), Block.box(2, 13, 2, 14, 16, 8)));
	public static final MachineBlock CENTRIFUGE = machine(ModBlockItemIds.CENTRIFUGE, MachineKind.CENTRIFUGE, () -> ModBlockEntities.CENTRIFUGE, 0, Shapes.block());

	/** All its sides are open on the water. */
	public static final MachineBlock OUTFALL = machine(ModBlockItemIds.OUTFALL, MachineKind.OUTFALL, () -> ModBlockEntities.OUTFALL, 5, Shapes.block());

	public static final ContaminatedWaterBlock CONTAMINATED_WATER = register("contaminated_water", properties -> new ContaminatedWaterBlock(ModFluids.CONTAMINATED_WATER, properties),
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).replaceable().noCollision().strength(100).pushReaction(PushReaction.POPPED).noLootTable().liquid().noSound());
	/** The flames over a burning lake. */
	public static final SlickFireBlock LAKE_FIRE = register("lake_fire", SlickFireBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PINK).replaceable().noCollision().instabreak().lightLevel(state -> 15 - 3 * state.getValue(SlickFireBlock.AGE)).sound(BlockSoundSets.FIRE).noTerrainParticles().noLootTable().pushReaction(PushReaction.POPPED));

	public static final Block MAGNETIC_RAIL = register(ModBlockItemIds.MAGNETIC_RAIL, properties -> new RailBlock(5, properties), rail(), MachineBlockItem::new);
	public static final Block RESONANCE_SORTER = register(ModBlockItemIds.RESONANCE_SORTER, SorterBlock::new, rail().lightLevel(state -> 5), MachineBlockItem::new);

	// The plasma chamber
	public static final PlasmaCoreBlock PLASMA_CORE = register(ModBlockItemIds.PLASMA_CORE, properties -> new PlasmaCoreBlock(MachineKind.PLASMA_CHAMBER, () -> ModBlockEntities.PLASMA_CORE, Block.box(3.5, 0, 3.5, 12.5, 16, 12.5), properties),
			metal().lightLevel(state -> state.getValue(PlasmaCoreBlock.GLOW) * 5), PlasmaCoreItem::new);
	public static final Block CHAMBER_PORT = register(ModBlockItemIds.CHAMBER_PORT, ChamberPortBlock::new, metal(), MachineBlockItem::new);
	public static final Block CONFINEMENT_COIL = register(ModBlockItemIds.CONFINEMENT_COIL, PartBlock::new, metal(), MachineBlockItem::new);
	public static final Block CHAMBER_GLASS = register(ModBlockItemIds.CHAMBER_GLASS, ChamberGlassBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(1.5F, 6).sound(BlockSoundSets.GLASS).noOcclusion()
					.isValidSpawn((state, level, pos, creature) -> false).isRedstoneConductor((state, level, pos) -> false).isSuffocating((state, level, pos) -> false),
			MachineBlockItem::new);
	public static final Block RADIATOR = register(ModBlockItemIds.RADIATOR, PartBlock::new, metal(), MachineBlockItem::new);
	public static final Block WATER_JACKET = register(ModBlockItemIds.WATER_JACKET, PartBlock::new, metal(), MachineBlockItem::new);
	public static final Block THERMOPILE = register(ModBlockItemIds.THERMOPILE, PartBlock::new, metal(), MachineBlockItem::new);

	// The star
	/** It resists any explosion: what it holds must never be lost with it. */
	public static final StarAnchorBlock STAR_ANCHOR = register(ModBlockItemIds.STAR_ANCHOR, properties -> new StarAnchorBlock(MachineKind.STAR_ANCHOR, () -> ModBlockEntities.STAR_ANCHOR,
			Shapes.or(Block.box(0, 0, 0, 16, 7, 16), Block.box(3, 7, 3, 13, 12, 13)), properties),
			metal().strength(3.5F, 1200).lightLevel(state -> state.getValue(StarAnchorBlock.BURNING) ? 4 : state.getValue(MachineBlock.SIGNAL) == Signal.ON ? 7 : 0), StarAnchorItem::new);
	public static final Block PYLON_MAST = register(ModBlockItemIds.PYLON_MAST, PartBlock::new, metal(), MachineBlockItem::new);
	public static final Block PYLON_HEAD = register(ModBlockItemIds.PYLON_HEAD, PylonHeadBlock::new, metal().lightLevel(PylonHeadBlock::light), MachineBlockItem::new);
	public static final StarLensBlock STAR_LENS = register(ModBlockItemIds.STAR_LENS, properties -> new StarLensBlock(MachineKind.STAR_LENS, () -> ModBlockEntities.STAR_LENS,
			Shapes.or(Block.box(2, 0, 2, 14, 4, 14), Block.box(1, 4, 1, 15, 16, 15)), properties),
			metal().lightLevel(state -> state.getValue(MachineBlock.SIGNAL) == Signal.ON ? 8 : 0), MachineBlockItem::new);

	public static final StarForgeBlock STAR_FORGE = register(ModBlockItemIds.STAR_FORGE, properties -> new StarForgeBlock(MachineKind.STAR_FORGE, () -> ModBlockEntities.STAR_FORGE,
			Shapes.or(Block.box(0, 0, 0, 16, 6, 16), Block.box(4, 6, 4, 12, 9, 12), Block.box(0.5, 6, 0.5, 4.5, 15, 4.5), Block.box(11.5, 6, 0.5, 15.5, 15, 4.5), Block.box(0.5, 6, 11.5, 4.5, 15, 15.5), Block.box(11.5, 6, 11.5, 15.5, 15, 15.5)), properties),
			metal().lightLevel(state -> state.getValue(MachineBlock.SIGNAL) == Signal.ON ? 10 : 0), MachineBlockItem::new);

	// The gates
	/** It resists any explosion, as an anchor does: somebody may be on the other side. */
	public static final GateCoreBlock GATE_CORE = register(ModBlockItemIds.GATE_CORE, properties -> new GateCoreBlock(MachineKind.GATE_CORE, () -> ModBlockEntities.GATE_CORE, Shapes.block(), properties),
			metal().strength(3.5F, 1200).lightLevel(state -> state.getValue(GateCoreBlock.OPEN) ? 11 : 0), GateCoreItem::new);
	public static final Block GATE_CLAW = register(ModBlockItemIds.GATE_CLAW, GateClawBlock::new, metal().lightLevel(state -> state.getValue(GateClawBlock.OPEN) ? 9 : 0), MachineBlockItem::new);

	// The dome
	/** On the anchor: it resists as well as it does. */
	public static final DomeCoreBlock DOME_CORE = register(ModBlockItemIds.DOME_CORE, properties -> new DomeCoreBlock(MachineKind.DOME_CORE, () -> ModBlockEntities.DOME_CORE,
			Shapes.or(Block.box(3, 0, 3, 13, 8, 13), Block.box(1, 8, 1, 15, 14, 15)), properties),
			metal().strength(3.5F, 1200).lightLevel(state -> state.getValue(MachineBlock.SIGNAL) == Signal.ON ? 10 : 3), DomeCoreItem::new);
	public static final DomeSocketBlock DOME_SOCKET = register(ModBlockItemIds.DOME_SOCKET, DomeSocketBlock::new, metal().lightLevel(DomeSocketBlock::light), MachineBlockItem::new);
	/** Laid and taken back by the dome. */
	public static final WalkwayBlock WALKWAY = register("dome_walkway", WalkwayBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(-1, 3_600_000).sound(BlockSoundSets.COPPER_GRATE).noOcclusion().dynamicShape().noLootTable().noTerrainParticles()
					.isValidSpawn((state, level, pos, creature) -> false).isRedstoneConductor((state, level, pos) -> false).isSuffocating((state, level, pos) -> false));

	/** What a hole spits on the cannons. Heavy, hot, and good for nothing: what melts, breaks or carries stone gets rid of it. */
	public static final Block SINGULAR_SLAG = register("singular_slag", Block::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(6, 4).sound(BlockSoundSets.BASALT).noOcclusion().lightLevel(state -> 6).noLootTable());

	private ModBlocks() {
	}

	/** Loads the class, which registers every block above. */
	public static void initialize() {
	}

	private static BlockBehaviour.Properties metal() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(3.5F, 6).sound(BlockSoundSets.COPPER).noOcclusion();
	}

	private static BlockBehaviour.Properties rail() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.8F, 3).sound(BlockSoundSets.COPPER_GRATE).noOcclusion();
	}

	/** Machines drop whatever the tool: they carry energy and items that must never be lost. */
	private static MachineBlock machine(BlockItemId id, MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, int light, VoxelShape shape) {
		return register(id, properties -> new MachineBlock(kind, type, shape, properties), metal().lightLevel(state -> state.getValue(MachineBlock.SIGNAL) == Signal.ON ? light : 0), MachineBlockItem::new);
	}

	private static BankBlock bank(BlockItemId id, MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, int light, double inset) {
		return register(id, properties -> new BankBlock(kind, type, inset, properties), metal().lightLevel(state -> state.getValue(MachineBlock.SIGNAL) == Signal.ON ? light : 0), MachineBlockItem::new);
	}

	/** A block that nobody ever holds. */
	private static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Protostar.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}

	private static <T extends Block> T register(BlockItemId id, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties,
			BiFunction<Block, Item.Properties, Item> itemFactory) {
		T block = Registry.register(BuiltInRegistries.BLOCK, id.block(), factory.apply(properties.setId(id.block())));
		Registry.register(BuiltInRegistries.ITEM, id.item(), itemFactory.apply(block, new Item.Properties().useBlockDescriptionPrefix().setId(id.item())));
		return block;
	}
}
