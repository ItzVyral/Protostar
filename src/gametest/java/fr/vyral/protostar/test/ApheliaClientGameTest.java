package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.client.star.ApheliaSky;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.Ledger;
import fr.vyral.protostar.hole.Ledgers;
import fr.vyral.protostar.hole.WhiteHoles;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Aphélie in a real world: its land, its pillar seen from far away, and a white hole that gives back a piece of the spawn. */
@SuppressWarnings("UnstableApiUsage")
public class ApheliaClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creator -> creator.setSeed("protostar")).create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 5000");
			server.runCommand("gamemode spectator @a");
			context.runOnClient(client -> {
				client.options.renderDistance().set(14);
				client.options.simulationDistance().set(10);
				client.options.broadcastOptions();
				client.options.fov().set(70);
			});
			context.waitTicks(60);
			long eaten = server.computeOnServer(running -> meal(running.overworld()));
			BlockPos middle = server.computeOnServer(running -> Aphelia.of(running).middle());
			Protostar.LOGGER.info("Aphélie is at {}, {} things on their way", middle, eaten);
			context.waitFor(client -> middle.equals(ApheliaSky.middle()), 100);
			context.runOnClient(client -> {
				if (client.gui.hud.isHidden()) {
					client.gui.hud.toggle();
				}
			});
			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			ProtostarClientGameTest.shot(context, "aphelia-observatory");
			context.setScreen(() -> null);
			context.runOnClient(client -> client.gui.hud.toggle());

			look(context, server, middle, 700, 60, 0, 8, 100);
			ProtostarClientGameTest.shot(context, "aphelia-far-day");
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.shot(context, "aphelia-far-night");
			server.runCommand("time set 5000");
			look(context, server, middle, 150, 70, 30, 24, 260);
			ProtostarClientGameTest.shot(context, "aphelia-land-early");
			for (int turn = 0; turn < 3; turn++) {
				context.waitTicks(160);
				ProtostarClientGameTest.shot(context, "aphelia-giving-" + turn);
			}
			look(context, server, middle, 20, 6, 200, -22, 60);
			ProtostarClientGameTest.shot(context, "aphelia-below-day");
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.shot(context, "aphelia-below-night");
			server.runCommand("time set 5000");
			StarClientGameTest.quality("simple");
			context.waitTicks(5);
			ProtostarClientGameTest.shot(context, "aphelia-simple");
			StarClientGameTest.quality("auto");
			for (int left = 0; left < 60 && server.computeOnServer(ApheliaClientGameTest::waiting) > 0; left++) {
				context.waitTicks(40);
			}
			long left = server.computeOnServer(ApheliaClientGameTest::waiting);
			look(context, server, middle, 175, 95, 60, 26, 160);
			ProtostarClientGameTest.shot(context, "aphelia-after");
			look(context, server, middle, 40, 5, 100, 4, 100);
			ProtostarClientGameTest.shot(context, "aphelia-ground");
			if (left > 0) {
				throw new AssertionError(left + " things never came back");
			}
			context.runOnClient(client -> client.gui.hud.toggle());
		}
	}

	private static long waiting(net.minecraft.server.MinecraftServer server) {
		Aphelia.Mouth mouth = Aphelia.of(server).mouths().getFirst();
		Ledger ledger = Ledgers.of(mouth.hole());
		return ledger == null ? 0 : ledger.waiting();
	}

	/** The camera turns around the middle, and looks at it. */
	private static void look(ClientGameTestContext context, TestServerContext server, BlockPos middle, double away, double high, double degrees, double down, int wait) {
		double turn = Math.toRadians(degrees);
		double x = middle.getX() + 0.5 + Math.sin(turn) * away;
		double z = middle.getZ() + 0.5 - Math.cos(turn) * away;
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.1f %.1f %.1f %.1f %.1f", x, middle.getY() + high, z, degrees, down));
		context.waitTicks(wait);
	}

	/** A small piece of the spawn, with a chest, a machine and some animals. */
	private static long meal(ServerLevel level) {
		BlockPos spawn = level.getRespawnData().pos();
		BlockPos at = spawn.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()));
		for (int index = 0; index < 24; index++) {
			BlockPos pos = at.offset(index % 6 * 3 - 8, 0, index / 6 * 4 - 7);
			BlockPos top = pos.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
			if (index % 3 == 0) {
				(index % 2 == 0 ? EntityTypes.COW : EntityTypes.VILLAGER).spawn(level, top, EntitySpawnReason.COMMAND);
			} else {
				level.setBlock(top, (index % 3 == 1 ? Blocks.CHEST : fr.vyral.protostar.registry.ModBlocks.BATTERY).defaultBlockState(), Block.UPDATE_ALL);
				if (level.getBlockEntity(top) instanceof Container chest && chest.getContainerSize() > 0) {
					chest.setItem(0, new ItemStack(Items.DIAMOND, index + 1));
				}
			}
		}
		return WhiteHoles.swallow(level, at.offset(-15, -30, -15), at.offset(15, 25, 15));
	}
}
