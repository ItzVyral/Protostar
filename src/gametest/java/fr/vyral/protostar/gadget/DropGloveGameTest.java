package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarDropEntity;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** A drop of a star at the end of the glove: it is held without burning its captor, and splashes on whoever it hits. */
public class DropGloveGameTest {
	@GameTest(maxTicks = 80)
	public void aThrownDropSplashes(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos feet = helper.absolutePos(new BlockPos(1, 2, 3));
		player.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, -90, 0);
		player.setYHeadRot(-90);
		player.setNoGravity(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, GravityGloveItem.charged());
		StarDropEntity drop = StarDropEntity.launch(helper.getLevel(), player.getEyePosition().add(3, -0.25, 0), Vec3.ZERO);
		drop.setNoGravity(true);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, new BlockPos(7, 2, 3));
		zombie.setNoGravity(true);
		float health = zombie.getHealth();
		helper.assertFalse(drop.wasHandled(), "nobody has touched it yet");
		player.startUsingItem(InteractionHand.MAIN_HAND);
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == drop, "the glove holds the drop");
			helper.assertTrue(drop.wasHandled(), "its star may have it back now");
			helper.assertValueEqual(20F, player.getHealth(), "health of the one who holds it");
			GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.THROW, 0));
		});
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(drop.isRemoved(), "it splashed");
			helper.assertTrue(zombie.getHealth() <= health - 5 && zombie.isOnFire(), "the zombie burns, left " + zombie.getHealth());
			helper.assertValueEqual(0, player.getInventory().countItem(ModItems.STAR_AMPOULE), "nothing was bottled");
			GravityGlove.end(player);
			helper.getLevel().getServer().getPlayerList().remove(player);
			zombie.discard();
			helper.succeed();
		});
	}
}
