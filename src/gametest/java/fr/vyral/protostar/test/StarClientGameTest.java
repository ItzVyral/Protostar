package fr.vyral.protostar.test;

import fr.vyral.protostar.client.star.StarRenderer;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarState;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The look of a star, over its real ring: near and far, by day and by night, in every phase and in every mode of the game. */
@SuppressWarnings("UnstableApiUsage")
public class StarClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String NEAR = "8.5 -60 -20.5 22 -39";
	private static final String AROUND = "-24.5 -56 -30.5 -38 -12";

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		TestWorldSave world;
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 2000");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> landscape(running.overworld(), -60));
			server.runCommand("protostar star 0 -60 0 build");
			ProtostarClientGameTest.view(context, server, NEAR);
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(70));
			context.getInput().pressKey(options -> options.keyToggleGui);
			looks(context, server);
			ignition(context, server);
			accident(context, server);
			withoutFlashes(context, server);
			plainModes(context, server);
			world = game.getWorldSave();
		}
		// The game was left in the middle of an ignition: it must go on by itself, and be seen at once.
		try (TestSingleplayerContext game = world.open()) {
			TestServerContext server = game.getServer();
			game.getConnection().waitForChunksRender();
			context.waitTicks(180);
			onAnchor(server, anchor -> {
				if (anchor.star() == null || anchor.star().phase() != StarPhase.BURNING) {
					throw new AssertionError("the ignition should have gone on after the reload, the anchor says " + anchor.status());
				}
			});
			quality("full");
			context.waitTicks(20);
			shot(context, "p5-after-reload", true);
			fastGraphics(context, server);
		}
	}

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 18000");
		ProtostarClientGameTest.picture(context, server, "p5-base-without", AROUND);
		show(server, 14, 3_300, 0.9F);
		picture(context, server, "p5-proto-night-near", NEAR);
		picture(context, server, "p5-proto-night", AROUND);
		show(server, 55, 7_600, 1);
		picture(context, server, "p5-dwarf-night-near", NEAR);
		picture(context, server, "p5-dwarf-night", AROUND);
		// The one of the README: the star, its ring and the land it lights.
		picture(context, server, "p5-portrait", "-10.6 -59 -26.3 -23 -20");
		picture(context, server, "p5-dwarf-under", "0.5 -60 -4.5 0 -80");
		ProtostarClientGameTest.picture(context, server, "p5-dwarf-roof", "13.3 -60 6.3 114 -52");
		picture(context, server, "p5-dwarf-night-100", "-70.5 -56 -70.5 -45 -8");
		picture(context, server, "p5-dwarf-night-300", "0.5 -40 -300.5 0 -2");
		server.runCommand("time set 13200");
		context.waitTicks(20);
		picture(context, server, "p5-dwarf-dusk", AROUND);
		server.runCommand("time set 6000");
		context.waitTicks(20);
		picture(context, server, "p5-dwarf-day-near", NEAR);
		picture(context, server, "p5-dwarf-day", AROUND);
		show(server, 14, 3_300, 0.9F);
		picture(context, server, "p5-proto-day-near", NEAR);
		server.runCommand("time set 18000");
		show(server, 55, 7_300, 1);
		context.waitTicks(20);
		ProtostarClientGameTest.view(context, server, NEAR);
		eat(server, StarFood.Show.SMOTHER);
		context.waitTicks(20);
		shot(context, "p5-iron", true);
		context.waitTicks(150);
		eat(server, StarFood.Show.CREEPER);
		context.waitTicks(42);
		shot(context, "p5-creeper", true);
		show(server, 55, 7_300, 0.05F);
		context.waitTicks(40);
		picture(context, server, "p5-slipping", NEAR);
	}

	private static void ignition(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("protostar star 0 -60 0 extinguish");
		context.waitTicks(Collapse.FADING_TICKS + 10);
		server.runCommand("protostar star 0 -60 0 build");
		ProtostarClientGameTest.view(context, server, AROUND);
		context.waitTicks(25);
		server.runCommand("protostar star 0 -60 0 ignite");
		for (int age : new int[] {90, 190, 330, 441, 480, 530}) {
			// The players hear of a jump in time within half a second.
			onAnchor(server, anchor -> anchor.star().setAge(age - 14));
			context.waitTicks(14);
			shot(context, "p5-ignition-" + age, age > Ignition.CONVERGENCE + 20 && age < Ignition.SILENCE);
		}
		onAnchor(server, anchor -> anchor.star().setAge(Ignition.BIRTH - 14));
		int[] after = {16, 9, 18, 50, 160};
		int[] names = {563, 572, 590, 640, 800};
		for (int step = 0; step < after.length; step++) {
			context.waitTicks(after[step]);
			shot(context, "p5-ignition-" + names[step], true);
		}
	}

	private static void accident(ClientGameTestContext context, TestServerContext server) {
		// A world that keeps its land: the other test shows the crater.
		setting("starTerrainDamage", false);
		// Somebody who is really there: the countdown waits for a witness.
		server.runCommand("gamemode creative @a");
		ProtostarClientGameTest.view(context, server, "-24.5 -60 -30.5 -38 -16");
		show(server, 60, 7_800, 0);
		onAnchor(server, anchor -> anchor.setSqueeze(4));
		context.waitTicks(30);
		shot(context, "p5-alarm", true);
		onAnchor(server, anchor -> anchor.star().setAge(StarBalance.ALARM_TICKS - 2));
		context.waitTicks(60);
		shot(context, "p5-collapse-60", true);
		context.waitTicks(68);
		shot(context, "p5-collapse-130", true);
		context.waitTicks(24);
		shot(context, "p5-collapse-156", false);
		context.waitTicks(16);
		shot(context, "p5-burst", false);
		context.waitTicks(90);
		shot(context, "p5-burst-gentle", false);
		setting("starTerrainDamage", true);
		server.runCommand("protostar star 0 -60 0 build");
		server.runCommand("gamemode spectator @a");
		context.waitTicks(25);
	}

	/** The birth for somebody who refuses flashes: as beautiful, only slower to light the land. */
	private static void withoutFlashes(ClientGameTestContext context, TestServerContext server) {
		setting("flashes", false);
		ProtostarClientGameTest.view(context, server, AROUND);
		server.runCommand("protostar star 0 -60 0 ignite");
		onAnchor(server, anchor -> anchor.star().setAge(500));
		context.waitTicks(56);
		// Three ticks before the birth, one point that hardly shines: too small to be counted, but it must be there.
		if (context.computeOnClient(client -> StarRenderer.drawn()) == 0) {
			throw new AssertionError("the point of the birth is not drawn");
		}
		shot(context, "p5-calm-557", false);
		context.waitTicks(6);
		shot(context, "p5-calm-564", true);
		context.waitTicks(20);
		shot(context, "p5-calm-585", true);
		context.waitTicks(40);
		shot(context, "p5-calm-626", true);
		setting("flashes", true);
	}

	private static void plainModes(ClientGameTestContext context, TestServerContext server) {
		ProtostarClientGameTest.view(context, server, NEAR);
		quality("simple");
		show(server, 55, 7_600, 1);
		context.waitTicks(20);
		shot(context, "p5-simple-dwarf", true);
		show(server, 14, 3_300, 1);
		context.waitTicks(40);
		shot(context, "p5-simple-proto", true);
		quality("full");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		show(server, 55, 7_600, 1);
		context.waitTicks(40);
		shot(context, "p5-fabulous", true);
		// With a hole in the ring, its ghosts are drawn through the same transparency.
		server.runCommand("setblock 16 -57 0 air");
		server.runCommand("setblock 16 -55 0 air");
		context.waitTicks(20);
		shot(context, "p5-fabulous-ghosts", true);
		quality("simple");
		context.waitTicks(5);
		shot(context, "p5-fabulous-simple", true);
		quality("full");
		server.runCommand("protostar star 0 -60 0 extinguish");
		context.waitTicks(Collapse.FADING_TICKS + 10);
		server.runCommand("protostar star 0 -60 0 build");
		context.waitTicks(25);
		server.runCommand("protostar star 0 -60 0 ignite");
		onAnchor(server, anchor -> anchor.star().setAge(450));
		context.waitTicks(14);
		shot(context, "p5-fabulous-ignition", true);
		quality("simple");
		context.runOnClient(client -> client.options.improvedTransparency().set(false));
		context.waitTicks(6);
		shot(context, "p5-simple-ignition", true);
	}

	/** The preset of the slow machines: the simplified star, by itself. Last, because it changes many options at once. */
	private static void fastGraphics(ClientGameTestContext context, TestServerContext server) {
		quality("auto");
		context.runOnClient(client -> client.options.graphicsPreset().set(GraphicsPreset.FAST));
		server.runCommand("protostar star 0 -60 0 extinguish");
		context.waitTicks(Collapse.FADING_TICKS + 10);
		show(server, 55, 7_600, 1);
		context.waitTicks(60);
		shot(context, "p5-fast", true);
	}

	static void quality(String quality) {
		setting("starQuality", quality);
	}

	static void setting(String name, Object value) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField(name);
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), value);
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	private static void onAnchor(TestServerContext server, Consumer<StarAnchorBlockEntity> action) {
		server.runOnServer(running -> action.accept((StarAnchorBlockEntity) running.overworld().getBlockEntity(ANCHOR)));
	}

	/** The real star of the real anchor, brought where the picture needs it. */
	private static void show(TestServerContext server, float mass, float kelvin, float stability) {
		server.runOnServer(running -> {
			StarAnchorBlockEntity anchor = (StarAnchorBlockEntity) running.overworld().getBlockEntity(ANCHOR);
			StarState star = anchor.star() != null ? anchor.star() : anchor.bear(running.overworld());
			anchor.fillUp();
			anchor.setSqueeze(0);
			// A dwarf becomes an ember again only below a certain mass.
			star.set(kelvin < 5_000 ? 6 : mass, kelvin, stability);
			star.set(mass, kelvin, stability);
		});
	}

	private static void eat(TestServerContext server, StarFood.Show show) {
		server.runOnServer(running -> StarIndex.tell(running.overworld(), new StarPayloads.Ate(ANCHOR, show, new Vec3(0.2, -0.7, -0.6))));
	}

	/** Grass, a wood, a pond and a small house, so that the light has something to fall on. */
	static void landscape(ServerLevel level, int floor) {
		for (int x = 6; x <= 11; x++) {
			for (int z = 3; z <= 8; z++) {
				boolean wall = x == 6 || x == 11 || z == 3 || z == 8;
				for (int y = 0; y < 4 && wall; y++) {
					set(level, new BlockPos(x, floor + y, z), y == 1 && (x + z) % 2 == 0 ? Blocks.GLASS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
				set(level, new BlockPos(x, floor + 4, z), Blocks.DEEPSLATE_TILES.defaultBlockState());
			}
		}
		for (int x = -12; x <= -5; x++) {
			for (int z = 2; z <= 9; z++) {
				set(level, new BlockPos(x, floor - 1, z), Blocks.WATER.defaultBlockState());
			}
		}
		for (int tree = 0; tree < 26; tree++) {
			int x = tree * 37 % 90 - 45;
			int z = 24 + tree * 53 % 50;
			int height = 4 + tree % 3;
			for (int y = 0; y < height; y++) {
				set(level, new BlockPos(x, floor + y, z), Blocks.OAK_LOG.defaultBlockState());
			}
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					for (int dy = 0; dy < 3; dy++) {
						if (Math.abs(dx) + Math.abs(dz) + dy < 5 && (dx != 0 || dz != 0 || dy > 0)) {
							set(level, new BlockPos(x + dx, floor - 1 + height + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState());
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
		shot(context, name, true);
	}

	/** @param star whether the picture is worth nothing without a star in it */
	static void shot(ClientGameTestContext context, String name, boolean star) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		if (star && context.computeOnClient(client -> StarRenderer.drawn()) == 0) {
			throw new AssertionError(name + ": no star is drawn");
		}
		Path file = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
		if (star && brightPixels(file) < 40) {
			throw new AssertionError(name + ": the star cannot be seen");
		}
	}

	/** Pixels that only a star gives: brighter than any lit block of these pictures. */
	private static int brightPixels(Path file) {
		try {
			BufferedImage image = ImageIO.read(file.toFile());
			int bright = 0;
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					int color = image.getRGB(x, y);
					int red = color >> 16 & 0xFF;
					int blue = color & 0xFF;
					bright += red > 215 && (red > blue + 60 || red + (color >> 8 & 0xFF) + blue > 700) ? 1 : 0;
				}
			}
			return bright;
		} catch (IOException exception) {
			throw new AssertionError(exception);
		}
	}
}
