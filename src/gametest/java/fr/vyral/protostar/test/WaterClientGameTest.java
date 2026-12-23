package fr.vyral.protostar.test;

import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.OutfallBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.water.Slicks;
import fr.vyral.protostar.water.Sparks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** A pond that an outfall spoils, the same pond on fire at night, and an electrolyzer that is about to blow. */
@SuppressWarnings("UnstableApiUsage")
public class WaterClientGameTest implements FabricClientGameTest {
	private static final int SURFACE = -61;
	private static final BlockPos GRILLE = new BlockPos(-9, SURFACE, 3);
	private static final BlockPos SPLITTER = new BlockPos(-14, -60, -20);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> lake(running.overworld()));
			for (String tree : new String[] {"17 8", "-6 18", "12 -15", "19 -4", "-17 12"}) {
				server.runCommand("place feature minecraft:oak " + tree.replace(" ", " -60 "));
			}
			server.runCommand("summon minecraft:cod 4 -61 2");
			server.runCommand("summon minecraft:cod 5 -61 3");
			ProtostarClientGameTest.view(context, server, "2 -48 22 180 38");
			game.getConnection().waitForChunksRender();
			context.waitTicks(60);
			context.getInput().pressKey(options -> options.keyToggleGui);
			server.runOnServer(running -> spoil(running.overworld(), 330));
			context.waitTicks(40);
			ProtostarClientGameTest.picture(context, server, "w-pond", "6 -51 19 160 32");
			ProtostarClientGameTest.picture(context, server, "w-shore", "-15 -58.6 9 -128 20");
			ProtostarClientGameTest.picture(context, server, "w-outfall", "-6.2 -61.2 6.6 134 2");
			context.getInput().pressKey(options -> options.keyToggleGui);
			gui(context, server, "gui-outfall", GRILLE);
			context.getInput().pressKey(options -> options.keyToggleGui);

			// The wave, seen from the bank where it did not start.
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.view(context, server, "9 -53.5 17 152 27");
			server.runOnServer(running -> Sparks.blast(running.overworld(), GRILLE.above()));
			for (int moment = 1; moment <= 5; moment++) {
				context.waitTicks(14);
				ProtostarClientGameTest.shot(context, "w-fire-" + moment);
			}
			ProtostarClientGameTest.view(context, server, "-9 -59.4 11 -110 6");
			ProtostarClientGameTest.shot(context, "w-fire-low");
			context.waitTicks(160);
			ProtostarClientGameTest.picture(context, server, "w-clean-again", "6 -51 19 160 32");

			server.runCommand("time set 13200");
			server.runOnServer(running -> splitter(running.overworld()));
			ProtostarClientGameTest.view(context, server, "-11.4 -58.9 -23.4 40 16");
			context.waitTicks(30);
			ProtostarClientGameTest.shot(context, "w-pressure");
			context.getInput().pressKey(options -> options.keyToggleGui);
			gui(context, server, "gui-electrolyzer-pressure", SPLITTER);
			context.getInput().pressKey(options -> options.keyToggleGui);
			server.runOnServer(running -> ((ElectrolyzerBlockEntity) running.overworld().getBlockEntity(SPLITTER)).setPressure(1));
			ProtostarClientGameTest.view(context, server, "-11.4 -58.9 -23.4 40 16");
			context.waitTicks(30);
			for (int moment = 1; moment <= 3; moment++) {
				context.waitTicks(4);
				ProtostarClientGameTest.shot(context, "w-alarm-" + moment);
			}
			context.waitFor(client -> client.level.getBlockEntity(SPLITTER) instanceof MachineBlockEntity machine && machine.visual().status() == fr.vyral.protostar.machine.MachineStatus.CHOKED, 400);
			context.waitTicks(3);
			ProtostarClientGameTest.shot(context, "w-blast-1");
			context.waitTicks(4);
			ProtostarClientGameTest.shot(context, "w-blast-2");
			context.waitTicks(60);
			context.getInput().pressKey(options -> options.keyToggleGui);
			gui(context, server, "gui-centrifuge-wash", SPLITTER.offset(-3, 0, 0));
			server.runCommand("execute as @a run protostar tier 1");
			for (String star : new String[] {"tank", "pipe", "pump", "electrolyzer", "hydrogen"}) {
				server.runCommand("advancement grant @a only protostar:pressure/" + star);
			}
			context.waitTicks(40);
			context.setScreen(ObservatoryScreen::new);
			context.waitTicks(10);
			ProtostarClientGameTest.shot(context, "observatory-outfall");
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	private static void gui(ClientGameTestContext context, TestServerContext server, String name, BlockPos pos) {
		server.runCommand("gamemode creative @a");
		server.runCommand("execute as @a run tp @s " + (pos.getX() + 0.5) + " " + (pos.getY() + 2) + " " + (pos.getZ() + 0.5) + " 0 60");
		context.waitTicks(3);
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.openMenu((MachineBlockEntity) player.level().getBlockEntity(pos));
		});
		context.waitForScreen(MachineScreen.class);
		context.waitTicks(15);
		ProtostarClientGameTest.shot(context, name);
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(3);
		server.runCommand("gamemode spectator @a");
	}

	/** A lake with bays, some plants, and a small factory on its bank. */
	private static void lake(ServerLevel level) {
		for (int x = -20; x <= 20; x++) {
			for (int z = -18; z <= 18; z++) {
				double angle = Math.atan2(z, x);
				double bank = 12.5 + 1.8 * Math.sin(3 * angle) + 1.3 * Math.cos(5 * angle + 1);
				double distance = Math.hypot(x, z);
				BlockPos top = new BlockPos(x, SURFACE, z);
				if (distance < bank) {
					level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
					level.setBlockAndUpdate(top.below(), distance < bank - 2 ? Blocks.WATER.defaultBlockState() : Blocks.SAND.defaultBlockState());
					level.setBlockAndUpdate(top.below(2), Blocks.SAND.defaultBlockState());
				} else if (distance < bank + 1.4) {
					level.setBlockAndUpdate(top, Math.floorMod(x * 7 + z * 3, 5) < 2 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.SAND.defaultBlockState());
					if (Math.floorMod(x * 5 + z * 11, 7) == 0) {
						level.setBlockAndUpdate(top.above(), Blocks.SUGAR_CANE.defaultBlockState());
					}
				} else if (Math.floorMod(x * 13 + z * 7, 6) == 0) {
					level.setBlockAndUpdate(top.above(), Blocks.SHORT_GRASS.defaultBlockState());
				}
			}
		}
		for (int[] lily : new int[][] {{3, 7}, {5, 8}, {4, 5}, {-3, -8}, {7, -4}}) {
			level.setBlockAndUpdate(new BlockPos(lily[0], SURFACE + 1, lily[1]), Blocks.LILY_PAD.defaultBlockState());
		}
		level.setBlockAndUpdate(GRILLE, ModBlocks.OUTFALL.defaultBlockState());
		for (int x = GRILLE.getX(); x >= -16; x--) {
			level.setBlockAndUpdate(new BlockPos(x, SURFACE + 1, GRILLE.getZ()), ModBlocks.FLUID_PIPE.defaultBlockState());
		}
		for (int row = 0; row < 3; row++) {
			BlockPos tank = new BlockPos(-17, SURFACE + 1, GRILLE.getZ() - 1 + row);
			level.setBlockAndUpdate(tank, ModBlocks.FLUID_TANK.defaultBlockState());
			((MachineBlockEntity) level.getBlockEntity(tank)).tanks().getFirst().produce(FluidVariant.of(ModFluids.HYDROGEN), 16 * FluidConstants.BUCKET);
		}
		((OutfallBlockEntity) level.getBlockEntity(GRILLE)).setStep(0);
	}

	private static void spoil(ServerLevel level, int blocks) {
		for (int guard = 0; Slicks.of(level).size() < blocks && guard < 5_000; guard++) {
			Slicks.of(level).release(level, GRILLE, FluidConstants.BUCKET);
		}
	}

	private static void splitter(ServerLevel level) {
		level.setBlockAndUpdate(SPLITTER, ModBlocks.ELECTROLYZER.defaultBlockState());
		level.setBlockAndUpdate(SPLITTER.east(), ModBlocks.FLUID_PIPE.defaultBlockState());
		level.setBlockAndUpdate(SPLITTER.east(2), ModBlocks.FLUID_PIPE.defaultBlockState());
		ElectrolyzerBlockEntity machine = (ElectrolyzerBlockEntity) level.getBlockEntity(SPLITTER);
		machine.energy().setAmount(20_000);
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(FluidVariant.of(ModFluids.CONTAMINATED_WATER), 4 * FluidConstants.BUCKET);
		machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), 2 * FluidConstants.BUCKET);
		machine.setPressure(0.6F);
		BlockPos washer = SPLITTER.offset(-3, 0, 0);
		level.setBlockAndUpdate(washer, ModBlocks.CENTRIFUGE.defaultBlockState());
		MachineBlockEntity centrifuge = (MachineBlockEntity) level.getBlockEntity(washer);
		centrifuge.energy().setAmount(20_000);
		centrifuge.tanks().get(1).produce(FluidVariant.of(ModFluids.CONTAMINATED_WATER), 4 * FluidConstants.BUCKET);
	}
}
