package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.registry.ModBlockItemIds;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.references.BlockItemId;
import net.minecraft.tags.BlockTags;

final class ModBlockTagProvider extends FabricTagsProvider.BlockTagsProvider {
	ModBlockTagProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider registries) {
		var pickaxe = builder(BlockTags.MINEABLE_WITH_PICKAXE);
		for (BlockItemId id : ModBlockItemIds.ALL) {
			pickaxe.add(id);
		}
	}
}
