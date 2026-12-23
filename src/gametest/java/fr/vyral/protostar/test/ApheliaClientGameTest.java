package fr.vyral.protostar.test;

import com.mojang.serialization.Lifecycle;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.AphelionShape;
import fr.vyral.protostar.aphelia.DebrisRain;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.hole.Aphelia;
import fr.vyral.protostar.hole.Ledger;
import fr.vyral.protostar.hole.Ledgers;
import fr.vyral.protostar.hole.WhiteHoles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Aphélie as a player sees it: its land, its sky, the Rift, a piece that falls, and a white hole that gives back a piece of the spawn. */
@SuppressWarnings("UnstableApiUsage")
public class ApheliaClientGameTest implements FabricClientGameTest {
	/**
	 * A world from before Aphélie: its files have never heard of it. It must open without a question, and get it. If the game showed its warning about
	 * experimental worlds, or asked for a backup, the world would never open and this would fail.
	 */
	private static void oldWorld(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			save = game.getWorldSave();
			check(game.getServer());
		}
		Path folder = save.getSaveDirectory();
		Path file = folder.resolve("data/minecraft/world_gen_settings.dat");
		try {
			CompoundTag saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
			CompoundTag dimensions = saved.getCompoundOrEmpty("data").getCompoundOrEmpty("dimensions");
			if (dimensions.size() < 3) {
				throw new AssertionError("the dimensions of a world are not written there any more: " + saved);
			}
			dimensions.remove(Aphelion.LEVEL.identifier().toString());
			NbtIo.writeCompressed(saved, file);
			Path land = folder.resolve("dimensions/protostar");
			if (Files.exists(land)) {
				try (Stream<Path> files = Files.walk(land)) {
					for (Path each : files.sorted(Comparator.reverseOrder()).toList()) {
						Files.delete(each);
					}
				}
			}
		} catch (IOException wrong) {
			throw new AssertionError(wrong);
		}
		try (TestSingleplayerContext game = save.open()) {
			check(game.getServer());
		}
	}

	private static void check(TestServerContext server) {
		server.runOnServer(running -> {
			if (running.getWorldData().worldGenSettingsLifecycle() != Lifecycle.stable()) {
				throw new AssertionError("the game calls this world experimental");
			}
			if (Aphelion.level(running) == null) {
				throw new AssertionError("Aphélie is missing");
			}
		});
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		oldWorld(context);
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
			context.runOnClient(client -> {
				client.options.enableVsync().set(false);
				client.options.framerateLimit().set(260);
				client.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			});
			context.waitTicks(40);
			String parts = System.getProperty("protostar.pictures", "");
			BlockPos rift = server.computeOnServer(running -> Rift.foot(Aphelion.level(running)));
			context.runOnClient(client -> client.gui.hud.toggle());
			server.runCommand("execute as @a at @s run protostar aphelia");
			context.waitFor(client -> client.level.dimension() == Aphelion.LEVEL, 200);
			server.runCommand("gamemode spectator @a");
			double home = Math.toDegrees(Math.atan2(-rift.getX(), rift.getZ()));
			if (parts.isEmpty() || parts.contains("land")) {
				shot(context, server, "arrival", 0, 63, 0, home + 180, -6, 400);
				shot(context, server, "arrival-home", 0, 63, 0, home, -6, 20);
				Protostar.LOGGER.info("Benchmark: {} pictures per second in the middle of the Wound, 720p", fps(context));
				double[] edge = at(rift, -300, 0);
				shot(context, server, "wound", edge[0], 150, edge[1], home, 20, 300);
				context.getInput().resizeWindow(1920, 1080);
				Protostar.LOGGER.info("Benchmark: {} pictures per second on the edge of the Wound, 1080p", fps(context));
				context.getInput().resizeWindow(1280, 720);
				double[] side = at(rift, 60, 420);
				shot(context, server, "slabs", side[0], 150, side[1], home + 150, 14, 300);
				double[] under = at(rift, 330, -260);
				shot(context, server, "below", under[0], 14, under[1], home + 60, -34, 300);
				double[] road = at(rift, 330, 4);
				shot(context, server, "road", road[0], 100, road[1], home, 16, 300);
				double[] sea = server.computeOnServer(running -> wave(Aphelion.shape(Aphelion.level(running))));
				shot(context, server, "sea", sea[0], 66, sea[1], sea[2], -2, 400);
				shot(context, server, "sea-high", sea[0], 120, sea[1], sea[2] + 40, 22, 20);
				shot(context, server, "sea-under", sea[3], 62, sea[4], sea[5], -14, 60);
			}
			if (parts.isEmpty() || parts.contains("sky")) {
				double[] near = at(rift, 1_120, 0);
				shot(context, server, "rift-near", near[0], 97, near[1], home, -18, 300);
				double[] far = at(rift, 700, 40);
				shot(context, server, "rift-far", far[0], 120, far[1], home, -4, 260);
				shot(context, server, "sky-moon", 0, 64, 0, home - 72, -30, 300);
				shot(context, server, "sky-ring", 0, 64, 0, home + 141, -34, 10);
				shot(context, server, "sky-planet", 0, 64, 0, home + 68, -18, 10);
				server.runOnServer(running -> DebrisRain.drop(Aphelion.level(running), Vec3.atCenterOf(Aphelion.MIDDLE)));
				context.waitTicks(36);
				shot(context, server, "debris-1", 0, 90, 0, home - 72, 24, 0);
				context.waitTicks(20);
				ProtostarClientGameTest.shot(context, "aphelion-debris-2");
				BlockPos fallen = server.computeOnServer(running -> DebrisRain.drop(Aphelion.level(running), new Vec3(0, 60, 120)));
				if (fallen != null) {
					context.runOnClient(client -> client.options.fov().set(110));
					shot(context, server, "debris-streak", fallen.getX(), fallen.getY() + 5, fallen.getZ() + 40.5, 180, -50, 38);
					context.runOnClient(client -> client.options.fov().set(70));
					context.waitTicks(60);
					fallen = server.computeOnServer(running -> DebrisRain.drop(Aphelion.level(running), new Vec3(0, 60, 120)));
				}
				if (fallen != null) {
					shot(context, server, "debris-shadow", fallen.getX() + 14, fallen.getY() + 12, fallen.getZ() + 0.5, 90, 38, 30);
					context.waitTicks(60);
					ProtostarClientGameTest.shot(context, "aphelion-debris-crater");
				}
			}
			if (parts.isEmpty() || parts.contains("holes")) {
				long eaten = server.computeOnServer(running -> meal(running.overworld()));
				Protostar.LOGGER.info("{} things on their way", eaten);
				shot(context, server, "hole", 10, 66, 26, -118, -26, 60);
				for (int turn = 0; turn < 3; turn++) {
					context.waitTicks(260);
					shot(context, server, "giving-" + turn, -60, 92, 60, -122, 12, 4);
				}
				for (int left = 0; left < 90 && server.computeOnServer(ApheliaClientGameTest::waiting) > 0; left++) {
					context.waitTicks(40);
				}
				shot(context, server, "after", 60, 100, -50, -60, 14, 100);
				server.runOnServer(running -> fr.vyral.protostar.hole.ScarsForTests.cut(running.overworld(), top(running.overworld(), 40)));
				server.runCommand("execute in minecraft:overworld run tp @a 0 0 0");
				BlockPos scar = server.computeOnServer(running -> Aphelia.of(running).scars().getLast().foot().pos());
				server.runCommand(String.format(java.util.Locale.ROOT, "execute in minecraft:overworld run tp @a %d %d %d 90 0", scar.getX() + 9, scar.getY() + 3, scar.getZ()));
				context.waitTicks(160);
				ProtostarClientGameTest.shot(context, "aphelion-scar");
				context.setScreen(ObservatoryScreen::new);
				context.waitTicks(10);
				ProtostarClientGameTest.shot(context, "aphelion-observatory");
				context.setScreen(() -> null);
				long left = server.computeOnServer(ApheliaClientGameTest::waiting);
				if (left > 0) {
					throw new AssertionError(left + " things never came back");
				}
			}
			context.runOnClient(client -> client.gui.hud.toggle());
		}
	}

	private static int fps(ClientGameTestContext context) {
		context.waitTicks(40);
		return context.computeOnClient(net.minecraft.client.Minecraft::getFps);
	}

	/** Along the road from the Wound to the Rift, then to its left. */
	private static double[] at(BlockPos rift, double along, double aside) {
		double away = Math.hypot(rift.getX(), rift.getZ());
		double x = rift.getX() / away;
		double z = rift.getZ() / away;
		return new double[] {x * along + z * aside, z * along - x * aside};
	}

	/** A tall wave of the closest sea: a place in front of it, which way to look, then one inside of its hollow. */
	private static double[] wave(AphelionShape shape) {
		AphelionShape.Column column = new AphelionShape.Column();
		for (int away = 480; away < 4_000; away += 20) {
			for (int step = 0; step < 90; step++) {
				double turn = step * Math.PI / 45;
				int x = (int) (Math.cos(turn) * away);
				int z = (int) (Math.sin(turn) * away);
				if (shape.sea(x, z) < 0.1) {
					continue;
				}
				shape.column(x, z, column);
				if (column.count == 2 && column.kind[1] == AphelionShape.Kind.SEA && column.low[1] - column.high[0] > 20 && column.high[1] > 98) {
					// The hollow opens to one side: the one where the sea is flat, a little further.
					for (int side = 0; side < 24; side++) {
						double look = side * Math.PI / 12;
						shape.column(x + (int) (Math.cos(look) * 70), z + (int) (Math.sin(look) * 70), column);
						if (column.count == 1 && column.high[0] < 54) {
							double yaw = Math.toDegrees(Math.atan2(Math.cos(look), -Math.sin(look)));
							return new double[] {x + Math.cos(look) * 70, z + Math.sin(look) * 70, yaw, x + Math.cos(look) * 6, z + Math.sin(look) * 6, yaw + 90};
						}
					}
				}
			}
		}
		throw new AssertionError("no wave anywhere");
	}

	private static void shot(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, double yaw, double pitch, int wait) {
		server.runCommand(String.format(java.util.Locale.ROOT, "execute in protostar:aphelion run tp @a %.1f %.1f %.1f %.1f %.1f", x, y, z, yaw, pitch));
		context.waitTicks(wait);
		ProtostarClientGameTest.shot(context, "aphelion-" + name);
	}

	private static BlockPos top(ServerLevel level, int aside) {
		BlockPos spawn = level.getRespawnData().pos().offset(aside, 0, 0);
		level.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
		return spawn.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()));
	}

	private static long waiting(net.minecraft.server.MinecraftServer server) {
		Aphelia.Mouth mouth = Aphelia.of(server).mouths().getLast();
		Ledger ledger = Ledgers.of(mouth.hole());
		return ledger == null ? 0 : ledger.waiting();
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
