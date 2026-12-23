package fr.vyral.protostar.mixin;

import fr.vyral.protostar.water.Sparks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A water full of hydrogen catches fire when something explodes, strikes or hisses next to it. The game tells the level of all of
 * these, but no event of Fabric passes it on. Only listens, and changes nothing. Without it, the other flames still work.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "gameEvent(Lnet/minecraft/core/Holder;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V", at = @At("HEAD"))
	private void protostar$hear(Holder<GameEvent> event, Vec3 position, GameEvent.Context context, CallbackInfo info) {
		Sparks.heard((ServerLevel) (Object) this, event, position);
	}

	@Inject(method = "levelEvent(Lnet/minecraft/world/entity/Entity;ILnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"))
	private void protostar$hiss(@Nullable Entity source, int type, BlockPos pos, int data, CallbackInfo info) {
		if (type == LevelEvent.LAVA_FIZZ) {
			Sparks.lavaHissed((ServerLevel) (Object) this, pos);
		}
	}
}
