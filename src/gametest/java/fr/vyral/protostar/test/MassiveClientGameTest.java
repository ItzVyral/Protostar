package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** How big the stars are, from under them, from the edge of the base and from far away, and how their end looks. How fast it all is, too. */
@SuppressWarnings("UnstableApiUsage")
public class MassiveClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final BlockPos HILL = new BlockPos(-600, -20, 0);
	private static final String BASE = "8.5 -60 -22.5 14 -40";
	private static final String[][] PLACES = {{"base", BASE}, {"60", "-36.5 -58 -48.5 -37 -24"}, {"200", "-120.5 -50 -160.5 -37 -11"}};

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 18000");
			server.runCommand("gamemode spectator @a");
			context.runOnClient(client -> {
				client.options.fov().set(70);
				if (!client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), -60));
			server.runCommand("protostar star 0 -60 0 build");
			ProtostarClientGameTest.view(context, server, BASE);
			game.getConnection().waitForChunksRender();
			// The pictures from far away need the land up to them.
			context.runOnClient(client -> {
				client.options.renderDistance().set(16);
				client.options.simulationDistance().set(12);
				client.options.broadcastOptions();
			});
			context.waitTicks(200);
			String only = System.getProperty("protostar.pictures", "");
			StarStage[] stages = {StarStage.PROTOSTAR, StarStage.YELLOW_DWARF, StarStage.BLUE_GIANT, StarStage.PULSAR, StarStage.BLACK_HOLE};
			for (StarStage stage : stages) {
				if (only.isEmpty() || only.contains(stage.id())) {
					star(server, stage, stage == StarStage.PROTOSTAR ? 20 : 100);
					context.waitTicks(60);
					for (int time : new int[] {18_000, 6_000}) {
						server.runCommand("time set " + time);
						context.waitTicks(20);
						for (String[] place : PLACES) {
							ProtostarClientGameTest.view(context, server, place[1]);
							context.waitTicks(place[0].equals("200") ? 60 : 6);
							StarClientGameTest.shot(context, "p8-" + stage.id() + (time > 12_000 ? "-night-" : "-day-") + place[0], stage != StarStage.BLACK_HOLE && stage != StarStage.PULSAR);
						}
					}
				}
			}
			if (only.isEmpty() || only.contains("speed")) {
				speed(context, server);
			}
			if (only.isEmpty() || only.contains("blast")) {
				context.getInput().resizeWindow(1920, 1080);
				blast(context, server, StarStage.BLUE_GIANT, 100, "giant");
				context.getInput().resizeWindow(1280, 720);
			}
			if (only.isEmpty() || only.contains("cost")) {
				// Without the hole, then with it.
				context.getInput().resizeWindow(1920, 1080);
				for (boolean digs : new boolean[] {false, true}) {
					StarClientGameTest.setting("starTerrainDamage", digs);
					cost(context, server, digs);
				}
				context.getInput().resizeWindow(1280, 720);
			}
			if (only.contains("bang")) {
				blast(context, server, StarStage.YELLOW_DWARF, 100, "dwarf");
			}
			context.runOnClient(client -> {
				client.options.renderDistance().set(8);
				if (client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
		}
	}

	private static void star(TestServerContext server, StarStage stage, double mass) {
		StarClientGameTest.onAnchor(server, anchor -> settle(anchor, stage, mass, 1));
	}

	private static void settle(StarAnchorBlockEntity anchor, StarStage stage, double mass, double stability) {
		StarState star = anchor.star() != null ? anchor.star() : anchor.bear((ServerLevel) anchor.getLevel());
		anchor.fillUp();
		anchor.setSqueeze(0);
		star.enter(StarPhase.BURNING);
		star.become(stage);
		star.set(mass, stage == StarStage.PROTOSTAR ? 3_600 : stage == StarStage.YELLOW_DWARF ? 8_200 : stage == StarStage.BLACK_HOLE ? 30_000 : 19_500, stability);
		star.setAge(400);
	}

	/** On a hill, so that the hole has something to dig. */
	private static void blast(ClientGameTestContext context, TestServerContext server, StarStage stage, double mass, String name) {
		String far = light(context, server, stage, mass);
		StarClientGameTest.shot(context, "p8-blast-" + name + "-before", false);
		server.runOnServer(running -> {
			StarAnchorBlockEntity anchor = (StarAnchorBlockEntity) running.overworld().getBlockEntity(HILL);
			anchor.setSqueeze(4);
			anchor.star().set(mass, anchor.star().kelvin(), 0);
		});
		context.waitTicks(100);
		StarClientGameTest.shot(context, "p8-blast-" + name + "-alarm", false);
		ProtostarClientGameTest.view(context, server, (HILL.getX() - 58.5) + " 34 " + (HILL.getZ() - 96.5) + " -31 32");
		StarClientGameTest.shot(context, "p8-blast-" + name + "-zone", false);
		ProtostarClientGameTest.view(context, server, far);
		server.runOnServer(running -> ((StarAnchorBlockEntity) running.overworld().getBlockEntity(HILL)).star().setAge(StarBalance.ALARM_TICKS - 2));
		int now = -162;
		for (int age : new int[] {-60, 4, 16, 40, 62, 80, 100, 130, 180, 240, 420, 900, 1_500}) {
			context.waitTicks(age - now - 1);
			now = age;
			StarClientGameTest.shot(context, "p8-blast-" + name + "-" + (age < 0 ? "collapse" : String.format("%04d", age)), false);
			if (age == 420) {
				// What is left, from its edge.
				server.runCommand("time set 6000");
				ProtostarClientGameTest.view(context, server, (HILL.getX() - 40.5) + " -8 " + (HILL.getZ() - 72.5) + " -29 28");
				StarClientGameTest.shot(context, "p8-blast-" + name + "-inside", false);
				server.runCommand("time set 18000");
				ProtostarClientGameTest.view(context, server, far);
				now += 26;
			}
		}
		server.runCommand("time set 1000");
		ProtostarClientGameTest.view(context, server, (HILL.getX() - 58.5) + " 34 " + (HILL.getZ() - 96.5) + " -31 32");
		context.waitTicks(40);
		StarClientGameTest.shot(context, "p8-blast-" + name + "-crater", false);
		server.runCommand("gamemode spectator @a");
	}

	/** As many pictures as the computer can draw. */
	private static void unleash(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.options.enableVsync().set(false);
			client.options.framerateLimit().set(260);
			// Nobody touches the keyboard here: the game would slow down by itself.
			client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
		});
	}

	/** A star over its hill, in the middle of the night. @return where one sees all of it */
	private static String light(ClientGameTestContext context, TestServerContext server, StarStage stage, double mass) {
		server.runCommand("time set 18000");
		String far = (HILL.getX() - 96.5) + " 12 " + (HILL.getZ() - 118.5) + " -39 -4";
		ProtostarClientGameTest.view(context, server, far);
		context.waitTicks(80);
		server.runOnServer(running -> hill(running.overworld()));
		// A star only dies in front of somebody.
		server.runCommand("gamemode creative @a");
		server.runOnServer(running -> {
			running.getPlayerList().getPlayers().getFirst().getAbilities().flying = true;
			running.getPlayerList().getPlayers().getFirst().onUpdateAbilities();
		});
		ProtostarClientGameTest.view(context, server, far);
		context.waitTicks(120);
		server.runCommand("protostar star " + HILL.getX() + " " + HILL.getY() + " " + HILL.getZ() + " build");
		context.waitTicks(20);
		server.runOnServer(running -> settle((StarAnchorBlockEntity) running.overworld().getBlockEntity(HILL), stage, mass, 1));
		context.waitTicks(40);
		return far;
	}

	/** The end of the heaviest giant, without a single picture: they would stop the game themselves. */
	private static void cost(ClientGameTestContext context, TestServerContext server, boolean digs) {
		unleash(context);
		light(context, server, StarStage.BLUE_GIANT, 100);
		server.runOnServer(running -> {
			StarAnchorBlockEntity anchor = (StarAnchorBlockEntity) running.overworld().getBlockEntity(HILL);
			anchor.setSqueeze(4);
			anchor.star().set(100, anchor.star().kelvin(), 0);
		});
		context.waitTicks(60);
		server.runOnServer(running -> ((StarAnchorBlockEntity) running.overworld().getBlockEntity(HILL)).star().setAge(StarBalance.ALARM_TICKS - 2));
		context.waitTicks(162);
		StringBuilder pictures = new StringBuilder();
		StringBuilder longest = new StringBuilder();
		for (int age = 20; age <= 600; age += 20) {
			context.waitTicks(20);
			pictures.append(' ').append(context.computeOnClient(Minecraft::getFps));
			if (age % 100 == 0) {
				longest.append(' ').append(Math.round(server.computeOnServer(running -> java.util.Arrays.stream(running.getTickTimesNanos()).max().orElse(0)) / 1.0E6));
			}
		}
		Protostar.LOGGER.info("Benchmark: in {}p, the end of a giant {} its hole, pictures per second each second:{}. The longest tick of the server, in ms, every five seconds:{}", context.computeOnClient(client -> client.getWindow().getHeight()),
				digs ? "with" : "without", pictures, longest);
		server.runCommand("gamemode spectator @a");
		context.waitTicks(40);
	}

	private static void hill(ServerLevel level) {
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
		BlockState[] layers = {Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.DIRT.defaultBlockState()};
		for (int x = -104; x <= 104; x++) {
			for (int z = -104; z <= 104; z++) {
				int top = -1 - Math.max(0, (Math.max(Math.abs(x), Math.abs(z)) - 92) * 3);
				for (int y = top; y > -41; y--) {
					if (HILL.getY() + y < -60) {
						break;
					}
					level.setBlock(HILL.offset(x, y, z), top - y < 3 ? layers[top - y] : Blocks.STONE.defaultBlockState(), flags);
				}
			}
		}
	}

	/** How long a picture takes in the size of a common screen, with the giant all over it. */
	private static void speed(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 18000");
		star(server, StarStage.BLUE_GIANT, 100);
		context.getInput().resizeWindow(1920, 1080);
		for (String name : new String[] {"giant", "simple", "far", "dwarf", "giant", "nothing"}) {
			if (name.equals("nothing")) {
				StarClientGameTest.onAnchor(server, anchor -> anchor.extinguish((ServerLevel) anchor.getLevel()));
				context.waitTicks(130);
			}
			if (name.equals("dwarf") || name.equals("giant")) {
				star(server, name.equals("dwarf") ? StarStage.YELLOW_DWARF : StarStage.BLUE_GIANT, 100);
			}
			StarClientGameTest.quality(name.equals("simple") ? "simple" : "full");
			ProtostarClientGameTest.view(context, server, name.equals("far") ? PLACES[2][1] : name.equals("dwarf") ? "0.5 -44 -0.5 0 -88" : "0.5 -58 -8.5 0 -78");
			unleash(context);
			context.waitTicks(100);
			Protostar.LOGGER.info("Benchmark: in 1080p, {}: {} pictures per second", name, context.computeOnClient(Minecraft::getFps));
			if (!name.equals("nothing")) {
				StarClientGameTest.shot(context, "p8-speed-" + name, false);
			}
		}
		StarClientGameTest.quality("auto");
		context.getInput().resizeWindow(1280, 720);
	}
}
