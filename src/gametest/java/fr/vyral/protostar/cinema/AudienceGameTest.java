package fr.vyral.protostar.cinema;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

/** Whoever watches a cinematic is sheltered, never longer than the server decided, and nobody is taken out of a fight for it. */
public class AudienceGameTest {
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5)));
		player.resetFallDistance();
		// Nobody can hurt a player who has not said that they see the world.
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		return player;
	}

	private static boolean hurts(ServerPlayer player) {
		ServerLevel level = player.level();
		player.setInvulnerableTime(0);
		float before = player.getHealth();
		player.hurtServer(level, level.damageSources().magic(), 1);
		boolean hurt = player.getHealth() < before;
		player.setHealth(player.getMaxHealth());
		return hurt;
	}

	@GameTest(maxTicks = 80)
	public void nothingHurtsWhoeverWatchesAndOneSecondMore(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.assertTrue(hurts(player), "without a film, everything hurts");
		Audience.seat(player, "test", 1_000);
		helper.assertTrue(!hurts(player), "nothing should hurt during the film");
		helper.assertTrue(!Audience.atPeace(player), "one film at a time");
		helper.runAfterDelay(5, () -> {
			Audience.leave(player, true);
			helper.assertTrue(!hurts(player), "one more second to look around");
			helper.assertTrue(Audience.hasSeen(player, "test"), "the film was seen");
		});
		helper.runAfterDelay(5 + Audience.GRACE - 3, () -> {
			// Asking twice does not help.
			Audience.leave(player, true);
			helper.assertTrue(!hurts(player), "the second is not over yet");
		});
		helper.runAfterDelay(5 + Audience.GRACE + 2, () -> {
			helper.assertTrue(hurts(player), "the shelter should have closed");
			player.discard();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void aPlayerWhoNeverSaysItIsOverIsNotShelteredForEver(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Audience.seat(player, "test", 10);
		helper.runAfterDelay(8 + Audience.GRACE, () -> helper.assertTrue(!hurts(player), "the film and its second are not over"));
		helper.runAfterDelay(12 + Audience.GRACE, () -> {
			helper.assertTrue(hurts(player), "the shelter must close by itself");
			helper.assertTrue(!Audience.hasSeen(player, "test"), "nobody said that the film was seen");
			player.discard();
			helper.succeed();
		});
	}

	@GameTest
	public void nobodyIsTakenOutOfAFight(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.assertTrue(Audience.atPeace(player), "a quiet player may watch");
		player.setRemainingFireTicks(60);
		helper.assertTrue(!Audience.atPeace(player), "not while burning");
		player.clearFire();
		LivingEntity zombie = helper.spawn(EntityTypes.ZOMBIE, 2, 1, 2);
		player.setLastHurtByMob(zombie);
		helper.assertTrue(!Audience.atPeace(player), "not while a monster hits");
		player.setLastHurtByMob(null);
		player.fallDistance = 9;
		helper.assertTrue(!Audience.atPeace(player), "not in the middle of a fall");
		zombie.discard();
		player.discard();
		helper.succeed();
	}
}
