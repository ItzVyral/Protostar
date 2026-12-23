package fr.vyral.protostar.registry;

import fr.vyral.protostar.dome.DomeCoreBlockEntity;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.cable.CableBlockEntity;
import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.machine.CentrifugeBlockEntity;
import fr.vyral.protostar.machine.CoilFurnaceBlockEntity;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.HosePumpBlockEntity;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.OutfallBlockEntity;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.pipe.FluidPipeBlockEntity;
import fr.vyral.protostar.plasma.ChamberPortBlockEntity;
import fr.vyral.protostar.rail.RailBlockEntity;
import fr.vyral.protostar.rail.SorterBlockEntity;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import team.reborn.energy.api.EnergyStorage;

public final class ModBlockEntities {
	public static final BlockEntityType<FireboxGeneratorBlockEntity> FIREBOX_GENERATOR = register("firebox_generator", FireboxGeneratorBlockEntity::new, ModBlocks.FIREBOX_GENERATOR);
	public static final BlockEntityType<RollerMillBlockEntity> ROLLER_MILL = register("roller_mill", RollerMillBlockEntity::new, ModBlocks.ROLLER_MILL);
	public static final BlockEntityType<CoilFurnaceBlockEntity> COIL_FURNACE = register("coil_furnace", CoilFurnaceBlockEntity::new, ModBlocks.COIL_FURNACE);
	public static final BlockEntityType<BatteryBlockEntity> BATTERY = register("battery", BatteryBlockEntity::new, ModBlocks.BATTERY);
	public static final BlockEntityType<CableBlockEntity> ENERGY_CABLE = register("energy_cable", CableBlockEntity::new, ModBlocks.ENERGY_CABLE);
	public static final BlockEntityType<FluidTankBlockEntity> FLUID_TANK = register("fluid_tank", FluidTankBlockEntity::new, ModBlocks.FLUID_TANK);
	public static final BlockEntityType<FluidPipeBlockEntity> FLUID_PIPE = register("fluid_pipe", FluidPipeBlockEntity::new, ModBlocks.FLUID_PIPE);
	public static final BlockEntityType<HosePumpBlockEntity> HOSE_PUMP = register("hose_pump", HosePumpBlockEntity::new, ModBlocks.HOSE_PUMP);
	public static final BlockEntityType<ElectrolyzerBlockEntity> ELECTROLYZER = register("electrolyzer", ElectrolyzerBlockEntity::new, ModBlocks.ELECTROLYZER);
	public static final BlockEntityType<CentrifugeBlockEntity> CENTRIFUGE = register("centrifuge", CentrifugeBlockEntity::new, ModBlocks.CENTRIFUGE);
	public static final BlockEntityType<OutfallBlockEntity> OUTFALL = register("outfall", OutfallBlockEntity::new, ModBlocks.OUTFALL);
	public static final BlockEntityType<RailBlockEntity> MAGNETIC_RAIL = register("magnetic_rail", RailBlockEntity::new, ModBlocks.MAGNETIC_RAIL);
	public static final BlockEntityType<SorterBlockEntity> RESONANCE_SORTER = register("resonance_sorter", SorterBlockEntity::new, ModBlocks.RESONANCE_SORTER);
	public static final BlockEntityType<PlasmaChamberBlockEntity> PLASMA_CORE = register("plasma_core", PlasmaChamberBlockEntity::new, ModBlocks.PLASMA_CORE);
	public static final BlockEntityType<ChamberPortBlockEntity> CHAMBER_PORT = register("chamber_port", ChamberPortBlockEntity::new, ModBlocks.CHAMBER_PORT);

	public static final BlockEntityType<StarAnchorBlockEntity> STAR_ANCHOR = register("star_anchor", StarAnchorBlockEntity::new, ModBlocks.STAR_ANCHOR);
	public static final BlockEntityType<StarLensBlockEntity> STAR_LENS = register("star_lens", StarLensBlockEntity::new, ModBlocks.STAR_LENS);
	public static final BlockEntityType<StarForgeBlockEntity> STAR_FORGE = register("star_forge", StarForgeBlockEntity::new, ModBlocks.STAR_FORGE);

	public static final BlockEntityType<GateCoreBlockEntity> GATE_CORE = register("gate_core", GateCoreBlockEntity::new, ModBlocks.GATE_CORE);

	public static final BlockEntityType<DomeCoreBlockEntity> DOME_CORE = register("dome_core", DomeCoreBlockEntity::new, ModBlocks.DOME_CORE);

	public static final List<BlockEntityType<? extends MachineBlockEntity>> MACHINES = List.of(FIREBOX_GENERATOR, ROLLER_MILL, COIL_FURNACE, BATTERY, FLUID_TANK, HOSE_PUMP, ELECTROLYZER, CENTRIFUGE, OUTFALL, STAR_ANCHOR, STAR_LENS, STAR_FORGE, DOME_CORE);

	private ModBlockEntities() {
	}

	public static void initialize() {
		for (BlockEntityType<? extends MachineBlockEntity> type : MACHINES) {
			EnergyStorage.SIDED.registerForBlockEntity(MachineBlockEntity::energyFrom, type);
			FluidStorage.SIDED.registerForBlockEntity(MachineBlockEntity::fluidsFrom, type);
		}
		EnergyStorage.SIDED.registerForBlockEntity((cable, side) -> cable.entrance(), ENERGY_CABLE);
		FluidStorage.SIDED.registerForBlockEntity((pipe, side) -> pipe.entrance(), FLUID_PIPE);
		ItemStorage.SIDED.registerForBlockEntity(RailBlockEntity::entrance, MAGNETIC_RAIL);
		ItemStorage.SIDED.registerForBlockEntity(RailBlockEntity::entrance, RESONANCE_SORTER);
		// Everything enters a chamber through its ports: the core itself only answers to them.
		EnergyStorage.SIDED.registerForBlockEntity(ChamberPortBlockEntity::energyFrom, CHAMBER_PORT);
		FluidStorage.SIDED.registerForBlockEntity(ChamberPortBlockEntity::fluidsFrom, CHAMBER_PORT);
		ItemStorage.SIDED.registerForBlockEntity(ChamberPortBlockEntity::itemsFrom, CHAMBER_PORT);
	}

	private static <T extends BlockEntity> BlockEntityType<T> register(String name, BlockEntityType.BlockEntitySupplier<T> factory, Block block) {
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Protostar.id(name), new BlockEntityType<>(factory, Set.of(block)));
	}
}
