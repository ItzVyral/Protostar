package fr.vyral.protostar.test;

import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Tanks and batteries that join: one glass, one surface, one wall of light. */
@SuppressWarnings("UnstableApiUsage")
public class BankClientGameTest implements FabricClientGameTest {
	private static final int GROUND = -60;

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> build(running.overworld()));
			ProtostarClientGameTest.view(context, server, "1 -57 -5.5 -8 16");
			game.getConnection().waitForChunksRender();
			context.waitTicks(80);
			context.getInput().pressKey(options -> options.keyToggleGui);
			ProtostarClientGameTest.picture(context, server, "b-all", "1 -56.5 -6.5 0 16");
			ProtostarClientGameTest.picture(context, server, "b-cube", "-6.6 -57.6 -1.6 -35 24");
			ProtostarClientGameTest.picture(context, server, "b-hydrogen", "5.4 -58.2 -0.8 -28 24");
			ProtostarClientGameTest.picture(context, server, "b-two", "9.8 -58.8 -1.4 -20 20");
			server.runCommand("time set 18000");
			context.waitTicks(20);
			ProtostarClientGameTest.picture(context, server, "b-wall-night", "1.2 -58.6 -3.2 0 6");
			server.runCommand("time set 2500");
			context.getInput().pressKey(options -> options.keyToggleGui);
			gui(context, server, "gui-bank-tanks", new BlockPos(-5, GROUND, 2));
			gui(context, server, "gui-bank-batteries", new BlockPos(1, GROUND, 4));
			context.waitTicks(2);
		}
	}

	private static void gui(ClientGameTestContext context, TestServerContext server, String name, BlockPos pos) {
		server.runCommand("gamemode creative @a");
		server.runCommand("execute as @a run tp @s " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() - 2.5) + " 0 10");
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
	}

	private static MachineBlockEntity put(ServerLevel level, Block block, int x, int y, int z) {
		BlockPos pos = new BlockPos(x, GROUND + y, z);
		BlockState state = block.defaultBlockState().setValue(fr.vyral.protostar.machine.MachineBlock.FACING, Direction.NORTH);
		level.setBlockAndUpdate(pos, state);
		return (MachineBlockEntity) level.getBlockEntity(pos);
	}

	private static void fill(MachineBlockEntity tank, Fluid fluid, double part) {
		tank.tanks().getFirst().produce(FluidVariant.of(fluid), (long) (16 * FluidConstants.BUCKET * part));
	}

	private static void build(ServerLevel level) {
		// A cube of water, half full.
		for (int x = 0; x < 3; x++) {
			for (int y = 0; y < 3; y++) {
				for (int z = 0; z < 3; z++) {
					fill(put(level, ModBlocks.FLUID_TANK, -5 + x, y, 2 + z), Fluids.WATER, 0.5);
				}
			}
		}
		// A wall of batteries, at sixty out of a hundred, with a pillar that stands out.
		for (int x = 0; x < 4; x++) {
			for (int y = 0; y < 3; y++) {
				MachineBlockEntity battery = put(level, ModBlocks.BATTERY, x, y, 4);
				battery.energy().setAmount(120_000);
			}
		}
		put(level, ModBlocks.BATTERY, 0, 0, 3).energy().setAmount(120_000);
		// A corner of hydrogen, two high on one side.
		for (int[] place : new int[][] {{6, 0, 2}, {7, 0, 2}, {8, 0, 2}, {8, 0, 3}, {8, 0, 4}, {6, 1, 2}}) {
			fill(put(level, ModBlocks.FLUID_TANK, place[0], place[1], place[2]), ModFluids.HYDROGEN, 0.7);
		}
		// Two contents side by side, and one alone.
		fill(put(level, ModBlocks.FLUID_TANK, 11, 0, 2), Fluids.WATER, 0.6);
		fill(put(level, ModBlocks.FLUID_TANK, 12, 0, 2), Fluids.LAVA, 0.6);
		fill(put(level, ModBlocks.FLUID_TANK, 14, 0, 2), ModFluids.OXYGEN, 0.8);
		put(level, ModBlocks.BATTERY, 16, 0, 2).energy().setAmount(140_000);
	}
}
