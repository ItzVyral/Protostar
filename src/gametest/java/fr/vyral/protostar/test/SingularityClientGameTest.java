package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The look of the Singularity tier: the black hole and its birth, its end, the gates, and the last constellation. */
@SuppressWarnings("UnstableApiUsage")
public class SingularityClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String NEAR = "8.5 -60 -24.5 18 -42";
	private static final String AROUND = "-30.5 -56 -38.5 -38 -18";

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
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), -60));
			server.runCommand("protostar star 0 -60 0 build");
			ProtostarClientGameTest.view(context, server, NEAR);
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(70));
			interfaceShown(context, false);
			if (wanted("hole")) {
				hole(context, server);
			}
			if (wanted("birth")) {
				birth(context, server);
			}
			if (wanted("meals")) {
				meals(context, server);
			}
			if (wanted("gate")) {
				gate(context, server);
			}
			if (wanted("lens")) {
				lenses(context, server);
			}
			if (wanted("accident")) {
				accident(context, server);
			}
			if (wanted("finale")) {
				finale(context, server);
			}
			interfaceShown(context, true);
			if (wanted("panel")) {
				panel(context, server);
				observatory(context, server);
			}
			if (wanted("speed")) {
				speed(context, server);
			}
		}
	}

	/** From the heart of iron to the disc, seen from the ground. */
	private static void birth(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLUE_GIANT, 92, 21_000, 3);
		ProtostarClientGameTest.view(context, server, AROUND);
		context.waitTicks(60);
		StarClientGameTest.onAnchor(server, anchor -> {
			if (!anchor.plant((ServerLevel) anchor.getLevel(), StarSeed.IRON_HEART)) {
				throw new AssertionError("the heart should take");
			}
		});
		int at = 0;
		for (int age : new int[] {74, 130, 163, 210, 268, 318, 380}) {
			context.waitTicks(age - at - 1);
			StarClientGameTest.shot(context, "p7-birth-" + age, false);
			at = age;
		}
		context.waitTicks(60);
		StarClientGameTest.onAnchor(server, anchor -> {
			if (anchor.star().stage() != StarStage.BLACK_HOLE) {
				throw new AssertionError("the giant should be a hole, it is a " + anchor.star().stage());
			}
		});
	}

	/** Things that circle, longer and thinner, seen from the middle of the ring. */
	private static void meals(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 80, 34_000, 3);
		ProtostarClientGameTest.view(context, server, "-14.5 -50 -26.5 -28 -30");
		context.waitTicks(40);
		for (int wave = 0; wave < 4; wave++) {
			int turn = wave;
			StarClientGameTest.onAnchor(server, anchor -> {
				ItemStack[] thrown = {new ItemStack(Items.IRON_BLOCK), new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.MELON), new ItemStack(Items.GOLDEN_APPLE)};
				for (int index = 0; index < thrown.length; index++) {
					Vec3 place = anchor.middle().add(HoleShape.onDisc(anchor.star().seed(), index * 1.6 + turn * 0.7, anchor.star().radius() * 2.5));
					ItemEntity item = new ItemEntity(anchor.getLevel(), place.x, place.y, place.z, thrown[index], 0, 0, 0);
					anchor.getLevel().addFreshEntity(item);
				}
			});
			context.waitTicks(9);
		}
		StarClientGameTest.shot(context, "p7-meals", false);
	}

	/** From the alarm to the bowl, seen by somebody who is really there. */
	private static void accident(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 100, 40_000, 3);
		server.runCommand("gamemode creative @a");
		ProtostarClientGameTest.view(context, server, "-42.5 -48 -48.5 -41 2");
		StarClientGameTest.onAnchor(server, anchor -> {
			anchor.setSqueeze(4);
			anchor.star().set(100, 40_000, 0);
		});
		context.waitTicks(60);
		StarClientGameTest.shot(context, "p7-alarm", false);
		StarClientGameTest.onAnchor(server, anchor -> anchor.star().setAge(StarBalance.ALARM_TICKS - 2));
		context.waitTicks(130);
		StarClientGameTest.shot(context, "p7-collapse", false);
		int at = 130;
		for (int age : new int[] {50, 120, 200, 262, 276, 290, 330, 420}) {
			context.waitTicks(Collapse.TICKS + age - at - 1);
			StarClientGameTest.shot(context, "p7-eat-" + age, false);
			at = Collapse.TICKS + age;
		}
		context.waitTicks(260);
		StarClientGameTest.shot(context, "p7-bowl", false);
		server.runCommand("time set 6000");
		context.waitTicks(20);
		picture(context, server, "p7-bowl-day", "-30.5 -30 -40.5 -38 35");
		server.runCommand("time set 18000");
	}

	/** The last minute, by day, then the sky that stays. */
	private static void finale(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 80, 34_000, 3);
		interfaceShown(context, true);
		server.runCommand("gamemode creative @a");
		server.runCommand("time set 6000");
		ProtostarClientGameTest.view(context, server, "-40.5 -60 -30.5 -90 -47");
		context.waitTicks(20);
		server.runCommand("execute as @a at @s run protostar sky");
		int at = 0;
		String[] places = {"-40.5 -60 -30.5 -90 -38", "-40.5 -60 -30.5 0 -38", "-40.5 -60 -30.5 -45 -52", "-40.5 -60 -30.5 0 -85", "-40.5 -60 -30.5 0 -70"};
		int[] ages = {200, 420, 640, 900, 1_120};
		for (int shot = 0; shot < ages.length; shot++) {
			long before = context.computeOnClient(client -> client.level.getGameTime());
			ProtostarClientGameTest.view(context, server, places[shot]);
			int spent = (int) (context.computeOnClient(client -> client.level.getGameTime()) - before);
			context.waitTicks(Math.max(1, ages[shot] - at - spent));
			at = ages[shot];
			context.takeScreenshot(TestScreenshotOptions.of("p7-finale-" + ages[shot]).disableCounterPrefix());
		}
		context.waitTicks(80);
		interfaceShown(context, false);
		server.runCommand("advancement grant @a only protostar:whole_sky");
		server.runCommand("time set 18000");
		context.waitTicks(60);
		picture(context, server, "p7-sky-east", "-40.5 -60 -30.5 -90 -34");
		picture(context, server, "p7-sky-south", "-40.5 -60 -30.5 0 -34");
		picture(context, server, "p7-sky-eye", "-40.5 -60 -30.5 0 -80");
		picture(context, server, "p7-sky-bent", "6.5 -60 -44.5 8 -36");
		StarClientGameTest.quality("simple");
		context.waitTicks(4);
		StarClientGameTest.shot(context, "p7-sky-simple", false);
		StarClientGameTest.quality("full");
	}

	private static final BlockPos FAR_GATE = new BlockPos(200, -61, 200);
	private static final BlockPos HOME_GATE = new BlockPos(26, -61, -26);

	/** A gate in an empty field, by day and by night, open on the base under its hole, then on the Nether. */
	private static void gate(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 80, 34_000, 3);
		server.runCommand("time set 6000");
		server.runCommand("execute in minecraft:overworld run forceload add 0 -32 40 0");
		server.runCommand("protostar gate 26 -61 -26 build");
		ProtostarClientGameTest.view(context, server, "196.5 -60 193.5 -30 8");
		context.waitTicks(60);
		server.runCommand("protostar gate 200 -61 200 build");
		context.waitTicks(20);
		StarClientGameTest.shot(context, "p7-gate-closed", false);
		server.runCommand("protostar gate 200 -61 200 tie 26 -61 -26");
		server.runCommand("gamemode creative @a");
		context.waitTicks(130);
		StarClientGameTest.shot(context, "p7-gate-day", false);
		picture(context, server, "p7-gate-front", "200.5 -60 195.8 0 2");
		picture(context, server, "p7-gate-left", "194.3 -60 200.5 -90 0");
		picture(context, server, "p7-gate-high", "205.5 -56 205.5 135 35");
		ProtostarClientGameTest.view(context, server, "196.5 -60 193.5 -30 8");
		server.runCommand("time set 18000");
		context.waitTicks(520);
		StarClientGameTest.shot(context, "p7-gate-night", false);
		StarClientGameTest.quality("simple");
		context.waitTicks(4);
		StarClientGameTest.shot(context, "p7-gate-simple", false);
		StarClientGameTest.quality("full");
		interfaceShown(context, true);
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().openMenu((GateCoreBlockEntity) running.overworld().getBlockEntity(FAR_GATE)));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("p7-gui-gate").disableCounterPrefix());
		context.runOnClient(client -> client.player.closeContainer());
		interfaceShown(context, false);
		// Through it, on foot.
		server.runCommand("gamemode survival @a");
		ProtostarClientGameTest.view(context, server, "200.5 -60 196.5 0 0");
		context.getInput().holdKeyFor(options -> options.keyUp, 24);
		StarClientGameTest.shot(context, "p7-gate-through", false);
		server.runOnServer(running -> {
			if (!running.getPlayerList().getPlayers().getFirst().position().closerThan(Vec3.atCenterOf(HOME_GATE), 24)) {
				throw new AssertionError("the player should have walked through, and stands at " + running.getPlayerList().getPlayers().getFirst().position());
			}
		});
		context.waitTicks(20);
		server.runCommand("gamemode spectator @a");
		picture(context, server, "p7-gate-home", "31.5 -58 -35.5 38 0");
		server.runCommand("execute in minecraft:the_nether run forceload add 0 0 32 32");
		context.waitTicks(100);
		server.runCommand("execute in minecraft:the_nether run fill 4 66 4 28 78 28 air");
		server.runCommand("execute in minecraft:the_nether run fill 4 65 4 28 65 28 crimson_nylium");
		server.runCommand("execute in minecraft:the_nether run protostar gate 16 65 16 build");
		context.waitTicks(20);
		server.runOnServer(running -> ((GateCoreBlockEntity) running.overworld().getBlockEntity(HOME_GATE)).cut(running.overworld()));
		server.runCommand("gamemode creative @a");
		server.runCommand("protostar gate 26 -61 -26 tie 16 65 16 minecraft:the_nether");
		context.waitTicks(560);
		StarClientGameTest.shot(context, "p7-gate-nether", false);
		server.runCommand("gamemode spectator @a");
	}

	/** How long a picture takes in the size of a common screen, with the hole all over it: bent, simplified, and without any hole. */
	private static void speed(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1920, 1080);
		star(server, StarStage.BLACK_HOLE, 100, 40_000, 4);
		String[] names = {"hole", "simple", "far", "nothing"};
		for (String name : names) {
			if (name.equals("nothing")) {
				StarClientGameTest.onAnchor(server, anchor -> anchor.extinguish((ServerLevel) anchor.getLevel()));
				context.waitTicks(130);
			}
			StarClientGameTest.quality(name.equals("simple") ? "simple" : "full");
			ProtostarClientGameTest.view(context, server, name.equals("far") ? "-30.5 -56 -38.5 -38 -18" : "0.5 -46 -12.5 0 -45");
			context.runOnClient(client -> {
				client.options.enableVsync().set(false);
				client.options.framerateLimit().set(260);
				// Nobody touches the keyboard here: the game would slow down by itself.
				client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			});
			context.waitTicks(100);
			int pictures = context.computeOnClient(net.minecraft.client.Minecraft::getFps);
			Protostar.LOGGER.info("Benchmark: in 1080p, {}: {} pictures per second", name, pictures);
			if (name.equals("hole")) {
				StarClientGameTest.shot(context, "p7-hole-whole-screen", false);
			}
		}
		context.getInput().resizeWindow(1280, 720);
	}

	/** The last constellation, half lit, and the plan of a gate around the core in hand. */
	private static void observatory(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("item replace entity @a weapon.mainhand with protostar:gate_core");
		ProtostarClientGameTest.view(context, server, "-60.5 -60 -40.5 0 25");
		context.waitTicks(20);
		StarClientGameTest.shot(context, "p7-gate-ghost", false);
		server.runCommand("execute as @a run protostar tier 6");
		server.runCommand("advancement grant @a only protostar:singularity/heart");
		server.runCommand("advancement grant @a only protostar:singularity/hole");
		server.runCommand("advancement grant @a only protostar:singularity/fed");
		server.runCommand("advancement grant @a only protostar:singularity/exotic");
		context.waitTicks(20);
		context.setScreen(fr.vyral.protostar.client.screen.ObservatoryScreen::new);
		context.waitTicks(10);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		context.takeScreenshot(TestScreenshotOptions.of("p7-observatory").disableCounterPrefix());
		context.setScreen(() -> null);
		server.runCommand("give @a protostar:iron_heart");
		server.runCommand("give @a protostar:exotic_matter 3");
		server.runCommand("give @a protostar:space_thread");
		server.runCommand("give @a protostar:gate_claw 4");
		context.waitTicks(10);
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("p7-inventory").disableCounterPrefix());
		context.setScreen(() -> null);
	}

	private static void panel(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 80, 26_000, 2);
		ProtostarClientGameTest.view(context, server, "0.5 -60 -3.5 0 20");
		context.waitTicks(20);
		StarClientGameTest.onAnchor(server, anchor -> ((ServerLevel) anchor.getLevel()).getServer().getPlayerList().getPlayers().getFirst().openMenu(anchor));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("p7-gui-hole").disableCounterPrefix());
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(4);
	}

	/** One lens in front of another: a gate before the hole, then a gate before a gate. Both must still show. */
	private static void lenses(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 60, 26_000, 2);
		server.runCommand("time set 6000");
		server.runCommand("execute in minecraft:overworld run forceload add -72 -40 8 0");
		server.runCommand("execute in minecraft:overworld run forceload add 192 192 208 208");
		context.waitTicks(40);
		Vec3 hole = server.computeOnServer(running -> StarIndex.of(running.overworld()).stars().iterator().next().centre());
		int high = (int) Math.round(hole.y - GateCoreBlockEntity.HEIGHT);
		server.runCommand("protostar gate 0 " + high + " -26 build");
		server.runCommand("protostar gate 200 -61 200 build");
		context.waitTicks(20);
		server.runCommand("protostar gate 0 " + high + " -26 tie 200 -61 200");
		// The camera, the middle of the gate and the hole on one line.
		ProtostarClientGameTest.view(context, server, "0.5 " + (hole.y - 1.62) + " -33.5 0 0");
		context.waitTicks(200);
		StarClientGameTest.shot(context, "p7-lens-gate-hole", false);
		server.runCommand("protostar gate -60 " + high + " -26 build");
		server.runCommand("protostar gate -59 " + high + " -14 build");
		context.waitTicks(20);
		server.runOnServer(running -> ((GateCoreBlockEntity) running.overworld().getBlockEntity(new BlockPos(0, high, -26))).cut(running.overworld()));
		server.runCommand("protostar gate -60 " + high + " -26 tie -59 " + high + " -14");
		ProtostarClientGameTest.view(context, server, "-59.5 " + (hole.y - 1.62) + " -33.5 0 0");
		context.waitTicks(200);
		StarClientGameTest.shot(context, "p7-lens-two-gates", false);
	}

	/** A run may be asked for some of the parts only. */
	private static boolean wanted(String part) {
		String only = System.getProperty("protostar.pictures", "");
		return only.isEmpty() || only.contains(part);
	}

	private static void interfaceShown(ClientGameTestContext context, boolean shown) {
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden() == shown) {
				client.gui.hud.toggle();
			}
		});
	}

	static void star(TestServerContext server, StarStage stage, double mass, double kelvin, int valve) {
		StarClientGameTest.onAnchor(server, anchor -> {
			StarState star = anchor.star() != null ? anchor.star() : anchor.bear((ServerLevel) anchor.getLevel());
			anchor.fillUp();
			anchor.setSqueeze(0);
			anchor.setValve(valve);
			star.set(90, 11_000, 1);
			star.become(stage);
			star.set(mass, kelvin, 1);
			star.enter(StarPhase.BURNING);
			star.setAge(400);
		});
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(4);
		StarClientGameTest.shot(context, name, false);
	}

	private static void hole(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.BLACK_HOLE, 80, 34_000, 3);
		context.waitTicks(60);
		picture(context, server, "p7-hole-near", NEAR);
		picture(context, server, "p7-hole-around", AROUND);
		picture(context, server, "p7-hole-under", "0.5 -60 -6.5 0 -80");
		picture(context, server, "p7-hole-100", "-70.5 -40 -70.5 -45 -4");
		picture(context, server, "p7-hole-300", "0.5 -30 -300.5 0 -1");
		picture(context, server, "p7-hole-high", "-34.5 -30 -4.5 -83 8");
		picture(context, server, "p7-hole-pylon", "16.5 -59 -30.5 27 -22");
		ProtostarClientGameTest.view(context, server, AROUND);
		StarClientGameTest.quality("simple");
		context.waitTicks(4);
		StarClientGameTest.shot(context, "p7-hole-simple", false);
		StarClientGameTest.quality("full");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		context.waitTicks(20);
		StarClientGameTest.shot(context, "p7-hole-fabulous", false);
		context.runOnClient(client -> client.options.improvedTransparency().set(false));
		StarClientGameTest.setting("starBending", 0F);
		context.waitTicks(10);
		StarClientGameTest.shot(context, "p7-hole-straight", false);
		StarClientGameTest.setting("starBending", 1F);
		star(server, StarStage.BLACK_HOLE, 80, 4_000, 0);
		context.waitTicks(80);
		StarClientGameTest.shot(context, "p7-hole-hungry", false);
		star(server, StarStage.BLACK_HOLE, 100, 44_000, 4);
		server.runCommand("time set 6000");
		context.waitTicks(80);
		StarClientGameTest.shot(context, "p7-hole-day", false);
		picture(context, server, "p7-hole-day-near", NEAR);
		server.runCommand("time set 18000");
		context.waitTicks(20);
	}
}
