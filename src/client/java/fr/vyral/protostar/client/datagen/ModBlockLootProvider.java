package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.dome.DomeSocketBlock;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.PylonHeadBlock;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootSubProvider;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import team.reborn.energy.api.EnergyStorage;

final class ModBlockLootProvider extends FabricBlockLootSubProvider {
	ModBlockLootProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	public void generate() {
		dropSelf(ModBlocks.MACHINE_CASING);
		dropSelf(ModBlocks.ASH);
		dropSelf(ModBlocks.PALE_STONE);
		dropSelf(ModBlocks.TORN_ROCK);
		dropSelf(ModBlocks.BLACK_GLASS);
		dropSelf(ModBlocks.GLOWING_VEIN);
		dropSelf(ModBlocks.ENERGY_CABLE);
		dropSelf(ModBlocks.FLUID_PIPE);
		dropSelf(ModBlocks.MAGNETIC_RAIL);
		dropSelf(ModBlocks.RESONANCE_SORTER);
		for (Block part : List.of(ModBlocks.CHAMBER_PORT, ModBlocks.CONFINEMENT_COIL, ModBlocks.CHAMBER_GLASS, ModBlocks.RADIATOR, ModBlocks.WATER_JACKET, ModBlocks.THERMOPILE, ModBlocks.PYLON_MAST, ModBlocks.GATE_CLAW)) {
			dropSelf(part);
		}
		for (Block machine : List.of(ModBlocks.FIREBOX_GENERATOR, ModBlocks.ROLLER_MILL, ModBlocks.COIL_FURNACE, ModBlocks.BATTERY,
				ModBlocks.FLUID_TANK, ModBlocks.HOSE_PUMP, ModBlocks.ELECTROLYZER, ModBlocks.CENTRIFUGE, ModBlocks.OUTFALL, ModBlocks.PLASMA_CORE, ModBlocks.STAR_ANCHOR, ModBlocks.STAR_LENS, ModBlocks.STAR_FORGE, ModBlocks.GATE_CORE, ModBlocks.DOME_CORE)) {
			add(machine, dropWithContent(machine));
		}
		add(ModBlocks.DOME_SOCKET, LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(ModBlocks.DOME_SOCKET))).withPool(held(ModItems.DOME_RIB, DomeSocketBlock.RIB)).withPool(held(ModItems.DOME_CANNON, DomeSocketBlock.CANNON)));
		add(ModBlocks.PYLON_HEAD, createSingleItemTable(ModBlocks.PYLON_HEAD).withPool(LootPool.lootPool().add(LootItem.lootTableItem(ModItems.PLASMA_AMPOULE))
				.when(MatchBlock.blockMatches(blocks, ModBlocks.PYLON_HEAD, StatePropertiesPredicate.Builder.properties().hasProperty(PylonHeadBlock.PRIMED, true)))));
	}

	/** A socket gives back what it holds. */
	private LootPool.Builder held(net.minecraft.world.item.Item item, net.minecraft.world.level.block.state.properties.BooleanProperty holding) {
		return LootPool.lootPool().add(LootItem.lootTableItem(item)).when(MatchBlock.blockMatches(blocks, ModBlocks.DOME_SOCKET, StatePropertiesPredicate.Builder.properties().hasProperty(holding, true)));
	}

	/** Without the usual explosion condition: a creeper must not destroy the content of a machine. */
	private static LootTable.Builder dropWithContent(Block machine) {
		return LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(machine)
				.apply(CopyComponentsFunction.copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY)
						.include(DataComponents.CUSTOM_NAME)
						.include(DataComponents.CONTAINER)
						.include(ModComponents.MACHINE_MEMORY)
						.include(ModComponents.GATE)
						.include(EnergyStorage.ENERGY_COMPONENT))));
	}
}
