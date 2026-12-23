package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.dome.DomeRenderer;
import fr.vyral.protostar.dome.DomeCoreBlockEntity;
import fr.vyral.protostar.star.StarStage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The look of the dome: from its main walkway beside a cannon, from its console, from the land, closed and open. */
@SuppressWarnings("UnstableApiUsage")
public class DomeClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	/** On the main walkway, a few steps from the northern cannon, as in the picture that the user chose. */
	private static final String TARGET = "-8.6 -27.6 -48.3 -14 7";

	static boolean wanted(String part) {
		String only = System.getProperty("protostar.pictures", "");
		return only.isEmpty() || only.contains(part);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1920, 1080);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 18000");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), -60));
			server.runCommand("protostar star 0 -60 0 build");
			ProtostarClientGameTest.view(context, server, TARGET);
			game.getConnection().waitForChunksRender();
			StarClientGameTest.setting("cinematics", "all");
			context.runOnClient(client -> {
				client.options.fov().set(75);
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			if (wanted("film")) {
				film(context, server);
			}
			server.runCommand("protostar dome 0 -60 0 build");
			context.waitTicks(10);
			if (wanted("unfold")) {
				unfold(context, server);
				ProtostarClientGameTest.view(context, server, TARGET);
				context.waitTicks(20);
			}
			onDome(server, dome -> dome.ripen((ServerLevel) dome.getLevel()));
			context.waitTicks(80);
			SingularityClientGameTest.star(server, StarStage.BLACK_HOLE, 80, 34_000, 3);
			if (wanted("target")) {
				server.runCommand("protostar dome 0 -60 0 close");
				context.waitTicks(200);
				picture(context, server, "a3-target", TARGET);
			}
			if (wanted("hall")) {
				hall(context, server);
			}
			if (wanted("outside")) {
				outside(context, server);
			}
			if (wanted("calm")) {
				calm(context, server);
			}
			if (wanted("speed")) {
				speed(context, server);
			}
			if (wanted("panel")) {
				panel(context, server);
			}
		}
	}

	private static void onDome(TestServerContext server, java.util.function.Consumer<DomeCoreBlockEntity> action) {
		server.runOnServer(running -> {
			if (!(running.overworld().getBlockEntity(ANCHOR.above()) instanceof DomeCoreBlockEntity dome)) {
				throw new AssertionError("no console on the anchor");
			}
			action.accept(dome);
		});
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(6);
		shot(context, name);
	}

	private static void shot(ClientGameTestContext context, String name) {
		if (context.computeOnClient(client -> DomeRenderer.drawn()) == 0) {
			throw new AssertionError("no dome in the picture " + name);
		}
		ProtostarClientGameTest.shot(context, name);
	}

	/** From the foot of the last rib: the cinematic is counted from its click. */
	private static void film(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		SingularityClientGameTest.star(server, StarStage.YELLOW_DWARF, 70, 7_800, 3);
		ProtostarClientGameTest.view(context, server, "3.5 -60 -61.5 20 -20");
		context.waitTicks(20);
		server.runCommand("protostar dome 0 -60 0 build");
		int at = 0;
		for (int tick : new int[] {24, 60, 86, 110, 160, 200, 250, 300}) {
			context.waitTicks(tick - at);
			at = tick;
			if (context.computeOnClient(client -> fr.vyral.protostar.client.cinema.Cinema.state()) == null) {
				throw new AssertionError("the film of the dome is not shown at " + tick);
			}
			ProtostarClientGameTest.shot(context, String.format("cinema-dome-%03d", tick));
		}
		context.waitFor(client -> fr.vyral.protostar.client.cinema.Cinema.state() == null, 60);
		server.runCommand("gamemode spectator @a");
		ProtostarClientGameTest.view(context, server, TARGET);
		context.waitTicks(20);
	}

	private static void unfold(ClientGameTestContext context, TestServerContext server) {
		ProtostarClientGameTest.view(context, server, "-60.5 -56 -84.5 -36 -22");
		context.waitTicks(40);
		shot(context, "a3-unfold-60");
		context.waitTicks(60);
		shot(context, "a3-unfold-120");
	}

	private static void hall(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("protostar dome 0 -60 0 close");
		context.waitTicks(200);
		picture(context, server, "a3-hall-ground", "10.5 -58.4 -24.5 26 -46");
		picture(context, server, "a3-hall-high", "-31.5 -11.8 -32 -45 22");
		picture(context, server, "a3-hall-cannon", "-6.5 -29.8 48.5 -140 8");
		picture(context, server, "a3-hall-console", "4.5 -58.4 -5.5 40 6");
	}

	private static void outside(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("protostar dome 0 -60 0 close");
		context.waitTicks(200);
		picture(context, server, "a3-outside-night", "-70.5 -56 -104.5 -34 -18");
		server.runCommand("time set 6000");
		context.waitTicks(20);
		picture(context, server, "a3-outside-day", "-70.5 -56 -104.5 -34 -18");
		server.runCommand("time set 18000");
	}

	private static void calm(ClientGameTestContext context, TestServerContext server) {
		ProtostarClientGameTest.view(context, server, TARGET);
		context.waitTicks(20);
		server.runCommand("protostar dome 0 -60 0 open");
		SingularityClientGameTest.star(server, StarStage.YELLOW_DWARF, 80, 8_000, 3);
		context.waitTicks(200);
		picture(context, server, "a3-calm-dwarf", "-70.5 -56 -104.5 -34 -18");
		ProtostarClientGameTest.view(context, server, TARGET);
		context.waitTicks(20);
		SingularityClientGameTest.star(server, StarStage.BLUE_GIANT, 100, 21_000, 3);
		context.waitTicks(240);
		picture(context, server, "a3-calm-giant", "-70.5 -56 -104.5 -34 -18");
		picture(context, server, "a3-giant-walkway", TARGET);
		server.runCommand("time set 2000");
		context.waitTicks(20);
		picture(context, server, "a3-calm-giant-day", "-70.5 -56 -104.5 -34 -18");
		picture(context, server, "a3-far", "-300.5 0 -380.5 -38 -2");
		server.runCommand("time set 18000");
	}

	private static void speed(ClientGameTestContext context, TestServerContext server) {
		SingularityClientGameTest.star(server, StarStage.BLACK_HOLE, 100, 40_000, 4);
		server.runCommand("protostar dome 0 -60 0 close");
		context.runOnClient(client -> {
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
			client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
		});
		context.waitTicks(220);
		for (String[] place : new String[][] {{"walkway", TARGET}, {"ground", "0.5 -46 -12.5 0 -45"}, {"high", "-31.5 -11.8 -32 -45 22"}}) {
			ProtostarClientGameTest.view(context, server, place[1]);
			context.waitTicks(100);
			int pictures = context.computeOnClient(net.minecraft.client.Minecraft::getFps);
			Protostar.LOGGER.info("Benchmark: closed dome in 1080p, {}: {} pictures per second", place[0], pictures);
			shot(context, "a3-speed-" + place[0]);
		}
	}

	private static void panel(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		server.runCommand("gamemode creative @a");
		ProtostarClientGameTest.view(context, server, "0.5 -60 -2.5 0 10");
		context.runOnClient(client -> client.gui.hud.toggle());
		context.waitTicks(20);
		shot(context, "a3-console");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		ProtostarClientGameTest.shot(context, "a3-panel");
		context.setScreen(() -> null);
	}
}
