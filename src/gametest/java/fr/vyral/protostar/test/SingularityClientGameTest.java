package fr.vyral.protostar.test;

import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarStage;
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
			if (wanted("accident")) {
				accident(context, server);
			}
			interfaceShown(context, true);
			if (wanted("panel")) {
				panel(context, server);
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
