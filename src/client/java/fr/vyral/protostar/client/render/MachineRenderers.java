package fr.vyral.protostar.client.render;

import fr.vyral.protostar.registry.ModBlockEntities;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.WritableRegistry;

public final class MachineRenderers {
	private MachineRenderers() {
	}

	@SuppressWarnings("unchecked")
	public static void register() {
		var registry = (WritableRegistry<BlockEntityRendererProvider<?, ?>>) BuiltInClientRegistries.BLOCK_ENTITY_RENDERER;
		BlockEntityRenderers.register(registry, ModBlockEntities.FIREBOX_GENERATOR, FireboxGeneratorRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.ROLLER_MILL, RollerMillRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.COIL_FURNACE, CoilFurnaceRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.BATTERY, BatteryRenderer::new);
	}
}
