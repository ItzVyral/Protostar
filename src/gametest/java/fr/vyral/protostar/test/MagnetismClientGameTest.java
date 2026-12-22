package fr.vyral.protostar.test;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.client.gadget.GloveClient;
import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.client.screen.SorterScreen;
import fr.vyral.protostar.client.screen.TabletScreen;
import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.rail.SorterBlockEntity;
import fr.vyral.protostar.remote.TabletMenu;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;

/** Rails at work, the sorter, the tablet, and a creeper really caught and thrown with the mouse. */
@SuppressWarnings("UnstableApiUsage")
public class MagnetismClientGameTest implements FabricClientGameTest {
	private static final BlockPos SORTER = new BlockPos(-3, -58, 6);
	/** The heights of the two lines of parcels. */
	private static final int[] LINES = {-60, -58};
	private static final java.util.List<net.minecraft.world.item.Item> BLOCKS = java.util.List.of(net.minecraft.world.item.Items.OAK_LOG, net.minecraft.world.item.Items.IRON_BLOCK, net.minecraft.world.item.Items.COBBLESTONE,
			net.minecraft.world.item.Items.CRAFTING_TABLE);
	private static final java.util.List<net.minecraft.world.item.Item> FLAT = java.util.List.of(net.minecraft.world.item.Items.IRON_INGOT, fr.vyral.protostar.registry.ModItems.GOLD_DUST, net.minecraft.world.item.Items.DIAMOND,
			net.minecraft.world.item.Items.APPLE);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			build(server);
			ProtostarClientGameTest.view(context, server, "0.5 -59 -0.6 0 8");
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(50));
			context.waitTicks(100);
			// Floats where the camera is put, without any hand in the way.
			server.runCommand("gamemode spectator @a");
			context.getInput().pressKey(options -> options.keyToggleGui);
			ProtostarClientGameTest.picture(context, server, "p3-factory", "0.8 -59.4 -0.6 0 6");
			ProtostarClientGameTest.picture(context, server, "p3-rails", "3.4 -59.6 3.2 38 14");
			ProtostarClientGameTest.picture(context, server, "p3-corner", "0.2 -58.2 3.8 -28 14");
			ProtostarClientGameTest.picture(context, server, "p3-ports", "4.6 -59.8 3.8 22 26");
			ProtostarClientGameTest.picture(context, server, "p3-sorter", "-2.1 -57.9 3.5 14 22");
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.picture(context, server, "p3-night", "1.5 -59.2 0.2 8 6");
			load(server);
			context.waitTicks(45);
			ProtostarClientGameTest.picture(context, server, "p3-parcels-night", "27.5 -60.2 2.4 0 0");
			server.runCommand("time set 2000");
			load(server);
			context.waitTicks(45);
			ProtostarClientGameTest.picture(context, server, "p3-parcels", "27.5 -60.2 2.4 0 0");
			ProtostarClientGameTest.picture(context, server, "p3-parcels-near", "29.6 -59.4 4.2 35 20");
			ProtostarClientGameTest.picture(context, server, "p3-sorter-ends", "39.5 -59.6 1.6 0 14");
			ProtostarClientGameTest.picture(context, server, "p3-sorter-arrows", "38.6 -59.6 3.6 32 28");
			server.runCommand("gamemode creative @a");
			context.getInput().pressKey(options -> options.keyToggleGui);
			ProtostarClientGameTest.picture(context, server, "p3-overlay", "3.12 -60 3.6 0 22");
			interfaces(context, server);
			glove(context, server);
			gloveOfAnother(context, server);
			server.runCommand("execute as @a run protostar tier 3");
			context.waitTicks(260);
			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			// It opens on the next tier: one page back.
			context.getInput().setCursorPos(209, 137);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(10);
			shot(context, "observatory-magnetism");
			context.setScreen(() -> null);
			for (String item : new String[] {"magnetic_rail 32", "resonance_sorter", "magnet 12"}) {
				server.runCommand("give @a protostar:" + item);
			}
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(10);
			shot(context, "p3-inventory");
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	/** Ore from a chest to a mill, up and over a wall, then to a sorter surrounded with chests. */
	private static void build(TestServerContext server) {
		server.runCommand("gamerule advance_time false");
		server.runCommand("gamerule send_command_feedback false");
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("time set 2000");
		server.runCommand("setblock 5 -60 6 minecraft:barrel[facing=up]");
		server.runCommand("fill 4 -60 6 3 -60 6 protostar:magnetic_rail");
		server.runCommand("setblock 2 -60 6 protostar:roller_mill");
		// The left side of the mill, seen from the front, gives its dust to the rails.
		server.runCommand("data merge block 2 -60 6 {energy:10000L,memory:{work:[1.0f,0.4f],faces:0}}");
		server.runCommand("fill 1 -60 6 1 -58 6 protostar:magnetic_rail");
		server.runCommand("fill 0 -58 6 -2 -58 6 protostar:magnetic_rail");
		server.runCommand("setblock -3 -58 6 protostar:resonance_sorter");
		server.runCommand("setblock -3 -59 6 minecraft:chest");
		server.runCommand("setblock -3 -58 7 minecraft:barrel");
		server.runCommand("setblock -4 -58 6 minecraft:chest[facing=north]");
		server.runCommand("setblock -3 -60 6 protostar:machine_casing");
		server.runCommand("setblock -4 -59 6 protostar:machine_casing");
		server.runCommand("setblock -4 -60 6 protostar:machine_casing");
		server.runCommand("setblock 0 -60 6 protostar:battery");
		server.runCommand("setblock 0 -60 7 protostar:energy_cable");
		server.runCommand("setblock 1 -60 7 protostar:energy_cable");
		server.runCommand("setblock 2 -60 7 protostar:energy_cable");
		server.runCommand("setblock 5 -60 3 protostar:coil_furnace[facing=west]");
		// Two short lines, one above the other: blocks below, flat items above.
		for (int y : LINES) {
			server.runCommand("setblock 31 " + y + " 6 minecraft:barrel");
			server.runCommand("setblock 24 " + y + " 6 minecraft:barrel");
			server.runCommand("fill 30 " + y + " 6 25 " + y + " 6 protostar:magnetic_rail");
		}
		// Two sorters with a blue and an orange end, one of them below a rail.
		for (int x : new int[] {37, 41}) {
			server.runCommand("setblock " + x + " -60 6 protostar:resonance_sorter");
			server.runCommand("setblock " + (x - 1) + " -60 6 minecraft:chest");
			server.runCommand("setblock " + (x + 1) + " -60 6 minecraft:chest");
		}
		server.runCommand("fill 41 -59 6 41 -58 6 protostar:magnetic_rail");
		server.runCommand("protostar energy 0 -60 6 70");
		server.runCommand("item replace block 5 -60 6 container.0 with minecraft:raw_iron 64");
		server.runCommand("item replace block 5 -60 6 container.1 with minecraft:raw_gold 64");
		server.runCommand("item replace block 5 -60 6 container.2 with minecraft:raw_copper 64");
		server.runCommand("item replace block -3 -59 6 container.0 with protostar:iron_dust 1");
		server.runCommand("item replace block -4 -58 6 container.0 with protostar:gold_dust 1");
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			var level = player.level();
			fr.vyral.protostar.rail.RailBlock.tune(level, new BlockPos(4, -60, 6), net.minecraft.core.Direction.EAST);
			for (int y : LINES) {
				fr.vyral.protostar.rail.RailBlock.tune(level, new BlockPos(30, y, 6), net.minecraft.core.Direction.EAST);
			}
			for (int x : new int[] {37, 41}) {
				fr.vyral.protostar.rail.RailBlock.tune(level, new BlockPos(x, -60, 6), net.minecraft.core.Direction.EAST);
				SorterBlockEntity sorter = (SorterBlockEntity) level.getBlockEntity(new BlockPos(x, -60, 6));
				sorter.setSample(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT));
			}
			// A steady show: iron and gold dust climb over the wall.
			var mill = (fr.vyral.protostar.machine.MachineBlockEntity) level.getBlockEntity(new BlockPos(2, -60, 6));
			mill.setFaces(mill.faces().with(fr.vyral.protostar.machine.RelativeSide.of(net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.WEST), fr.vyral.protostar.machine.FaceMode.OUTPUT));
			mill.setItem(1, new net.minecraft.world.item.ItemStack(fr.vyral.protostar.registry.ModItems.IRON_DUST, 64));
			mill.setItem(2, new net.minecraft.world.item.ItemStack(fr.vyral.protostar.registry.ModItems.GOLD_DUST, 64));
		});
	}

	/** Parcels of one, four or eight items, each different from the one before. */
	private static void load(TestServerContext server) {
		server.runOnServer(running -> {
			for (int y : LINES) {
				var barrel = (net.minecraft.world.Container) running.overworld().getBlockEntity(new BlockPos(31, y, 6));
				var items = y == LINES[0] ? BLOCKS : FLAT;
				for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
					barrel.setItem(slot, new net.minecraft.world.item.ItemStack(items.get(slot % items.size()), slot % 3 == 0 ? 1 : slot % 3 * 4));
				}
			}
		});
	}

	private static void interfaces(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a run tp @s -2.5 -59 3 0 10");
		server.runCommand("setblock -3 -60 3 minecraft:stone");
		open(context, server, "gui-sorter-learning", SorterScreen.class, player -> player.openMenu((SorterBlockEntity) player.level().getBlockEntity(SORTER)));
		server.runOnServer(running -> {
			SorterBlockEntity sorter = (SorterBlockEntity) running.overworld().getBlockEntity(SORTER);
			sorter.setSample(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON));
			sorter.setSample(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
			sorter.setSample(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG));
			sorter.setFamilies(true);
		});
		open(context, server, "gui-sorter", SorterScreen.class, player -> player.openMenu((SorterBlockEntity) player.level().getBlockEntity(SORTER)));

		server.runCommand("give @a protostar:link_tablet");
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			var tablet = new net.minecraft.world.item.ItemStack(fr.vyral.protostar.registry.ModItems.LINK_TABLET);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tablet);
			for (BlockPos pos : new BlockPos[] {new BlockPos(1, -60, 7), new BlockPos(5, -60, 3)}) {
				tablet.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
						new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false)));
			}
		});
		context.waitTicks(5);
		shot(context, "tablet-in-hand");
		open(context, server, "gui-tablet", TabletScreen.class, TabletMenu::open);
		// Through the real button of the list, then back.
		server.runOnServer(running -> TabletMenu.open(running.getPlayerList().getPlayers().getFirst()));
		context.waitForScreen(TabletScreen.class);
		context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, 0));
		context.waitForScreen(MachineScreen.class);
		context.waitTicks(12);
		shot(context, "gui-remote");
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(5);
	}

	private static void open(ClientGameTestContext context, TestServerContext server, String name, Class<? extends net.minecraft.client.gui.screens.Screen> screen, java.util.function.Consumer<ServerPlayer> opener) {
		server.runOnServer(running -> opener.accept(running.getPlayerList().getPlayers().getFirst()));
		context.waitForScreen(screen);
		context.waitTicks(15);
		shot(context, name);
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(4);
	}

	/** Holds the right button for real on a creeper, looks around, throws it with the left one, then lifts a chest. */
	private static void glove(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a minecraft:resistance infinite 5 true");
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, GravityGloveItem.charged()));
		server.runCommand("execute as @a run tp @s 0.5 -60 -8 180 12");
		server.runCommand("summon minecraft:creeper 0.5 -60 -13 {Tags:[\"guest\"]}");
		context.waitTicks(15);
		shot(context, "glove-ready");
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(20);
		Entity held = context.computeOnClient(client -> GloveClient.heldBy(client.player));
		if (!(held instanceof Creeper)) {
			throw new AssertionError("the creeper should be held, not " + held);
		}
		shot(context, "glove-hint");
		context.waitTicks(75);
		shot(context, "glove-creeper");
		// The game ignores the first move after it takes the mouse.
		context.getInput().moveCursor(1, 0);
		context.waitTicks(1);
		context.getInput().moveCursor(150, -60);
		context.waitTicks(3);
		shot(context, "glove-swing");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(15);
		shot(context, "glove-third-person");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(3);
		shot(context, "glove-front");
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		int slot = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
		double before = distance(context, held);
		for (int notch = 0; notch < 4; notch++) {
			context.getInput().scroll(1);
			context.waitTicks(2);
		}
		context.waitTicks(15);
		if (distance(context, held) < before + 1) {
			throw new AssertionError("the wheel should push the creeper away: " + before + " then " + distance(context, held));
		}
		if (context.computeOnClient(client -> client.player.getInventory().getSelectedSlot()) != slot) {
			throw new AssertionError("the wheel should not change the item in hand");
		}
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		shot(context, "glove-throw");
		context.waitTicks(10);
		if (distance(context, held) < 9) {
			throw new AssertionError("the creeper should be far away, not at " + distance(context, held));
		}
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		server.runCommand("kill @e[type=minecraft:creeper]");

		server.runCommand("setblock 3 -60 -12 minecraft:chest[facing=south]");
		server.runCommand("item replace block 3 -60 -12 container.0 with minecraft:diamond 5");
		server.runCommand("execute as @a run tp @s 3.5 -60 -8 180 14");
		context.waitTicks(10);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(20);
		context.getInput().moveCursor(-120, -70);
		context.waitTicks(8);
		shot(context, "glove-chest");
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(3);
		shot(context, "glove-chest-turning");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(60);
		shot(context, "glove-chest-landed");
		server.runCommand("gamemode creative @a");
	}

	/** What the others see of a player with a glove: the arm along the body, then reaching out, from all around. */
	private static void gloveOfAnother(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @a");
		context.getInput().pressKey(options -> options.keyToggleGui);
		server.runCommand("summon minecraft:creeper -10 -60 -10 {NoAI:1b}");
		server.runOnServer(running -> {
			// The number chooses a skin with wide arms: the test player has thin ones.
			var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(new java.util.UUID(0, 15), "Voisin"), false);
			ServerPlayer neighbour = new ServerPlayer(running, running.overworld(), cookie.gameProfile(), cookie.clientInformation());
			neighbour.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, GravityGloveItem.charged());
			var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
			new io.netty.channel.embedded.EmbeddedChannel(connection);
			running.getPlayerList().placeNewPlayer(connection, neighbour, cookie);
			neighbour.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			neighbour.snapTo(-5.5, -60, -10, 90, 0);
			neighbour.setYHeadRot(90);
		});
		look(context, server, "glove-neighbour-idle", -7, -60.4, -7.6, -148, 8);
		server.runOnServer(running -> neighbour(running).startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND));
		context.waitTicks(25);
		look(context, server, "glove-neighbour-side", -7.4, -60.3, -5.8, 180, 5);
		look(context, server, "glove-neighbour-front", -8.2, -60.2, -8.2, -122, 6);
		look(context, server, "glove-neighbour-back", -3.4, -59.6, -8.4, 118, 14);
		server.runOnServer(running -> {
			ServerPlayer neighbour = neighbour(running);
			fr.vyral.protostar.gadget.GravityGlove.end(neighbour);
			running.getPlayerList().remove(neighbour);
		});
		server.runCommand("kill @e[type=minecraft:creeper]");
		context.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static ServerPlayer neighbour(net.minecraft.server.MinecraftServer running) {
		return running.getPlayerList().getPlayers().getLast();
	}

	/** Moves the player of the test only, without its neighbour. */
	private static void look(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, float yaw, float pitch) {
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().connection.teleport(x, y, z, yaw, pitch));
		context.waitTicks(12);
		shot(context, name);
	}

	/** The announcements of the stars would hide the corner of every picture. */
	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		ProtostarClientGameTest.shot(context, name);
	}

	private static double distance(ClientGameTestContext context, Entity held) {
		return context.computeOnClient(client -> client.player.getEyePosition().distanceTo(held.position()));
	}
}
