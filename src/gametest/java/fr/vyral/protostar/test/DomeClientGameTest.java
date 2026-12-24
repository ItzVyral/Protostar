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
			if (wanted("dare")) {
				dare(context, server);
			}
			if (wanted("quasar")) {
				quasar(context, server);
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

	/** From the heart of iron to the first gulp, through the eyes of somebody who is really there. */
	private static void dare(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("item replace entity @a weapon.mainhand with protostar:helm");
		hud(context, true);
		StarClientGameTest.setting("starMusic", true);
		ProtostarClientGameTest.view(context, server, "4.5 -60 -9.5 24 -38");
		SingularityClientGameTest.star(server, StarStage.BLUE_GIANT, 90, 21_000, 3);
		server.runCommand("protostar dome 0 -60 0 close");
		// A calm star: the piano comes, and it goes as soon as something happens.
		context.waitTicks(20);
		context.runOnClient(client -> fr.vyral.protostar.client.music.QuietMusic.soon());
		context.waitTicks(5);
		quiet(context, "theme");
		context.waitTicks(135);
		quiet(context, "theme");
		server.runCommand("protostar dome 0 -60 0 dare hole");
		context.waitTicks(5);
		quiet(context, "");
		onAnchor(server, anchor -> anchor.star().setAge(48));
		context.waitTicks(20);
		look(context, server);
		context.waitTicks(75);
		ProtostarClientGameTest.shot(context, "a3-squeeze-bulge");
		ProtostarClientGameTest.view(context, server, "4.5 -60 -9.5 24 -38");
		onAnchor(server, anchor -> anchor.star().setAge(700));
		context.waitTicks(60);
		ProtostarClientGameTest.shot(context, "a3-squeeze-late");
		heard(context, "loop");
		server.runCommand("protostar dome 0 -60 0 skip");
		film(context, server, "draw", 50, 128, 200, 262, 320, 384);
		context.waitTicks(40);
		int at = 0;
		for (int tick : new int[] {130, 170, 260, 340, 480}) {
			context.waitTicks(tick - at);
			at = tick;
			onAnchor(server, anchor -> anchor.experiment().fight().setGrip(0.62));
			ProtostarClientGameTest.shot(context, String.format("a3-fight-%03d", tick));
		}
		onAnchor(server, anchor -> anchor.experiment().fight().setGrip(0.2));
		context.waitTicks(15);
		heard(context, "loop bass strings bells", "loop strings bells");
		// From the main walkway: a clot on a cannon, a rib that goes.
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:netherite_pickaxe");
		onAnchor(server, anchor -> {
			anchor.experiment().fight().setGrip(0.6);
			fr.vyral.protostar.dome.Laboratory.landSlag((net.minecraft.server.level.ServerLevel) anchor.getLevel(), anchor.getBlockPos(), 1);
		});
		ProtostarClientGameTest.view(context, server, "25.5 -29 -38.5 -36 16");
		ProtostarClientGameTest.shot(context, "a3-fight-slag");
		ProtostarClientGameTest.view(context, server, "25.5 -29 -38.5 -14 -10");
		onAnchor(server, anchor -> {
			anchor.experiment().fight().setGrip(0.5);
			fr.vyral.protostar.dome.Laboratory.tear((net.minecraft.server.level.ServerLevel) anchor.getLevel(), anchor, 2);
		});
		context.waitTicks(16);
		ProtostarClientGameTest.shot(context, "a3-fight-torn-1");
		context.waitTicks(14);
		ProtostarClientGameTest.shot(context, "a3-fight-torn-2");
		server.runCommand("item replace entity @a weapon.mainhand with protostar:helm");
		ProtostarClientGameTest.view(context, server, "4.5 -60 -9.5 24 -38");
		context.runOnClient(client -> client.options.keyUse.setDown(true));
		context.waitTicks(20);
		ProtostarClientGameTest.shot(context, "a3-fight-push");
		onAnchor(server, anchor -> anchor.experiment().fight().openLock());
		context.waitTicks(30);
		ProtostarClientGameTest.shot(context, "a3-fight-lock");
		context.runOnClient(client -> client.options.keyUse.setDown(false));
		onAnchor(server, anchor -> anchor.experiment().fight().setGrip(-1));
		context.waitTicks(50);
		ProtostarClientGameTest.shot(context, "a3-fight-alarm");
		heard(context, "held");
		onAnchor(server, anchor -> anchor.star().setAge(fr.vyral.protostar.star.StarBalance.ALARM_TICKS - 2));
		film(context, server, "escape", 30, 60, 95, 140, 185, 225);
		heard(context, "ending", "nothing");
		StarClientGameTest.setting("starMusic", false);
		hud(context, false);
	}

	/** The music follows what happens: one of these is what must be heard. */
	private static void heard(ClientGameTestContext context, String... wanted) {
		String heard = context.computeOnClient(client -> fr.vyral.protostar.client.music.FightMusic.heard());
		fr.vyral.protostar.Protostar.LOGGER.info("The music: {}", heard);
		if (!java.util.List.of(wanted).contains(heard)) {
			throw new AssertionError("the music should be " + String.join(" or ", wanted) + ", not " + heard);
		}
	}

	private static void quiet(ClientGameTestContext context, String wanted) {
		String heard = context.computeOnClient(client -> fr.vyral.protostar.client.music.QuietMusic.heard());
		if (!heard.equals(wanted)) {
			throw new AssertionError("the quiet music should be [" + wanted + "], not [" + heard + "]");
		}
	}

	/** Turns the player towards the bulge of now. */
	private static void look(ClientGameTestContext context, TestServerContext server) {
		int[] side = {0};
		onAnchor(server, anchor -> side[0] = fr.vyral.protostar.dome.Experiment.bulgeSide(anchor.experiment().seed(), 0));
		double angle = fr.vyral.protostar.dome.DomeShape.angle(side[0]);
		// Clockwise from the north, when the game counts from the south.
		ProtostarClientGameTest.view(context, server, String.format(java.util.Locale.ROOT, "%.1f -60 %.1f %.1f -48", 0.5 - 18 * Math.sin(angle + 1), 0.5 + 18 * Math.cos(angle + 1), Math.toDegrees(angle) + 180));
	}

	/** Pictures of a film at some of its own ticks. */
	private static void film(ClientGameTestContext context, TestServerContext server, String name, int... ticks) {
		context.waitFor(client -> fr.vyral.protostar.client.cinema.Cinema.state() != null, 100);
		for (int tick : ticks) {
			context.waitFor(client -> fr.vyral.protostar.client.cinema.Cinema.clock() >= tick, 200);
			ProtostarClientGameTest.shot(context, String.format("cinema-%s-%03d", name, tick));
		}
		context.waitFor(client -> fr.vyral.protostar.client.cinema.Cinema.state() == null, 200);
	}

	/** The same places with the hole at rest, then as a quasar. */
	private static void quasarSpeed(ClientGameTestContext context, TestServerContext server, String when) {
		context.runOnClient(client -> {
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
			client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
		});
		for (String[] place : new String[][] {{"hall", "14.5 -60 -20.5 35 -30"}, {"outside", "-55.5 -58 -72.5 -37 -32"}}) {
			ProtostarClientGameTest.view(context, server, place[1]);
			context.waitTicks(80);
			int pictures = context.computeOnClient(net.minecraft.client.Minecraft::getFps);
			Protostar.LOGGER.info("Benchmark: {} in 1080p, {}: {} pictures per second", when, place[0], pictures);
		}
	}

	/** Gorged, lit, leaning, then loose. */
	private static void quasar(ClientGameTestContext context, TestServerContext server) {
		StarClientGameTest.setting("cinematics", wanted("qfilm") ? "all" : "none");
		SingularityClientGameTest.star(server, StarStage.BLACK_HOLE, 85, 22_000, 1);
		server.runCommand("gamemode creative @a");
		server.runCommand("protostar dome 0 -60 0 fill");
		ProtostarClientGameTest.view(context, server, "0.5 -60 -2.5 0 10");
		hud(context, true);
		context.waitTicks(20);
		if (wanted("qspeed")) {
			quasarSpeed(context, server, "a hole at rest");
			ProtostarClientGameTest.view(context, server, "0.5 -60 -2.5 0 10");
			context.waitTicks(20);
		}
		onAnchor(server, anchor -> anchor.star().quasar().serve(600));
		context.waitTicks(60);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		ProtostarClientGameTest.shot(context, "a4-panel");
		context.setScreen(() -> null);
		ProtostarClientGameTest.view(context, server, "14.5 -60 -20.5 35 -30");
		StarClientGameTest.setting("starMusic", true);
		server.runCommand("protostar dome 0 -60 0 quasar");
		if (wanted("qfilm")) {
			film(context, server, "quasar", 50, 105, 150, 188, 204, 225, 255, 275, 335);
		} else {
			context.waitTicks(150);
			ProtostarClientGameTest.shot(context, "a4-omen");
		}
		context.waitFor(client -> client.level != null && fr.vyral.protostar.client.star.ClientStars.at(ANCHOR) != null && fr.vyral.protostar.client.star.ClientStars.at(ANCHOR).view().quasar().stage() == fr.vyral.protostar.star.Quasar.Stage.BURNING, 400);
		context.waitTicks(30);
		hud(context, false);
		String heard = context.computeOnClient(client -> fr.vyral.protostar.client.music.QuasarMusic.heard());
		if (!heard.startsWith("quasar")) {
			throw new AssertionError("no music under a quasar: " + heard);
		}
		ProtostarClientGameTest.shot(context, "a4-hall");
		picture(context, server, "a4-target", TARGET);
		picture(context, server, "a4-outside", "-55.5 -58 -72.5 -37 -32");
		if (wanted("qspeed")) {
			quasarSpeed(context, server, "a quasar");
		}
		picture(context, server, "a4-high", "-34.5 40 -40.5 -40 12");
		picture(context, server, "a4-foot", "2.5 -60 -9.5 14 -35");
		picture(context, server, "a4-far", "-300.5 0 -380.5 -38 -12");
		ProtostarClientGameTest.view(context, server, "150.5 -58 -190.5 38 -16");
		context.waitTicks(40);
		ProtostarClientGameTest.shot(context, "a4-land");
		picture(context, server, "a4-readme", "66.5 -57 -96.5 34 -31");
		picture(context, server, "a4-readme2", "-88.5 -40 -128.5 -34 -20");
		hud(context, true);
		server.runCommand("execute as @a run protostar tier 6");
		server.runCommand("advancement grant @a only protostar:quasar/lit");
		server.runCommand("advancement grant @a only protostar:quasar/minute");
		context.waitTicks(20);
		context.setScreen(fr.vyral.protostar.client.screen.ObservatoryScreen::new);
		context.waitTicks(4);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.runOnClient(client -> ((fr.vyral.protostar.client.screen.ObservatoryScreen) client.gui.screen()).last());
		context.waitTicks(20);
		ProtostarClientGameTest.shot(context, "a4-observatory");
		context.setScreen(() -> null);
		hud(context, false);
		server.runCommand("time set 6000");
		context.waitTicks(20);
		picture(context, server, "a4-day", "-55.5 -58 -72.5 -37 -32");
		server.runCommand("time set 18000");
		context.waitTicks(20);
		ProtostarClientGameTest.view(context, server, "14.5 -60 -20.5 35 -30");
		server.runCommand("give @a protostar:helm");
		hud(context, true);
		server.runCommand("protostar dome 0 -60 0 quasar lean");
		context.waitTicks(30);
		ProtostarClientGameTest.shot(context, "a4-lean");
		picture(context, server, "a4-lean-outside", "-55.5 -58 -72.5 -37 -32");
		ProtostarClientGameTest.view(context, server, "14.5 -60 -20.5 35 -30");
		if (!wanted("loose")) {
			return;
		}
		// Always to the east: this is where the land waits for it.
		boolean[] loose = {false};
		for (int tries = 0; tries < 200 && !loose[0]; tries++) {
			onAnchor(server, anchor -> {
				loose[0] = anchor.star().phase() == fr.vyral.protostar.star.StarPhase.ALARM;
				if (anchor.star().quasar().axis() != null) {
					anchor.star().quasar().axis().push(2, 11.5);
				}
			});
			context.waitTicks(5);
			if (tries == 40) {
				picture(context, server, "a4-cut", "-55.5 -58 -72.5 -37 -32");
				ProtostarClientGameTest.view(context, server, "14.5 -60 -20.5 35 -30");
			}
		}
		if (!loose[0]) {
			throw new AssertionError("it never got loose");
		}
		context.waitTicks(150);
		ProtostarClientGameTest.shot(context, "a4-last");
		picture(context, server, "a4-trench", "72.5 -38 -26.5 0 42");
	}

	private static void hud(ClientGameTestContext context, boolean shown) {
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden() == shown) {
				client.gui.hud.toggle();
			}
		});
	}

	private static void onAnchor(TestServerContext server, java.util.function.Consumer<fr.vyral.protostar.machine.StarAnchorBlockEntity> action) {
		StarClientGameTest.onAnchor(server, action::accept);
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
		// A heavy giant: the console says the chance, the danger, and offers to arm.
		SingularityClientGameTest.star(server, StarStage.BLUE_GIANT, 96, 21_000, 3);
		server.runCommand("protostar dome 0 -60 0 fill");
		context.waitTicks(30);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		ProtostarClientGameTest.shot(context, "a3-panel-dare");
		context.setScreen(() -> null);
		server.runCommand("execute as @a run protostar tier 6");
		server.runCommand("advancement grant @a only protostar:cataclysm/feet");
		server.runCommand("advancement grant @a only protostar:cataclysm/dome");
		context.waitTicks(20);
		context.setScreen(fr.vyral.protostar.client.screen.ObservatoryScreen::new);
		context.waitTicks(10);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(2);
		ProtostarClientGameTest.shot(context, "a3-observatory");
		context.setScreen(() -> null);
		// The longest of its pages.
		server.runCommand("advancement grant @a only protostar:cataclysm/reserve");
		server.runCommand("advancement grant @a only protostar:cataclysm/chance");
		context.waitTicks(20);
		context.setScreen(fr.vyral.protostar.client.screen.ObservatoryScreen::new);
		context.waitTicks(10);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(2);
		ProtostarClientGameTest.shot(context, "a3-observatory-long");
		context.setScreen(() -> null);
	}
}
