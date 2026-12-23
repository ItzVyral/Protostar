package fr.vyral.protostar.client.mixin;

import fr.vyral.protostar.registry.ModFluids;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * For the eye, clean and spoiled water are one and the same lake: no wall between them, no step at the edge. The game compares
 * fluids one by one, and nothing lets a mod answer. When this does not apply, a thin edge is seen around the film, and no more.
 */
@Mixin(FluidRenderer.class)
abstract class FluidRendererMixin {
	private static boolean protostar$isPair(Fluid one, Fluid other) {
		return one == ModFluids.CONTAMINATED_WATER ? other == Fluids.WATER : one == Fluids.WATER && other == ModFluids.CONTAMINATED_WATER;
	}

	@Inject(method = "isNeighborSameFluid", at = @At("HEAD"), cancellable = true)
	private static void protostar$noWall(FluidState fluid, FluidState neighbour, CallbackInfoReturnable<Boolean> result) {
		if (protostar$isPair(fluid.getType(), neighbour.getType())) {
			result.setReturnValue(true);
		}
	}

	@Inject(method = "getHeight(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/material/Fluid;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)F", at = @At("HEAD"), cancellable = true)
	private void protostar$noStep(BlockAndTintGetter level, Fluid fluid, BlockPos pos, BlockState state, FluidState found, CallbackInfoReturnable<Float> result) {
		if (protostar$isPair(fluid, found.getType())) {
			Fluid above = level.getBlockState(pos.above()).getFluidState().getType();
			result.setReturnValue(above == fluid || protostar$isPair(fluid, above) ? 1 : found.getOwnHeight());
		}
	}
}
