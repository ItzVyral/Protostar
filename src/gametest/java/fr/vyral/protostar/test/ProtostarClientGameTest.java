package fr.vyral.protostar.test;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

/** Builds a small scene and takes the pictures that must be looked at before a phase is finished. */
@SuppressWarnings("UnstableApiUsage")
public class ProtostarClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			server.runCommand("time set 2000");
			server.runCommand("execute as @a at @s run fill ~-2 ~ ~5 ~2 ~2 ~5 protostar:machine_casing");
			server.runCommand("execute as @a at @s run fill ~-2 ~ ~4 ~-1 ~ ~4 protostar:machine_casing");
			server.runCommand("execute as @a at @s run setblock ~2 ~ ~3 protostar:machine_casing");
			server.runCommand("give @a protostar:machine_casing");
			server.runCommand("execute as @a at @s run tp @s ~3.5 ~1 ~-1.5 28 8");
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(45));
			context.waitTicks(40);
			context.getInput().pressKey(options -> options.keyToggleGui);
			shot(context, "casing-world");

			server.runCommand("execute as @a at @s run tp @s ~-2.9 ~ ~2.2 -33 23");
			context.waitTicks(20);
			shot(context, "casing-close");

			context.getInput().pressKey(options -> options.keyToggleGui);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(10);
			shot(context, "casing-inventory");
		}
	}

	/** The reload needs the game to keep ticking, so the test must poll instead of blocking on the future. */
	private static void useFrench(ClientGameTestContext context) {
		CompletableFuture<Void> reload = context.computeOnClient(client -> {
			client.options.languageCode = "fr_fr";
			client.getLanguageManager().setSelected("fr_fr");
			return client.reloadResourcePacks();
		});
		context.waitFor(client -> reload.isDone());
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
