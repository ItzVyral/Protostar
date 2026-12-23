package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.registry.ModBlockItemIds;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.tags.BlockTags;

final class ModBlockTagProvider extends FabricTagsProvider.BlockTagsProvider {
	ModBlockTagProvider(FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void addTags(HolderLookup.Provider registries) {
		var pickaxe = builder(BlockTags.MINEABLE_WITH_PICKAXE);
		builder(BlockTags.MINEABLE_WITH_SHOVEL).add(ModBlockItemIds.ASH);
		for (BlockItemId id : ModBlockItemIds.ALL) {
			if (id != ModBlockItemIds.ASH) {
				pickaxe.add(id);
			}
		}
		// The heights of the land only count what is in here: without it, the rain falls through a machine, and nothing knows that there is a floor.
		var solid = builder(BlockTags.BLOCKS_MOTION_NO_LEAVES);
		for (BlockItemId id : ModBlockItemIds.ALL) {
			if (BuiltInRegistries.BLOCK.getValueOrThrow(id.block()).defaultBlockState().isSolid()) {
				solid.add(id);
			}
		}
	}
}
