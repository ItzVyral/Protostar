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
	private static final String FLUIDS_VIEW = "34.5 -56.7 9 0 28";
	private static final String ELECTROLYZER_VIEW = "3.9 -60 2.6 26 17";
	/** The mode OUTPUT on the six sides. */
	private static final int ALL_OUTPUT = 74_898;

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			build(server);
			ProtostarClientGameTest.view(context, server, "0.5 -60 -0.6 0 8");
			game.getConnection().waitForChunksRender();
			fov(context, 50);
			context.waitTicks(120);
			context.getInput().pressKey(options -> options.keyToggleGui);
			ProtostarClientGameTest.picture(context, server, "p2-front", "0.5 -60 -1 0 6");
			ProtostarClientGameTest.picture(context, server, "p2-electrolyzer", "2.8 -60 3 28 18");
			ProtostarClientGameTest.picture(context, server, "p2-centrifuge", "0.9 -59.6 3 24 32");
			ProtostarClientGameTest.picture(context, server, "p2-tanks", "-0.6 -60 2.6 38 14");
			ProtostarClientGameTest.picture(context, server, "p2-pump", "6.6 -60 2.4 35 6");
			ProtostarClientGameTest.picture(context, server, "p2-pipes", "2.5 -58.6 9.4 160 32");
			closeUps(context, server);
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.picture(context, server, "p2-night", "3.6 -60 0 22 8");
			spectate(server, true);
			fov(context, 30);
			refill(context, server);
			ProtostarClientGameTest.picture(context, server, "p2-fluids-night", FLUIDS_VIEW);
			ProtostarClientGameTest.picture(context, server, "p2-electrolyzer-night", ELECTROLYZER_VIEW);
			fov(context, 50);
			spectate(server, false);
			server.runCommand("time set 2000");
			context.getInput().pressKey(options -> options.keyToggleGui);
			for (String[] machine : new String[][] {{"gui-electrolyzer", "2"}, {"gui-centrifuge", "0"}, {"gui-tank", "-2"}, {"gui-pump", "5"}}) {
				gui(context, server, machine[0], new BlockPos(Integer.parseInt(machine[1]), machine[1].equals("5") ? -57 : -60, 5));
			}
			fly(context, server);
			server.runCommand("execute as @a run protostar tier 1");
			for (String star : new String[] {"tank", "pipe", "pump"}) {
				server.runCommand("advancement grant @a only protostar:pressure/" + star);
			}
			context.waitTicks(40);
			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			quiet(context);
			ProtostarClientGameTest.shot(context, "observatory-pressure");
			context.setScreen(() -> null);
			items(context, server);
			context.waitTicks(2);
		}
	}

	/** Pictures taken from the air, as close as needed. */
	private static void closeUps(ClientGameTestContext context, TestServerContext server) {
		spectate(server, true);
		ProtostarClientGameTest.picture(context, server, "p2-shaft", "19.4 -51.1 11.6 -48 45");
		fov(context, 30);
		ProtostarClientGameTest.picture(context, server, "p2-pump-close", "6.9 -57.4 2.6 26 13");
		ProtostarClientGameTest.picture(context, server, "p2-electrolyzer-close", ELECTROLYZER_VIEW);
		ProtostarClientGameTest.picture(context, server, "p2-centrifuge-close", "1.9 -59.3 2.8 27 29");
		ProtostarClientGameTest.picture(context, server, "p2-unbalanced", "-6.1 -59.3 2.8 27 29");
		ProtostarClientGameTest.picture(context, server, "jetpack-side", "40.4 -60.4 9.2 -20 3");
		refill(context, server);
		ProtostarClientGameTest.picture(context, server, "p2-fluids", FLUIDS_VIEW);
		fov(context, 50);
		spectate(server, false);
	}

	private static void fov(ClientGameTestContext context, int degrees) {
		context.runOnClient(client -> client.options.fov().set(degrees));
	}

	private static void spectate(TestServerContext server, boolean enabled) {
		server.runCommand("gamemode " + (enabled ? "spectator" : "survival") + " @a");
	}

	/** Lava and oxygen really flow from a tank to the other, and would run out between two pictures. */
	private static void refill(ClientGameTestContext context, TestServerContext server) {
		for (String[] line : new String[][] {{"-59 15", "minecraft:lava"}, {"-58 16", "protostar:oxygen"}}) {
			server.runCommand("data merge block 36 " + line[0] + " {memory:{faces:" + ALL_OUTPUT + ",tanks:[{fluid:{fluid:\"" + line[1] + "\"},amount:1296000L}]}}");
			server.runCommand("data merge block 32 " + line[0] + " {memory:{tanks:[{fluid:{fluid:\"" + line[1] + "\"},amount:300000L}]}}");
		}
		context.waitTicks(25);
	}

	private static void build(TestServerContext server) {
		server.runCommand("gamerule advance_time false");
		server.runCommand("gamerule send_command_feedback false");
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
		// A centrifuge loaded on one side only.
		server.runCommand("setblock -8 -60 5 protostar:centrifuge");
		server.runCommand("data merge block -8 -60 5 {energy:20000L,memory:{work:[1.0f,0.2f],tanks:[{fluid:{fluid:\"protostar:oxygen\"},amount:200000L}]}}");
		server.runCommand("item replace block -8 -60 5 container.0 with minecraft:raw_copper 24");
		// Three lines of pipes like steps: empty, lava, oxygen.
		server.runCommand("fill 35 -60 14 33 -60 14 protostar:fluid_pipe");
		for (String line : new String[] {"-59 15", "-58 16"}) {
			server.runCommand("setblock 36 " + line + " protostar:fluid_tank");
			server.runCommand("setblock 32 " + line + " protostar:fluid_tank");
			server.runCommand("fill 35 " + line + " 33 " + line + " protostar:fluid_pipe");
		}
		// A closed shaft, lit at the top only.
		server.runCommand("fill 18 -61 10 24 -46 16 minecraft:stone hollow");
		server.runCommand("setblock 21 -61 13 minecraft:water");
		server.runCommand("setblock 21 -48 13 protostar:hose_pump");
		server.runCommand("setblock 21 -48 11 minecraft:lantern");
		server.runCommand("data merge block 21 -48 13 {energy:10000L,memory:{work:[1.0f,0.2f,12.0f]}}");
		// Two dummies wearing a jetpack, half full, the second one crouching.
		String jetpack = "equipment:{chest:{id:\"protostar:jetpack\",count:1,components:{\"protostar:jetpack\":{fuel:324000L}}}}";
		server.runCommand("summon minecraft:mannequin 40.5 -60 12.5 {Rotation:[-70f,0f]," + jetpack + "}");
		server.runCommand("summon minecraft:mannequin 42.2 -60 12.5 {Rotation:[-70f,0f],pose:\"crouching\"," + jetpack + "}");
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
		quiet(context);
		ProtostarClientGameTest.shot(context, "jetpack-worn");
		// Without the interface, which would hide the nozzles.
		context.getInput().pressKey(options -> options.keyToggleGui);
		fov(context, 40);
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(3);
		ProtostarClientGameTest.shot(context, "jetpack-front");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(8);
		ProtostarClientGameTest.shot(context, "jetpack-crouching");
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitTicks(5);
		double ground = height(context);
		context.getInput().holdKeyFor(options -> options.keyJump, 45);
		double top = height(context);
		if (top < ground + 6) {
			throw new AssertionError("the jetpack only rose by " + (top - ground));
		}
		context.getInput().holdKey(options -> options.keyJump);
		context.waitTicks(3);
		quiet(context);
		ProtostarClientGameTest.shot(context, "jetpack-flying");
		context.getInput().releaseKey(options -> options.keyJump);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_H);
		context.waitTicks(30);
		quiet(context);
		ProtostarClientGameTest.shot(context, "jetpack-hovering");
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
		context.getInput().pressKey(options -> options.keyToggleGui);
		fov(context, 50);
	}

	/** The models of the items must look like the machines. */
	private static void items(ClientGameTestContext context, TestServerContext server) {
		for (String item : new String[] {"hose_pump", "electrolyzer", "centrifuge", "fluid_tank", "fluid_pipe", "jetpack"}) {
			server.runCommand("give @a protostar:" + item);
		}
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		quiet(context);
		ProtostarClientGameTest.shot(context, "inventory-pressure");
		context.setScreen(() -> null);
	}

	/** Without the notifications, which hide what must be looked at. */
	private static void quiet(ClientGameTestContext context) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTick();
	}

	private static double height(ClientGameTestContext context) {
		return context.computeOnClient(client -> client.player.getY());
	}
}
