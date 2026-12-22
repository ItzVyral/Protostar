package fr.vyral.protostar.client.datagen;

import fr.vyral.protostar.client.render.StarTintSource;
import fr.vyral.protostar.star.StarFoods;
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.minecraft.core.RegistrySetBuilder;

public final class ProtostarDataGenerator implements DataGeneratorEntrypoint {
	@Override
	public void onInitializeDataGenerator(FabricDataGenerator generator) {
		StarTintSource.register();
		FabricDataGenerator.Pack pack = generator.createPack();
		pack.addProvider(ModModelProvider::new);
		pack.addProvider(ModBlockLootProvider::new);
		pack.addProvider(ModGiftProvider::new);
		pack.addProvider(ModBlockTagProvider::new);
		pack.addProvider(ModItemTagProvider::new);
		pack.addProvider(ModRecipeProvider::new);
		pack.addProvider(ModAdvancementProvider::new);
		pack.addProvider(ModObservatoryProvider::new);
		pack.addProvider(ModStarFoodProvider::new);
	}

	@Override
	public void buildRegistry(RegistrySetBuilder registries) {
		registries.add(StarFoods.REGISTRY, ModStarFoodProvider::bootstrap);
	}
}
