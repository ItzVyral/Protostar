package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import fr.vyral.protostar.star.StarView;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/** The end of a star, above a land that is deep enough for its crater. */
public class BlastClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = -20;
	private static final BlockPos ANCHOR = new BlockPos(0, FLOOR, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(client -> {
			client.options.fov().set(70);
			client.options.renderDistance().set(8);
		});
		try (TestSingleplayerContext game = context.worldBuilder().adjustSettings(BlastClientGameTest::deepLand).create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 18000");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), FLOOR));
			view(context, server, 40, 4, -38, -14);
			context.waitTicks(80);
			context.getInput().pressKey(options -> options.keyToggleGui);
			theEnd(context, server);
			fromFar(context, server);
			// The next test finds the interface as it was.
			context.getInput().pressKey(options -> options.keyToggleGui);
		}
	}

	/** Forty blocks of stone under the grass. */
	private static void deepLand(WorldCreationUiState creator) {
		var registries = creator.getSettings().worldgenLoadContext();
		var plains = registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
		FlatLevelGeneratorSettings land = new FlatLevelGeneratorSettings(Optional.empty(), plains, List.of())
				.withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(39, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), plains);
		creator.updateDimensions(PresetEditor.flatWorldConfigurator(land));
	}

	/** Looks at the star from the north-west, at this distance. */
	private static void view(ClientGameTestContext context, TestServerContext server, double away, double high, float yaw, float pitch) {
		double angle = Math.toRadians(yaw + 90);
		String place = String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f %.1f %.1f", 0.5 - Math.cos(angle) * away, FLOOR + high, 0.5 - Math.sin(angle) * away, yaw, pitch);
		ProtostarClientGameTest.view(context, server, place);
	}

	private static void onAnchor(TestServerContext server, Consumer<StarAnchorBlockEntity> action) {
		server.runOnServer(running -> action.accept((StarAnchorBlockEntity) running.overworld().getBlockEntity(ANCHOR)));
	}

	private static void star(TestServerContext server, float mass, float kelvin) {
		server.runCommand("protostar star 0 " + FLOOR + " 0 build");
		onAnchor(server, anchor -> {
			StarState star = anchor.star() != null ? anchor.star() : anchor.bear((ServerLevel) anchor.getLevel());
			anchor.fillUp();
			star.set(mass, kelvin, 0);
			anchor.setSqueeze(4);
		});
	}

	/** For real, from the alarm to the last embers. */
	private static void theEnd(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("execute as @a run attribute @s minecraft:gravity base set 0");
		view(context, server, 38, 5, -38, -12);
		star(server, 50, 7_600);
		context.waitTicks(40);
		shot(context, "zone-night");
		view(context, server, 22, 26, -38, 42);
		shot(context, "zone-above");
		server.runCommand("time set 6000");
		context.waitTicks(10);
		shot(context, "zone-day");
		server.runCommand("time set 18000");
		view(context, server, 44, 6, -38, -16);
		// The countdown wants somebody who is really there. The collapse no longer does.
		onAnchor(server, anchor -> anchor.star().setAge(StarBalance.ALARM_TICKS + 5));
		context.waitTicks(10);
		server.runCommand("gamemode spectator @a");
		context.waitTicks(90);
		shot(context, "collapse-100");
		context.waitTicks(40);
		shot(context, "collapse-140");
		// The world is black for half a second, then it is not.
		for (int tick = 0; server.computeOnServer(running -> {
			StarView star = StarIndex.of(running.overworld()).at(ANCHOR);
			return star == null || star.phase() != StarPhase.BURST;
		}); tick++) {
			if (tick > 200) {
				throw new AssertionError("the star should have burst by now");
			}
			context.waitTick();
		}
		int before = 0;
		for (int age : new int[] {2, 5, 9, 15, 25, 40, 65, 100, 150, 220, 320, 450, 700}) {
			context.waitTicks(age - before - 1);
			before = age;
			shot(context, "real-" + age);
			if (age == 100) {
				long longest = server.computeOnServer(running -> java.util.Arrays.stream(running.getTickTimesNanos()).max().orElse(0));
				fr.vyral.protostar.Protostar.LOGGER.info("The longest tick of the server during the explosion: {} ms", longest / 1.0E6F);
			}
		}
		view(context, server, 24, 14, -38, 32);
		shot(context, "crater-night");
		server.runCommand("time set 6000");
		context.waitTicks(20);
		shot(context, "crater-day");
		view(context, server, 30, 26, 60, 40);
		shot(context, "crater-above");
		server.runCommand("time set 18000");
	}

	/** The same moments from further away. Only the picture is asked for: the land is not dug again. */
	private static void fromFar(ClientGameTestContext context, TestServerContext server) {
		view(context, server, 85, 8, -38, -20);
		for (int age : new int[] {8, 25, 60, 130, 250}) {
			moment(context, server, StarStage.YELLOW_DWARF, 50, age, "far-" + age);
		}
		moment(context, server, StarStage.PROTOSTAR, 12, 60, "far-small");
		moment(context, server, StarStage.YELLOW_DWARF, 100, 60, "far-heavy");
		server.runCommand("time set 6000");
		context.waitTicks(20);
		moment(context, server, StarStage.YELLOW_DWARF, 50, 25, "far-day-25");
		moment(context, server, StarStage.YELLOW_DWARF, 50, 130, "far-day-130");
		server.runCommand("time set 18000");
		context.waitTicks(20);
		StarClientGameTest.setting("flashes", false);
		moment(context, server, StarStage.YELLOW_DWARF, 50, 5, "calm-5");
		moment(context, server, StarStage.YELLOW_DWARF, 50, 40, "calm-40");
		StarClientGameTest.setting("flashes", true);
		StarClientGameTest.quality("simple");
		moment(context, server, StarStage.YELLOW_DWARF, 50, 25, "simple-25");
		moment(context, server, StarStage.YELLOW_DWARF, 50, 130, "simple-130");
		StarClientGameTest.quality("full");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		context.waitTicks(20);
		moment(context, server, StarStage.YELLOW_DWARF, 50, 40, "fabulous-40");
		context.runOnClient(client -> {
			client.options.improvedTransparency().set(false);
			client.options.renderDistance().set(12);
		});
		cost(context, server);
		view(context, server, 200, 10, -38, -14);
		context.waitTicks(20);
		for (int age : new int[] {12, 40, 130, 260}) {
			moment(context, server, StarStage.YELLOW_DWARF, 50, age, "horizon-" + age);
		}
	}

	private static void moment(ClientGameTestContext context, TestServerContext server, StarStage stage, float mass, int age, String name) {
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			StarFury fury = StarFury.of(stage, StarBalance.radius(mass));
			StarIndex.remove(level, ANCHOR);
			StarIndex.put(level, new StarView(ANCHOR, "", stage, mass, 7_600, 0, StarPhase.BURST, level.getGameTime() - age + 3, 4_242, StarView.ALL_PYLONS, 0, false, (float) fury.reach()));
		});
		context.waitTicks(2);
		shot(context, name);
	}

	/** What a picture costs with the cloud in front of the player, and without. */
	private static void cost(ClientGameTestContext context, TestServerContext server) {
		view(context, server, 44, 6, -38, -16);
		float[] without = frames(context);
		moment(context, server, StarStage.YELLOW_DWARF, 100, 30, "cost");
		float[] with = frames(context);
		fr.vyral.protostar.Protostar.LOGGER.info("A picture takes {} ms without the explosion and {} ms with it (longest {} and {})", without[0], with[0], without[1], with[1]);
	}

	private static float[] frames(ClientGameTestContext context) {
		float sum = 0;
		float longest = 0;
		for (int frame = 0; frame < 40; frame++) {
			context.waitTick();
			float millis = context.computeOnClient(client -> client.getFrameTimeNs() / 1.0E6F);
			sum += millis;
			longest = Math.max(longest, millis);
		}
		return new float[] {sum / 40, longest};
	}

	private static void shot(ClientGameTestContext context, String name) {
		StarClientGameTest.shot(context, "p5-blast-" + name, false);
	}
}
