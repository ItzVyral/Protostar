package fr.vyral.protostar.test;

import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.machine.MachineBlockEntity;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Builds a small factory and takes the pictures that must be looked at before a phase is finished. */
@SuppressWarnings("UnstableApiUsage")
public class ProtostarClientGameTest implements FabricClientGameTest {
	/** The factory stands at fixed coordinates, on the grass of the flat test world. */
	private static final int Y = -60;
	private static final BlockPos GENERATOR = new BlockPos(3, Y, 5);
	private static final BlockPos MILL = new BlockPos(1, Y, 5);
	private static final BlockPos FURNACE = new BlockPos(-1, Y, 5);
	private static final BlockPos BATTERY = new BlockPos(-3, Y, 5);

	@Override
	public void runTest(ClientGameTestContext context) {
		useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			buildFactory(server);
			view(context, server, "0.5 -60 -0.6 0 8");
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(50));
			context.waitTicks(80);

			context.getInput().pressKey(options -> options.keyToggleGui);
			picture(context, server, "factory-front", "0.5 -60 -0.6 0 8");
			picture(context, server, "factory-back", "-3.5 -58 10.5 -150 28");
			picture(context, server, "generator", "4.9 -60 3.1 38 24");
			picture(context, server, "mill", "2.6 -59.6 3 30 32");
			picture(context, server, "furnace", "-0.1 -60 3 12 20");
			picture(context, server, "battery", "-1.2 -60 3.1 45 22");
			picture(context, server, "cables", "1.5 -59.4 8.6 140 40");
			server.runCommand("time set 18000");
			context.waitTicks(30);
			picture(context, server, "factory-night", "3.2 -60 0 22 10");
			server.runCommand("time set 2000");
			context.getInput().pressKey(options -> options.keyToggleGui);

			picture(context, server, "overlay", "-0.5 -60 3 0 25");
			picture(context, server, "overlay-blocked", "3 -60 3.5 -90 30");
			interfaceOf(context, server, "gui-generator", GENERATOR);
			interfaceOf(context, server, "gui-mill", MILL);
			interfaceOf(context, server, "gui-furnace", FURNACE);
			interfaceOf(context, server, "gui-battery", BATTERY);

			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			shot(context, "observatory");
			server.runCommand("execute as @a run protostar tier 1");
			context.waitTicks(20);
			context.getInput().setCursorPos(500, 350);
			context.waitTicks(5);
			shot(context, "observatory-complete");
			context.setScreen(() -> null);
			for (String item : new String[] {"firebox_generator", "roller_mill", "coil_furnace", "battery", "energy_cable", "machine_casing", "iron_dust", "copper_dust", "gold_dust", "efficiency_module", "capacity_module", "silence_module"}) {
				server.runCommand("give @a protostar:" + item);
			}
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(10);
			shot(context, "inventory");
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	private static void buildFactory(TestServerContext server) {
		server.runCommand("gamerule advance_time false");
		server.runCommand("time set 2000");
		server.runCommand("setblock 3 -60 5 protostar:firebox_generator");
		server.runCommand("setblock 1 -60 5 protostar:roller_mill");
		server.runCommand("setblock -1 -60 5 protostar:coil_furnace");
		server.runCommand("setblock -3 -60 5 protostar:battery");
		server.runCommand("fill 3 -60 6 -3 -60 6 protostar:energy_cable");
		server.runCommand("setblock 0 -59 6 protostar:energy_cable");
		server.runCommand("setblock 0 -58 6 protostar:energy_cable");
		// Everything already hot and running.
		server.runCommand("data merge block 3 -60 5 {memory:{work:[1.0f,1200.0f,1600.0f]}}");
		server.runCommand("data merge block 1 -60 5 {memory:{work:[1.0f,0.4f]},energy:8000L}");
		server.runCommand("data merge block -1 -60 5 {memory:{work:[1.0f,0.2f,0.5f,0.8f,0.0f]},energy:9000L}");
		server.runCommand("protostar energy -3 -60 5 62");
		server.runCommand("item replace block 3 -60 5 container.0 with minecraft:coal 24");
		server.runCommand("item replace block 1 -60 5 container.0 with minecraft:raw_iron 40");
		server.runCommand("item replace block 1 -60 5 container.1 with protostar:iron_dust 12");
		server.runCommand("item replace block -1 -60 5 container.0 with protostar:iron_dust 20");
		server.runCommand("item replace block -1 -60 5 container.1 with protostar:gold_dust 20");
		server.runCommand("item replace block -1 -60 5 container.2 with minecraft:beef 20");
		server.runCommand("item replace block -1 -60 5 container.3 with minecraft:iron_ingot 7");
		// One machine in trouble, and one with tuned sides.
		server.runCommand("setblock 5 -60 3 protostar:roller_mill[facing=west]");
		server.runCommand("item replace block 5 -60 3 container.0 with minecraft:raw_gold 6");
		server.runCommand("data merge block -1 -60 5 {memory:{faces:1105}}");
		server.runCommand("give @a protostar:tuning_wrench");
		server.runCommand("give @a protostar:speed_module 3");
		server.runCommand("give @a protostar:copper_coil 9");
	}

	static void view(ClientGameTestContext context, TestServerContext server, String place) {
		server.runCommand("execute as @a run tp @s " + place);
		context.waitTicks(12);
	}

	static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		view(context, server, place);
		shot(context, name);
	}

	private static void interfaceOf(ClientGameTestContext context, TestServerContext server, String name, BlockPos pos) {
		server.runCommand("execute as @a run tp @s 0.5 -60 2.5 0 20");
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.openMenu((MachineBlockEntity) player.level().getBlockEntity(pos));
		});
		context.waitForScreen(MachineScreen.class);
		context.waitTicks(20);
		shot(context, name);
		// Like the escape key, so that the server closes the menu too.
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(5);
	}

	/** The reload needs the game to keep ticking, so the test must poll instead of blocking on the future. */
	static void useFrench(ClientGameTestContext context) {
		CompletableFuture<Void> reload = context.computeOnClient(client -> {
			client.options.languageCode = "fr_fr";
			client.getLanguageManager().setSelected("fr_fr");
			return client.reloadResourcePacks();
		});
		context.waitFor(client -> reload.isDone());
		// A camera that leaves would spoil the pictures: only the test of the cinematics wants one.
		StarClientGameTest.setting("cinematics", "none");
		StarClientGameTest.setting("starMusic", false);
	}

	static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
