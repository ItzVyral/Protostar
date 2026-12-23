package fr.vyral.protostar.test.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The server of the tests forgets the dimensions of the data files on purpose. A real one, or a real world, does not: without them there is no Aphélie to test. */
@Mixin(GameTestServer.class)
abstract class GameTestWorldsMixin {
	@WrapOperation(method = "lambda$create$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
	private static WorldDimensions.Complete withDataFiles(WorldDimensions preset, Registry<LevelStem> none, Operation<WorldDimensions.Complete> original, @Local(argsOnly = true) WorldLoader.DataLoadContext context) {
		return original.call(preset, context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
	}
}
