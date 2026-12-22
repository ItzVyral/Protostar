package fr.vyral.protostar.test;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The plasma chamber from its ghost to its accident, and the lance fired with the real mouse. */
@SuppressWarnings("UnstableApiUsage")
public class PlasmaClientGameTest implements FabricClientGameTest {
	private static final BlockPos RADIATORS = new BlockPos(0, -59, 8);
	private static final BlockPos JACKETS = new BlockPos(8, -59, 8);
	private static final BlockPos MIXED = new BlockPos(-8, -59, 8);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 2000");
			ProtostarClientGameTest.view(context, server, "0.5 -60 0.5 0 20");
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(60));
			ghosts(context, server);
			chamber(context, server);
			interfaces(context, server);
			accident(context, server);
			lance(context, server);
			guide(context, server);
		}
	}

	private static void onChamber(TestServerContext server, BlockPos core, Consumer<PlasmaChamberBlockEntity> action) {
		server.runOnServer(running -> action.accept((PlasmaChamberBlockEntity) running.overworld().getBlockEntity(core)));
	}

	/** Keeps a chamber at one temperature for long enough to be seen. */
	private static void hold(ClientGameTestContext context, TestServerContext server, BlockPos core, float kelvin, float strain, int ticks) {
		for (int tick = 0; tick < ticks; tick += 2) {
			onChamber(server, core, chamber -> {
				chamber.setKelvin(kelvin);
				chamber.setStrain(strain);
			});
			context.waitTicks(2);
		}
	}

	// ---- Building

	private static void ghosts(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @a weapon.mainhand with protostar:plasma_core");
		ProtostarClientGameTest.view(context, server, "0.5 -60 1.5 0 24");
		context.waitTicks(10);
		shot(context, "p4-ghost-hand");
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			PlasmaChamberBlockEntity core = ChamberKit.build(level, RADIATORS, ModBlocks.RADIATOR);
			for (int x = -2; x <= 2; x++) {
				for (int z = 6; z <= 10; z++) {
					level.setBlock(new BlockPos(x, -58, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
					if (z < 8 && core != null && level.getBlockState(new BlockPos(x, -59, z)).is(ModBlocks.CHAMBER_GLASS)) {
						level.setBlock(new BlockPos(x, -59, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
					}
				}
			}
			level.setBlock(new BlockPos(2, -59, 9), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
		});
		server.runCommand("item replace entity @a weapon.mainhand with protostar:chamber_glass 20");
		ProtostarClientGameTest.view(context, server, "4.6 -58.4 1.6 34 14");
		context.waitTicks(10);
		shot(context, "p4-ghost-half");
		ProtostarClientGameTest.view(context, server, "5.9 -60 9.5 90 2");
		context.waitTicks(10);
		shot(context, "p4-obstacle");
		server.runCommand("clear @a");
	}

	// ---- Heat

	private static void chamber(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			level.setBlock(new BlockPos(2, -59, 9), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			ChamberKit.fill(ChamberKit.build(level, RADIATORS, ModBlocks.RADIATOR));
			ChamberKit.fill(ChamberKit.build(level, JACKETS, ModBlocks.WATER_JACKET));
			ChamberKit.fill(ChamberKit.build(level, MIXED, ModBlocks.THERMOPILE, ModBlocks.WATER_JACKET, ModBlocks.THERMOPILE, ModBlocks.RADIATOR));
		});
		server.runCommand("gamemode spectator @a");
		context.getInput().pressKey(options -> options.keyToggleGui);
		context.waitTicks(30);
		ProtostarClientGameTest.picture(context, server, "p4-idle", "3.9 -58.4 2.2 32 14");
		seen(context, true);
		ProtostarClientGameTest.view(context, server, "3.9 -58.4 2.2 212 14");
		context.waitTicks(2);
		seen(context, false);
		ProtostarClientGameTest.picture(context, server, "p4-crowns", "0.5 -56 -3.5 0 20");
		onChamber(server, RADIATORS, chamber -> {
			chamber.setLever(3);
			for (int lane = 0; lane < 4; lane++) {
				chamber.setItem(lane, new ItemStack(lane % 2 == 0 ? Items.RAW_IRON : Items.RAW_GOLD, 32));
			}
		});
		ProtostarClientGameTest.view(context, server, "0.5 -59.9 2.6 0 0");
		hold(context, server, RADIATORS, 1_700, 0, 40);
		shot(context, "p4-starting");
		hold(context, server, RADIATORS, 4_200, 0, 40);
		shot(context, "p4-red");
		hold(context, server, RADIATORS, 8_800, 0, 50);
		shot(context, "p4-golden-window");
		ProtostarClientGameTest.view(context, server, "3.9 -58.4 2.2 32 14");
		hold(context, server, RADIATORS, 8_800, 0, 10);
		shot(context, "p4-golden");
		ProtostarClientGameTest.view(context, server, "3.2 -54.6 4.4 38 52");
		hold(context, server, RADIATORS, 8_800, 0, 10);
		shot(context, "p4-golden-above");
		server.runCommand("time set 18000");
		for (BlockPos core : new BlockPos[] {JACKETS, MIXED}) {
			onChamber(server, core, chamber -> chamber.setLever(4));
		}
		ProtostarClientGameTest.view(context, server, "3.9 -58.4 2.2 32 14");
		hold(context, server, RADIATORS, 8_800, 0, 20);
		shot(context, "p4-night");
		ProtostarClientGameTest.view(context, server, "0.5 -56 -3.5 0 20");
		for (int tick = 0; tick < 40; tick += 2) {
			for (BlockPos core : new BlockPos[] {RADIATORS, JACKETS, MIXED}) {
				onChamber(server, core, chamber -> chamber.setKelvin(9_500));
			}
			context.waitTicks(2);
		}
		shot(context, "p4-crowns-night");
		ProtostarClientGameTest.view(context, server, "6 -54 -32 -8 6");
		context.waitTicks(4);
		shot(context, "p4-night-far");
		ProtostarClientGameTest.view(context, server, "2.3 -60.1 4.4 34 4");
		hold(context, server, RADIATORS, 8_800, 0, 8);
		shot(context, "p4-window-night");
		helium(context, server);
		server.runCommand("time set 2000");
	}

	/** Whether the game takes the trouble to draw the plasma: not when the player turns their back on it. */
	private static void seen(ClientGameTestContext context, boolean expected) {
		boolean drawn = context.computeOnClient(client -> {
			PlasmaChamberBlockEntity chamber = (PlasmaChamberBlockEntity) client.level.getBlockEntity(RADIATORS);
			return client.getBlockEntityRenderDispatcher().getRenderer(chamber).shouldRender(chamber, client.gameRenderer.mainCamera().position());
		});
		if (drawn != expected) {
			throw new AssertionError("chamber drawn: " + drawn + ", expected: " + expected);
		}
	}

	private static void interfaces(ClientGameTestContext context, TestServerContext server) {
		context.getInput().pressKey(options -> options.keyToggleGui);
		server.runCommand("gamemode creative @a");
		ProtostarClientGameTest.view(context, server, "0.5 -60 3.4 0 10");
		onChamber(server, RADIATORS, chamber -> {
			for (int lane = 0; lane < 4; lane++) {
				chamber.setItem(lane + 4, new ItemStack(lane % 2 == 0 ? Items.IRON_INGOT : Items.GOLD_INGOT, 16 + lane * 4));
			}
		});
		hold(context, server, RADIATORS, 9_050, 0, 20);
		shot(context, "p4-overlay");
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.openMenu((PlasmaChamberBlockEntity) player.level().getBlockEntity(RADIATORS));
		});
		context.waitForScreen(MachineScreen.class);
		hold(context, server, RADIATORS, 9_050, 0, 30);
		shot(context, "p4-gui");
		// The lever, moved by a click like the player's.
		context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, MachineMenu.OWN_BUTTONS + 4));
		hold(context, server, RADIATORS, 11_300, 0.42F, 30);
		shot(context, "p4-gui-alarm");
		// The two messages take turns, two seconds each.
		hold(context, server, RADIATORS, 11_300, 0.42F, 40);
		shot(context, "p4-gui-alarm-advice");
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(3);
	}

	private static void accident(ClientGameTestContext context, TestServerContext server) {
		context.getInput().pressKey(options -> options.keyToggleGui);
		ProtostarClientGameTest.view(context, server, "0.5 -60 1.6 0 2");
		hold(context, server, RADIATORS, 11_400, 0.7F, 40);
		shot(context, "p4-overheating");
		hold(context, server, RADIATORS, 11_400, 0.93F, 30);
		shot(context, "p4-thread");
		server.runCommand("gamemode spectator @a");
		ProtostarClientGameTest.view(context, server, "7.5 -55 0 42 22");
		hold(context, server, RADIATORS, 11_400, 0.999F, 4);
		for (int frame = 0; frame < 5; frame++) {
			context.waitTicks(5);
			shot(context, "p4-burst-" + frame);
		}
		context.waitTicks(80);
		shot(context, "p4-after");
		context.getInput().pressKey(options -> options.keyToggleGui);
		// The flash belongs to the interface, which the other pictures hide.
		ProtostarClientGameTest.view(context, server, "-13.5 -58.4 0 0 6");
		hold(context, server, JACKETS, 11_400, 0.999F, 4);
		for (int frame = 0; frame < 4; frame++) {
			shot(context, "p4-flash-" + frame);
			context.waitTicks(2);
		}
	}

	/** What fusion leaves behind, on its way to a tank. */
	private static void helium(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 2000");
		server.runCommand("setblock 14 -60 3 protostar:fluid_tank");
		server.runCommand("setblock 18 -60 3 protostar:fluid_tank");
		server.runCommand("fill 15 -60 3 17 -60 3 protostar:fluid_pipe");
		server.runCommand("data merge block 14 -60 3 {memory:{faces:128,tanks:[{fluid:{fluid:\"protostar:helium\"},amount:1200000L}]}}");
		ProtostarClientGameTest.view(context, server, "16.5 -59.6 0.4 0 18");
		context.waitTicks(40);
		shot(context, "p4-helium");
		server.runCommand("fill 14 -60 3 18 -60 3 minecraft:air");
	}

	// ---- Lance

	private static void lance(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("fill -30 -60 0 -30 -56 8 minecraft:stone");
		server.runCommand("setblock -30 -59 4 minecraft:iron_ore");
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND, PlasmaLanceItem.charged()));
		ProtostarClientGameTest.view(context, server, "-24.5 -60 4.5 90 -3");
		context.waitTicks(20);
		shot(context, "p4-lance-ready");
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(6);
		shot(context, "p4-lance-cold");
		context.waitTicks(24);
		// Cuts a slit in the wall, by turning the head like a player.
		for (int step = 0; step < 24; step++) {
			context.getInput().moveCursor(-9, 0);
			context.waitTicks(4);
			if (step == 19) {
				shot(context, "p4-lance-hot");
			}
		}
		context.waitTicks(20);
		shot(context, "p4-lance-locked");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		boolean holes = server.computeOnServer(running -> running.overworld().getBlockState(new BlockPos(-30, -59, 4)).isAir());
		if (!holes) {
			throw new AssertionError("the lance should have gone through the wall");
		}
		context.waitTicks(80);
		lanceOfAnother(context, server);
	}

	/** What the others see: a neighbour cutting the wall, from the side and from the front. */
	private static void lanceOfAnother(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @a");
		context.getInput().pressKey(options -> options.keyToggleGui);
		server.runOnServer(running -> {
			var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(new java.util.UUID(0, 15), "Voisin"), false);
			ServerPlayer neighbour = new ServerPlayer(running, running.overworld(), cookie.gameProfile(), cookie.clientInformation());
			neighbour.setItemInHand(InteractionHand.MAIN_HAND, PlasmaLanceItem.charged());
			var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
			new io.netty.channel.embedded.EmbeddedChannel(connection);
			running.getPlayerList().placeNewPlayer(connection, neighbour, cookie);
			neighbour.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			neighbour.snapTo(-24.5, -60, 6.5, 90, -20);
			neighbour.setYHeadRot(90);
		});
		look(context, server, "p4-lance-neighbour-idle", -26.6, -60.2, 4, -40, 6);
		server.runOnServer(running -> running.getPlayerList().getPlayers().getLast().startUsingItem(InteractionHand.MAIN_HAND));
		look(context, server, "p4-lance-neighbour-side", -26.5, -60.2, 2.6, -15, 0);
		look(context, server, "p4-lance-neighbour-back", -21.6, -59.4, 8.6, 118, 6);
		for (int pitch : new int[] {-89, 89}) {
			server.runOnServer(running -> running.getPlayerList().getPlayers().getLast().setXRot(pitch));
			look(context, server, pitch < 0 ? "p4-lance-neighbour-up" : "p4-lance-neighbour-down", -26.5, -60.2, 2.6, -28, 0);
		}
		server.runOnServer(running -> {
			ServerPlayer neighbour = running.getPlayerList().getPlayers().getLast();
			fr.vyral.protostar.gadget.PlasmaLance.end(neighbour);
			running.getPlayerList().remove(neighbour);
		});
		server.runCommand("gamemode creative @a");
		context.getInput().pressKey(options -> options.keyToggleGui);
	}

	/** Moves the player of the test only, without its neighbour. */
	private static void look(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, float yaw, float pitch) {
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().connection.teleport(x, y, z, yaw, pitch));
		context.waitTicks(8);
		shot(context, name);
	}

	/** The announcements of the stars would hide the corner of every picture. */
	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		ProtostarClientGameTest.shot(context, name);
	}

	private static void guide(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a run protostar tier 3");
		context.waitTicks(60);
		context.setScreen(ObservatoryScreen::new);
		context.waitTicks(10);
		shot(context, "observatory-plasma");
		server.runCommand("advancement grant @a only protostar:plasma/core");
		server.runCommand("advancement grant @a only protostar:plasma/port");
		context.waitTicks(20);
		context.setScreen(ObservatoryScreen::new);
		context.waitTicks(10);
		context.getInput().setCursorPos(379, 257);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
		shot(context, "observatory-blueprint");
		context.getInput().setCursorPos(950, 520);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
		shot(context, "p4-blueprint");
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(5);
		shot(context, "p4-blueprint-layer");
		context.setScreen(() -> null);
		for (String item : new String[] {"plasma_core", "chamber_port 6", "confinement_coil 8", "chamber_glass 20", "radiator 4", "water_jacket 4", "thermopile 4", "empty_ampoule 2", "plasma_ampoule", "machine_casing 8"}) {
			server.runCommand("give @a protostar:" + item);
		}
		server.runCommand("gamemode survival @a");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		shot(context, "p4-inventory");
		context.setScreen(() -> null);
		context.waitTicks(2);
	}
}
