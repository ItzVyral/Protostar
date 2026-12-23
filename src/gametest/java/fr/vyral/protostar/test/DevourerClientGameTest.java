package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.Devourer;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** A black hole that gets loose in a real landscape, from its alarm to the bowl it leaves, and a player who goes through it. */
@SuppressWarnings("UnstableApiUsage")
public class DevourerClientGameTest implements FabricClientGameTest {
	private static final double MASS = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creator -> creator.setSeed("protostar")).create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 5000");
			server.runCommand("gamemode creative @a");
			context.runOnClient(client -> {
				client.options.renderDistance().set(14);
				client.options.broadcastOptions();
				client.options.fov().set(70);
				client.options.enableVsync().set(false);
				client.options.framerateLimit().set(260);
				client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
				client.gui.hud.toggle();
			});
			fly(server);
			BlockPos anchor = server.computeOnServer(running -> {
				ServerLevel level = running.overworld();
				BlockPos spawn = level.getRespawnData().pos();
				return spawn.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()));
			});
			String wide = (anchor.getX() - 84.5) + " " + (anchor.getY() + 46) + " " + (anchor.getZ() - 60.5) + " -54 20";
			String close = (anchor.getX() - 38.5) + " " + (anchor.getY() + 27) + " " + (anchor.getZ() - 30.5) + " -52 14";
			view(context, server, wide, 160);
			server.runCommand("protostar star " + anchor.getX() + " " + anchor.getY() + " " + anchor.getZ() + " build");
			context.waitTicks(30);
			server.runOnServer(running -> {
				StarAnchorBlockEntity core = (StarAnchorBlockEntity) running.overworld().getBlockEntity(anchor);
				StarState star = core.star() != null ? core.star() : core.bear(running.overworld());
				core.fillUp();
				core.setSqueeze(4);
				star.enter(StarPhase.BURNING);
				star.become(StarStage.BLACK_HOLE);
				star.set(MASS, 30_000, 0);
				star.setAge(400);
			});
			context.waitTicks(60);
			ProtostarClientGameTest.shot(context, "devourer-alarm");
			server.runOnServer(running -> ((StarAnchorBlockEntity) running.overworld().getBlockEntity(anchor)).star().setAge(StarBalance.ALARM_TICKS - 2));
			context.waitFor(client -> ClientStars.at(anchor) != null && ClientStars.at(anchor).view().phase() == StarPhase.DEVOURING, 400);
			int meal = context.computeOnClient(client -> Collapse.devourTicks(fr.vyral.protostar.star.StarFury.of(ClientStars.at(anchor).view())));
			int now = 0;
			StringBuilder pictures = new StringBuilder();
			for (int gulp : new int[] {1, 12, 30, 50}) {
				while (now < gulp * Collapse.GULP + 12) {
					context.waitTicks(20);
					now += 20;
					pictures.append(' ').append(context.computeOnClient(Minecraft::getFps));
				}
				ProtostarClientGameTest.shot(context, String.format("devourer-gulp-%02d-wide", gulp));
				view(context, server, close, 8);
				ProtostarClientGameTest.shot(context, String.format("devourer-gulp-%02d-close", gulp));
				view(context, server, wide, 8);
				now += 16;
				pictures.append(" |");
			}
			long longest = server.computeOnServer(running -> java.util.Arrays.stream(running.getTickTimesNanos()).max().orElse(0));
			Protostar.LOGGER.info("Benchmark: a hole of mass {} eats for {} ticks in 720p, pictures per second:{}. Longest tick of the last five seconds: {} ms", MASS, meal, pictures, longest / 1_000_000);
			// Somebody who waited too long.
			server.runCommand("gamemode survival @a");
			if (!server.computeOnServer(running -> Devourer.isBusy(running.overworld()))) {
				throw new AssertionError("it should still be eating");
			}
			server.runCommand("tp @a " + (anchor.getX() + 0.5) + " " + (anchor.getY() + 20) + " " + (anchor.getZ() + 0.5));
			context.waitFor(client -> client.player.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(anchor)) > 2_000, 200);
			context.waitTicks(60);
			context.runOnClient(client -> client.player.setXRot(-55));
			context.waitTicks(4);
			ProtostarClientGameTest.shot(context, "devourer-other-side");
			float health = server.computeOnServer(running -> running.getPlayerList().getPlayers().getFirst().getHealth());
			if (health < 20) {
				throw new AssertionError("nobody should be hurt by going through, health is " + health);
			}
			server.runCommand("gamemode creative @a");
			fly(server);
			view(context, server, wide, 100);
			context.waitFor(client -> ClientStars.at(anchor) == null || ClientStars.at(anchor).view().phase() == StarPhase.BURST, 600);
			context.waitTicks(Collapse.HOLE_BLAST + 6);
			ProtostarClientGameTest.shot(context, "devourer-flash");
			context.waitTicks(300);
			ProtostarClientGameTest.shot(context, "devourer-crater");
			BlockPos middle = server.computeOnServer(running -> Aphelia.of(running).middle());
			view(context, server, (middle.getX() - 150.5) + " " + (middle.getY() + 75) + " " + (middle.getZ() - 120.5) + " -51 20", 300);
			ProtostarClientGameTest.shot(context, "devourer-aphelia");
			context.runOnClient(client -> client.gui.hud.toggle());
		}
	}

	private static void view(ClientGameTestContext context, TestServerContext server, String place, int wait) {
		server.runCommand("tp @a " + place);
		context.waitTicks(wait);
	}

	private static void fly(TestServerContext server) {
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
		});
	}
}
