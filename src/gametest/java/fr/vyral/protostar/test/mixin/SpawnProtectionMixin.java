package fr.vyral.protostar.test.mixin;

import fr.vyral.protostar.test.TestProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only dedicated servers protect their spawn. The server of the tests is not one, so the tests bring their own zones. */
@Mixin(MinecraftServer.class)
abstract class SpawnProtectionMixin {
	@Inject(method = "isUnderSpawnProtection", at = @At("HEAD"), cancellable = true)
	private void protostar$protect(ServerLevel level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> result) {
		if (TestProtection.forbids(pos, player.getUUID())) {
			result.setReturnValue(true);
		}
	}
}
