package fr.vyral.protostar.test;

import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.machine.MachineBlockEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** The machines of the Pressure tier, and a real flight with the jetpack. */
@SuppressWarnings("UnstableApiUsage")
public class PressureClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			build(server);
			ProtostarClientGameTest.view(context, server, "0.5 -60 -0.6 0 8");
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(50));
			context.waitTicks(120);
			context.getInput().pressKey(options -> options.keyToggleGui);
			ProtostarClientGameTest.picture(context, server, "p2-front", "0.5 -60 -1 0 6");
			ProtostarClientGameTest.picture(context, server, "p2-electrolyzer", "2.8 -60 3 28 18");
			ProtostarClientGameTest.picture(context, server, "p2-centrifuge", "0.9 -59.6 3 24 32");
			ProtostarClientGameTest.picture(context, server, "p2-tanks", "-0.6 -60 2.6 38 14");
			ProtostarClientGameTest.picture(context, server, "p2-pump", "6.6 -60 2.4 35 6");
			ProtostarClientGameTest.picture(context, server, "p2-pipes", "2.5 -58.6 9.4 160 32");
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.picture(context, server, "p2-night", "3.6 -60 0 22 8");
			server.runCommand("time set 2000");
			context.getInput().pressKey(options -> options.keyToggleGui);
			for (String[] machine : new String[][] {{"gui-electrolyzer", "2"}, {"gui-centrifuge", "0"}, {"gui-tank", "-2"}, {"gui-pump", "5"}}) {
				gui(context, server, machine[0], new BlockPos(Integer.parseInt(machine[1]), machine[1].equals("5") ? -57 : -60, 5));
			}
			fly(context, server);
			server.runCommand("execute as @a run protostar tier 1");
			context.waitTicks(150);
			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			ProtostarClientGameTest.shot(context, "observatory-pressure");
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	private static void build(TestServerContext server) {
		server.runCommand("gamerule advance_time false");
		server.runCommand("time set 2000");
		server.runCommand("setblock 2 -60 5 protostar:electrolyzer");
		server.runCommand("setblock 0 -60 5 protostar:centrifuge");
		server.runCommand("setblock -2 -60 5 protostar:fluid_tank");
		server.runCommand("setblock -4 -60 5 protostar:fluid_tank");
		server.runCommand("setblock 5 -57 5 protostar:hose_pump");
		server.runCommand("fill 4 -61 4 6 -61 6 minecraft:water");
		server.runCommand("fill 2 -60 6 -4 -60 6 protostar:fluid_pipe");
		server.runCommand("fill 3 -60 6 3 -57 6 protostar:fluid_pipe");
		server.runCommand("fill 4 -57 6 5 -57 6 protostar:fluid_pipe");
		server.runCommand("data merge block 2 -60 5 {energy:20000L,memory:{work:[1.0f,0.2f],tanks:[{fluid:{fluid:\"minecraft:water\"},amount:240000L},{fluid:{fluid:\"protostar:hydrogen\"},amount:400000L},{fluid:{fluid:\"protostar:oxygen\"},amount:260000L}]}}");
		server.runCommand("data merge block 0 -60 5 {energy:20000L,memory:{work:[1.0f,0.2f],tanks:[{fluid:{fluid:\"protostar:oxygen\"},amount:200000L}]}}");
		server.runCommand("data merge block -2 -60 5 {memory:{tanks:[{fluid:{fluid:\"protostar:hydrogen\"},amount:900000L}]}}");
		server.runCommand("data merge block -4 -60 5 {memory:{tanks:[{fluid:{fluid:\"minecraft:water\"},amount:800000L}]}}");
		server.runCommand("data merge block 5 -57 5 {energy:10000L}");
		server.runCommand("item replace block 0 -60 5 container.0 with minecraft:raw_iron 24");
		server.runCommand("item replace block 0 -60 5 container.1 with minecraft:raw_iron 24");
	}

	private static void gui(ClientGameTestContext context, TestServerContext server, String name, BlockPos pos) {
		server.runCommand("execute as @a run tp @s " + (pos.getX() + 0.5) + " " + pos.getY() + " 2.5 0 10");
		server.runCommand("setblock " + pos.getX() + " " + (pos.getY() - 1) + " 2 minecraft:stone");
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.openMenu((MachineBlockEntity) player.level().getBlockEntity(pos));
		});
		context.waitForScreen(MachineScreen.class);
		context.waitTicks(15);
		ProtostarClientGameTest.shot(context, name);
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(3);
	}

	/** Holds the jump key for real, and checks that the player rises, hovers, then lands unharmed. */
	private static void fly(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @a armor.chest with protostar:jetpack[protostar:jetpack={fuel:648000L}]");
		server.runCommand("execute as @a run tp @s 0.5 -60 -8 20 5");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(10);
		ProtostarClientGameTest.shot(context, "jetpack-worn");
		double ground = height(context);
		context.getInput().holdKeyFor(options -> options.keyJump, 45);
		double top = height(context);
		if (top < ground + 6) {
			throw new AssertionError("the jetpack only rose by " + (top - ground));
		}
		context.getInput().holdKey(options -> options.keyJump);
		context.waitTicks(3);
		ProtostarClientGameTest.shot(context, "jetpack-flying");
		context.getInput().releaseKey(options -> options.keyJump);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_H);
		context.waitTicks(30);
		double start = height(context);
		context.waitTicks(40);
		if (Math.abs(height(context) - start) > 1.5) {
			throw new AssertionError("hovering drifted by " + (height(context) - start));
		}
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_H);
		context.waitTicks(60);
		float health = context.computeOnClient(client -> client.player.getHealth());
		if (health < 20) {
			throw new AssertionError("the fall should have been cushioned, health is " + health);
		}
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private static double height(ClientGameTestContext context) {
		return context.computeOnClient(client -> client.player.getY());
	}
}
