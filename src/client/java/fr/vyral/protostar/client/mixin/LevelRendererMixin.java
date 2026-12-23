package fr.vyral.protostar.client.mixin;

import fr.vyral.protostar.client.lens.LensPass;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The only change to the game itself, on the clients only. A black hole bends the picture behind it, so it must be drawn
 * once that picture is whole: after the water, the clouds and the improved transparency. No event of Fabric comes that
 * late. When this does not apply, the hole takes its simplified look, see {@link LensPass#ready()}.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "executeOutline", at = @At("HEAD"))
	private void protostar$bendTheLight(CallbackInfo info) {
		LensPass.draw();
	}
}
