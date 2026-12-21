package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModItems;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.SimpleFabricLootTableSubProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

final class ModGiftProvider extends SimpleFabricLootTableSubProvider {
	static final ResourceKey<LootTable> STAR_CHART = ResourceKey.create(Registries.LOOT_TABLE, Protostar.id("gifts/star_chart"));

	ModGiftProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries, LootContextParamSets.ADVANCEMENT_REWARD);
	}

	@Override
	public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
		output.accept(STAR_CHART, LootTable.lootTable().withPool(LootPool.lootPool().add(LootItem.lootTableItem(ModItems.STAR_CHART))));
	}

	@Override
	public void run() {
	}
}
