package fr.vyral.protostar.client.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import fr.vyral.protostar.client.dome.DomeRenderer;
import fr.vyral.protostar.client.lens.LensPass;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On the clients only. A black hole bends the picture behind it, so it must be drawn
 * once that picture is whole: after the water, the clouds and the improved transparency. No event of Fabric comes that
 * late. When this does not apply, the hole takes its simplified look, see {@link LensPass#ready()}.
 *
 * <p>A dome is a hundred thousand corners that never change: they stay in the memory of the graphics card, and must be drawn among
 * the solid blocks, before the first thing that is see-through. The events of Fabric only take what is written again for each picture.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "executeOutline", at = @At("HEAD"))
	private void protostar$bendTheLight(CallbackInfo info) {
		LensPass.draw();
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void protostar$raiseTheDome(ChunkSectionsToRender chunks, ChunkSectionsToRender.ImprovedFogTextures fog, FeatureRenderDispatcher.PreparedFrame features, RenderPass pass, boolean water, CallbackInfo info) {
		DomeRenderer.draw(pass);
	}
}
