package fr.vyral.protostar.test;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.render.HeatColor;
import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.client.star.StarComfort;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A star from the first ghost of its ring to its burst, with the real anchor, the real packets and the real interface. */
@SuppressWarnings("UnstableApiUsage")
public class IgnitionClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String NEAR = "8.5 -60 -20.5 22 -39";
	private static final String AROUND = "-24.5 -54 -30.5 -38 -8";

	@Override
	public void runTest(ClientGameTestContext context) {
		shaderColours(context);
		withoutFlashes();
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 2000");
			ProtostarClientGameTest.view(context, server, AROUND);
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(70));
			ring(context, server);
			ignition(context, server);
			life(context, server);
			guide(context, server);
			end(context, server);
		}
	}

	/** The whole ignition, then the end, as the landscape gets them: without flashes, never a jolt. */
	private static void withoutFlashes() {
		for (int tick = 0; tick < 700; tick++) {
			float turns = (StarComfort.quickening(tick + 1, 400) - StarComfort.quickening(tick, 400)) / (float) (2 * Math.PI);
			if (turns <= 0 || turns > StarComfort.FASTEST_BEAT + 1.0E-3F) {
				throw new AssertionError("a light beats " + turns * 20 + " times each second at tick " + tick);
			}
		}
		StarComfort comfort = new StarComfort();
		float light = 0;
		float dark = 0;
		comfort.follow(0, 0, 0, false, 1);
		for (int tick = 1; tick < 1_000; tick++) {
			// Dark for a long time, then the birth, then the pulse of an alarm.
			boolean born = tick > 300;
			float wanted = tick > 600 ? 0.55F + 0.75F * (tick / 20 % 2) : born ? 2.3F : 0;
			comfort.follow(tick, wanted, born ? 0 : 0.94F, false, 1);
			if (Math.abs(comfort.light() - light) > StarComfort.GENTLE + 1.0E-4F || Math.abs(comfort.dark() - dark) > StarComfort.GENTLE + 1.0E-4F || comfort.light() > 1) {
				throw new AssertionError("without flashes, the light jumps at tick " + tick);
			}
			light = comfort.light();
			dark = comfort.dark();
			if (tick == 299 && dark < 0.9F || tick == 400 && (light < 0.99F || dark > 0.01F)) {
				throw new AssertionError("without flashes, the show should still be there at tick " + tick);
			}
		}
		comfort.follow(1_000, 2, 0, true, 0.5F);
		if (Math.abs(comfort.light() - 1.5F) > 1.0E-4F) {
			throw new AssertionError("a flash at half strength should be half as bright, not " + comfort.light());
		}
	}

	/** The shader has its own copy of the colours of the heat: they must stay the same. */
	private static void shaderColours(ClientGameTestContext context) {
		String source = context.computeOnClient(client -> {
			try (var reader = client.getResourceManager().openAsReader(Protostar.id("shaders/include/star.glsl"))) {
				return String.join("\n", reader.lines().toList());
			} catch (IOException exception) {
				throw new AssertionError(exception);
			}
		});
		Matcher colours = Pattern.compile("vec3\\((\\d\\.\\d{4}), (\\d\\.\\d{4}), (\\d\\.\\d{4})\\)").matcher(source);
		for (int step = 0; step < 8; step++) {
			if (!colours.find()) {
				throw new AssertionError("the shader should have eight colours of heat");
			}
			int wanted = HeatColor.of(step / 7F);
			for (int channel = 0; channel < 3; channel++) {
				int found = Math.round(Float.parseFloat(colours.group(channel + 1)) * 255);
				if (Math.abs(found - (wanted >> 16 - channel * 8 & 0xFF)) > 1) {
					throw new AssertionError("the colour " + step + " of the shader is not the one of HeatColor");
				}
			}
		}
		// Then the blues of the giant, the violets of the pulsar, and the embers of a black hole.
		for (int kind = StarTint.GIANT; kind <= StarTint.HOLE; kind++) {
			for (int wanted : StarTint.ramp(kind)) {
				if (!colours.find()) {
					throw new AssertionError("a colour of the ramp " + kind + " is missing in the shader");
				}
				for (int channel = 0; channel < 3; channel++) {
					int found = Math.round(Float.parseFloat(colours.group(channel + 1)) * 255);
					if (Math.abs(found - (wanted >> 16 - channel * 8 & 0xFF)) > 1) {
						throw new AssertionError("a colour of the ramp " + kind + " is not the one of StarTint");
					}
				}
			}
		}
	}

	private static void onAnchor(TestServerContext server, Consumer<StarAnchorBlockEntity> action) {
		server.runOnServer(running -> action.accept((StarAnchorBlockEntity) running.overworld().getBlockEntity(ANCHOR)));
	}

	private static void ring(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @a weapon.mainhand with protostar:star_anchor");
		ProtostarClientGameTest.view(context, server, "0.5 -60 -3.5 0 30");
		context.waitTicks(8);
		shot(context, "p5-ghost-hand");
		server.runCommand("setblock 0 -60 0 protostar:star_anchor");
		server.runCommand("item replace entity @a weapon.mainhand with protostar:pylon_mast 32");
		ProtostarClientGameTest.view(context, server, AROUND);
		context.waitTicks(8);
		shot(context, "p5-ghost-ring");
		server.runCommand("protostar star 0 -60 0 build");
		context.waitTicks(30);
		shot(context, "p5-ring");
		// Up there, only a spectator does not fall.
		server.runCommand("gamemode spectator @a");
		ProtostarClientGameTest.view(context, server, "3.4 -50.2 -19.6 44 16");
		context.waitTicks(10);
		shot(context, "p5-ring-head");
		server.runCommand("gamemode survival @a");
		ProtostarClientGameTest.view(context, server, "2.3 -60 -1.6 41 26");
		context.waitTicks(10);
		shot(context, "p5-anchor-overlay");
		open(context, server);
		shot(context, "p5-gui-ready");
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(5);
	}

	private static void open(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.openMenu((StarAnchorBlockEntity) player.level().getBlockEntity(ANCHOR));
		});
		context.waitForScreen(MachineScreen.class);
		context.waitTicks(20);
	}

	private static void ignition(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 18000");
		ProtostarClientGameTest.view(context, server, AROUND);
		context.waitTicks(20);
		server.runCommand("protostar star 0 -60 0 ignite");
		context.waitTicks(30);
		shot(context, "p5-real-30");
		context.waitTicks(130);
		shot(context, "p5-real-160");
		context.waitTicks(200);
		shot(context, "p5-real-360");
		context.waitTicks(105);
		shot(context, "p5-real-465");
		context.waitTicks(Ignition.BIRTH - 465 - 20);
		shot(context, "p5-real-540");
		context.waitTicks(28);
		shot(context, "p5-real-568");
		honours(context, server, false);
		context.waitTicks(20);
		shot(context, "p5-real-588");
		context.waitTicks(70);
		shot(context, "p5-real-658");
		context.waitTicks(180);
		shot(context, "p5-real-838");
		honours(context, server, true);
		onAnchor(server, anchor -> {
			if (anchor.star() == null) {
				throw new AssertionError("the star should burn, the anchor says " + anchor.status());
			}
		});
	}

	/** The advancement of the birth waits for the end of the show. */
	private static void honours(ClientGameTestContext context, TestServerContext server, boolean wanted) {
		boolean done = server.computeOnServer(running -> running.getPlayerList().getPlayers().getFirst().getAdvancements()
				.getOrStartProgress(running.getAdvancements().get(Protostar.id("ignition/lit"))).isDone());
		if (done != wanted) {
			throw new AssertionError(wanted ? "the birth should have been honoured by now" : "the honours should wait for the end of the show");
		}
	}

	private static void life(ClientGameTestContext context, TestServerContext server) {
		ProtostarClientGameTest.view(context, server, NEAR);
		shot(context, "p5-star-overlay");
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			for (int index = 0; index < 3; index++) {
				BlockPos pos = new BlockPos(index * 4 - 4, -60, -8);
				level.setBlock(pos, ModBlocks.STAR_LENS.defaultBlockState(), Block.UPDATE_ALL);
				((StarLensBlockEntity) level.getBlockEntity(pos)).aimAt(index == 1 ? ANCHOR : new BlockPos(index * 6 - 6, -60, -14));
			}
			level.setBlock(new BlockPos(-6, -60, -14), ModBlocks.BATTERY.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(new BlockPos(6, -60, -14), ModBlocks.ROLLER_MILL.defaultBlockState(), Block.UPDATE_ALL);
		});
		onAnchor(server, anchor -> {
			anchor.star().set(50, 7_600, 0.9);
			anchor.setValve(3);
		});
		context.waitTicks(60);
		picture(context, server, "p5-lenses", "-11.5 -57 -19.5 -42 10");
		picture(context, server, "p5-lens-near", "1.9 -59.6 -10.4 38 14");
		server.runCommand("item replace block 0 -60 0 container.0 with minecraft:gold_ingot 20");
		context.waitTicks(30);
		open(context, server);
		shot(context, "p5-gui");
		context.getInput().setCursorPos(640, 250);
		context.waitTicks(3);
		shot(context, "p5-gui-tooltip");
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(5);
		ProtostarClientGameTest.view(context, server, NEAR);
		server.runOnServer(running -> {
			var creeper = EntityTypes.CREEPER.create(running.overworld(), EntitySpawnReason.COMMAND);
			var middle = StarView.centre(ANCHOR);
			creeper.snapTo(middle.x, middle.y - 9.5, middle.z - 4);
			running.overworld().addFreshEntity(creeper);
		});
		context.waitTicks(9);
		shot(context, "p5-creeper-1");
		context.waitTicks(50);
		shot(context, "p5-creeper-2");
	}

	private static void guide(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a run protostar tier 4");
		context.waitTicks(40);
		context.setScreen(ObservatoryScreen::new);
		context.waitTicks(10);
		shot(context, "p5-observatory-asleep");
		server.runCommand("execute as @a run protostar tier 5");
		context.waitTicks(40);
		context.setScreen(ObservatoryScreen::new);
		context.waitTicks(10);
		shot(context, "p5-observatory-awake");
		server.runCommand("execute as @a run protostar tier 4");
		for (String star : new String[] {"anchor", "mast", "head"}) {
			server.runCommand("advancement grant @a only protostar:ignition/" + star);
		}
		context.waitTicks(20);
		context.setScreen(ObservatoryScreen::new);
		context.waitTicks(10);
		shot(context, "p5-observatory-ring");
		context.getInput().setCursorPos(950, 520);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
		shot(context, "p5-blueprint");
		context.setScreen(() -> null);
		server.runCommand("clear @a");
		for (String item : new String[] {"star_anchor", "pylon_mast 32", "pylon_head 8", "star_lens 2"}) {
			server.runCommand("give @a protostar:" + item);
		}
		for (String item : new String[] {"coal", "iron_ingot", "gold_ingot", "name_tag"}) {
			server.runCommand("give @a minecraft:" + item);
		}
		server.runCommand("gamemode survival @a");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		shot(context, "p5-inventory");
		context.setScreen(() -> null);
		server.runCommand("gamemode creative @a");
	}

	private static void end(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill -30 -60 20 30 -57 64 minecraft:spruce_log");
		server.runCommand("fill -30 -56 20 30 -56 64 minecraft:mossy_cobblestone");
		ProtostarClientGameTest.view(context, server, AROUND);
		server.runCommand("protostar star 0 -60 0 accident");
		context.waitTicks(30);
		shot(context, "p5-real-alarm");
		open(context, server);
		shot(context, "p5-gui-alarm");
		context.runOnClient(client -> client.player.closeContainer());
		int danger = server.computeOnServer(running -> fr.vyral.protostar.star.StarFury.of(fr.vyral.protostar.star.StarIndex.of(running.overworld()).at(ANCHOR)).danger());
		onAnchor(server, anchor -> anchor.star().setAge(StarBalance.ALARM_TICKS - 5));
		context.waitTicks(75);
		shot(context, "p5-real-collapse-1");
		context.waitTicks(55);
		shot(context, "p5-real-collapse-2");
		context.waitTicks(26);
		shot(context, "p5-real-burst-1");
		context.waitTicks(8);
		shot(context, "p5-real-burst-2");
		context.waitTicks(16);
		shot(context, "p5-real-burst-3");
		context.waitTicks(80);
		shot(context, "p5-real-after");
		boolean whole = server.computeOnServer(running -> running.overworld().getBlockState(new BlockPos(0, -56, danger + 1)).is(Blocks.MOSSY_COBBLESTONE));
		if (!whole) {
			throw new AssertionError("beyond the red line, nothing should have changed");
		}
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(4);
		shot(context, name);
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		ProtostarClientGameTest.shot(context, name);
	}
}
