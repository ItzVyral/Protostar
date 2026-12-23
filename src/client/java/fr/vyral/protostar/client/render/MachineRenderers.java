package fr.vyral.protostar.client.render;

import fr.vyral.protostar.client.rail.SorterRenderer;
import fr.vyral.protostar.client.lens.GateRenderer;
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
		BlockEntityRenderers.register(registry, ModBlockEntities.BATTERY, BankRenderers.Battery::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.FLUID_TANK, BankRenderers.Tank::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.HOSE_PUMP, PressureRenderers.Pump::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.ELECTROLYZER, PressureRenderers.Electrolyzer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.CENTRIFUGE, PressureRenderers.Centrifuge::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.OUTFALL, PressureRenderers.Outfall::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.RESONANCE_SORTER, SorterRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.PLASMA_CORE, PlasmaChamberRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.STAR_LENS, StarLensRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.STAR_FORGE, StarForgeRenderer::new);
		BlockEntityRenderers.register(registry, ModBlockEntities.GATE_CORE, GateRenderer::new);
	}
}
