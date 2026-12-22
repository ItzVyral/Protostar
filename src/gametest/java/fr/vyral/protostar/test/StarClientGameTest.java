package fr.vyral.protostar.test;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarView;
import java.lang.reflect.Field;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The look of the stars, from views that no anchor stands behind: near and far, by day and by night, and every phase. */
@SuppressWarnings("UnstableApiUsage")
public class StarClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String NEAR = "8.5 -60 -20.5 22 -39";
	private static final String AROUND = "-24.5 -56 -30.5 -38 -12";

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 2000");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> landscape(running.overworld()));
			// The mark of an anchor, without the anchor itself: it would say that it holds no star.
			server.runOnServer(running -> {
				running.overworld().setBlock(ANCHOR, fr.vyral.protostar.registry.ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_CLIENTS);
				running.overworld().removeBlockEntity(ANCHOR);
			});
			ProtostarClientGameTest.view(context, server, NEAR);
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(70));
			context.getInput().pressKey(options -> options.keyToggleGui);
			looks(context, server);
			ignition(context, server);
			accident(context, server);
			plainModes(context, server);
			quality("auto");
		}
	}

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 18000");
		ProtostarClientGameTest.picture(context, server, "p5-base-without", AROUND);
		show(server, 14, 3_300, 0.9F, StarPhase.BURNING);
		picture(context, server, "p5-proto-night-near", NEAR);
		picture(context, server, "p5-proto-night", AROUND);
		show(server, 55, 7_600, 1, StarPhase.BURNING);
		picture(context, server, "p5-dwarf-night-near", NEAR);
		picture(context, server, "p5-dwarf-night", AROUND);
		picture(context, server, "p5-dwarf-under", "0.5 -60 -4.5 0 -80");
		picture(context, server, "p5-dwarf-roof", "8.5 -60 9.5 160 -8");
		picture(context, server, "p5-dwarf-night-100", "-70.5 -56 -70.5 -45 -8");
		picture(context, server, "p5-dwarf-night-300", "0.5 -40 -300.5 0 -2");
		server.runCommand("time set 13200");
		context.waitTicks(20);
		picture(context, server, "p5-dwarf-dusk", AROUND);
		server.runCommand("time set 6000");
		context.waitTicks(20);
		picture(context, server, "p5-dwarf-day-near", NEAR);
		picture(context, server, "p5-dwarf-day", AROUND);
		show(server, 14, 3_300, 0.9F, StarPhase.BURNING);
		picture(context, server, "p5-proto-day-near", NEAR);
		server.runCommand("time set 18000");
		show(server, 55, 7_300, 1, StarPhase.BURNING);
		context.waitTicks(20);
		ProtostarClientGameTest.view(context, server, NEAR);
		eat(server, StarFood.Show.SMOTHER);
		context.waitTicks(20);
		shot(context, "p5-iron");
		context.waitTicks(150);
		eat(server, StarFood.Show.CREEPER);
		context.waitTicks(42);
		shot(context, "p5-creeper");
		show(server, 55, 7_300, 0.05F, StarPhase.BURNING);
		context.waitTicks(40);
		picture(context, server, "p5-slipping", NEAR);
	}

	private static void ignition(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(running -> StarIndex.remove(running.overworld(), ANCHOR));
		context.waitTicks(5);
		for (int age : new int[] {90, 190, 330, 441, 480, 530}) {
			start(server, StarPhase.IGNITING, age - 3);
			context.waitTicks(3);
			shot(context, "p5-ignition-" + age);
		}
		start(server, StarPhase.IGNITING, Ignition.BIRTH - 1);
		context.waitTicks(2);
		start(server, StarPhase.BURNING, 0);
		context.waitTicks(3);
		shot(context, "p5-ignition-563");
		context.waitTicks(9);
		shot(context, "p5-ignition-572");
		context.waitTicks(18);
		shot(context, "p5-ignition-590");
		context.waitTicks(50);
		shot(context, "p5-ignition-640");
		context.waitTicks(160);
		shot(context, "p5-ignition-800");
	}

	private static void accident(ClientGameTestContext context, TestServerContext server) {
		show(server, 60, 7_800, 0, StarPhase.ALARM);
		context.waitTicks(30);
		shot(context, "p5-alarm");
		for (int age : new int[] {60, 130, 156}) {
			start(server, StarPhase.COLLAPSING, age - 3);
			context.waitTicks(3);
			shot(context, "p5-collapse-" + age);
		}
		start(server, StarPhase.BURST, 0);
		context.waitTicks(4);
		shot(context, "p5-burst");
		start(server, StarPhase.FADING, 50);
		context.waitTicks(3);
		shot(context, "p5-fading");
	}

	private static void plainModes(ClientGameTestContext context, TestServerContext server) {
		quality("simple");
		show(server, 55, 7_600, 1, StarPhase.BURNING);
		context.waitTicks(20);
		picture(context, server, "p5-simple-dwarf", NEAR);
		show(server, 14, 3_300, 1, StarPhase.BURNING);
		context.waitTicks(20);
		shot(context, "p5-simple-proto");
		start(server, StarPhase.IGNITING, 460);
		context.waitTicks(3);
		shot(context, "p5-simple-ignition");
		quality("full");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		show(server, 55, 7_600, 1, StarPhase.BURNING);
		context.waitTicks(40);
		shot(context, "p5-fabulous");
		start(server, StarPhase.IGNITING, 460);
		context.waitTicks(3);
		shot(context, "p5-fabulous-ignition");
		quality("simple");
		show(server, 55, 7_600, 1, StarPhase.BURNING);
		context.waitTicks(10);
		shot(context, "p5-fabulous-simple");
		context.runOnClient(client -> client.options.improvedTransparency().set(false));
		context.waitTicks(10);
	}

	static void quality(String quality) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField("starQuality");
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), quality);
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	private static void show(TestServerContext server, float mass, float kelvin, float stability, StarPhase phase) {
		server.runOnServer(running -> put(running.overworld(), mass, kelvin, stability, phase, running.overworld().getGameTime()));
	}

	private static void start(TestServerContext server, StarPhase phase, int age) {
		server.runOnServer(running -> {
			boolean young = phase == StarPhase.IGNITING || phase == StarPhase.BURNING;
			put(running.overworld(), young ? 12 : 60, young ? 3_200 : 7_800, young ? 0.6F : 0, phase, running.overworld().getGameTime() - age);
		});
	}

	private static void put(ServerLevel level, float mass, float kelvin, float stability, StarPhase phase, long since) {
		StarIndex.put(level, new StarView(ANCHOR, "", kelvin > 5_000 ? StarStage.YELLOW_DWARF : StarStage.PROTOSTAR, mass, kelvin, stability, phase, since, 417, StarView.ALL_PYLONS, 0, false));
	}

	private static void eat(TestServerContext server, StarFood.Show show) {
		server.runOnServer(running -> StarIndex.tell(running.overworld(), new StarPayloads.Ate(ANCHOR, show, new Vec3(0.2, -0.7, -0.6))));
	}

	/** Grass, a wood, a pond and a small house, so that the light has something to fall on. */
	private static void landscape(ServerLevel level) {
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			BlockPos foot = ANCHOR.offset(Pylons.FEET.get(pylon));
			for (int y = 0; y < Pylons.HEIGHT; y++) {
				set(level, foot.above(y), y % 3 == 1 ? fr.vyral.protostar.registry.ModBlocks.CONFINEMENT_COIL.defaultBlockState() : fr.vyral.protostar.registry.ModBlocks.MACHINE_CASING.defaultBlockState());
			}
		}
		for (int x = 6; x <= 11; x++) {
			for (int z = 3; z <= 8; z++) {
				boolean wall = x == 6 || x == 11 || z == 3 || z == 8;
				for (int y = 0; y < 4 && wall; y++) {
					set(level, new BlockPos(x, -60 + y, z), y == 1 && (x + z) % 2 == 0 ? Blocks.GLASS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
				set(level, new BlockPos(x, -56, z), Blocks.DEEPSLATE_TILES.defaultBlockState());
			}
		}
		for (int x = -12; x <= -5; x++) {
			for (int z = 2; z <= 9; z++) {
				set(level, new BlockPos(x, -61, z), Blocks.WATER.defaultBlockState());
			}
		}
		for (int tree = 0; tree < 26; tree++) {
			int x = tree * 37 % 90 - 45;
			int z = 24 + tree * 53 % 50;
			int height = 4 + tree % 3;
			for (int y = 0; y < height; y++) {
				set(level, new BlockPos(x, -60 + y, z), Blocks.OAK_LOG.defaultBlockState());
			}
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					for (int dy = 0; dy < 3; dy++) {
						if (Math.abs(dx) + Math.abs(dz) + dy < 5 && (dx != 0 || dz != 0 || dy > 0)) {
							set(level, new BlockPos(x + dx, -61 + height + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState());
						}
					}
				}
			}
		}
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(4);
		shot(context, name);
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		ProtostarClientGameTest.shot(context, name);
	}
}
