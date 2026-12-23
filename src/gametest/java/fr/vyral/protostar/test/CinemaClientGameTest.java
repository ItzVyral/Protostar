package fr.vyral.protostar.test;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.cinema.Cinema;
import fr.vyral.protostar.client.cinema.Film;
import fr.vyral.protostar.client.music.Overture;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The cinematics: every film can be read, the first one is filmed around a real base, and the camera always comes back. */
@SuppressWarnings("UnstableApiUsage")
public class CinemaClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String PLACE = "2.7 -60 4.2 122 -24";
	private static final int[] PICTURES = {110, 195, 215, 270, 325, 345, 480, 505, 545, 568, 600, 670, 770};

	/** What the player had before a film, and must find again. */
	private record Before(Vec3 place, float yaw, float pitch, boolean hidden, CameraType camera) {
		private static Before of(Minecraft client) {
			return new Before(client.player.position(), client.player.getYRot(), client.player.getXRot(), client.gui.hud.isHidden(), client.options.getCameraType());
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.runOnClient(CinemaClientGameTest::readAll);
		StarClientGameTest.setting("cinematics", "first");
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false", "immediate_respawn true"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 14200");
			server.runCommand("gamemode survival @a");
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), -60));
			ProtostarClientGameTest.view(context, server, PLACE);
			game.getConnection().waitForChunksRender();
			boolean pictures = !System.getProperty("protostar.pictures", "").contains("quick");
			Before before = context.computeOnClient(Before::of);
			ignite(context, server);
			for (int age : PICTURES) {
				waitForAge(context, age);
				playing(context, "at " + age);
				if (pictures) {
					ProtostarClientGameTest.shot(context, String.format("cinema-ignition-%03d", age));
				}
			}
			context.waitFor(client -> Cinema.state() == null, 100);
			back(context, before, "after the whole film");
			context.waitTicks(20);
			ProtostarClientGameTest.shot(context, "cinema-ignition-after");

			// The first time only. The music is there every time, and in step.
			StarClientGameTest.setting("starMusic", true);
			ignite(context, server);
			waitForAge(context, 120);
			if (context.computeOnClient(client -> Cinema.state()) != null) {
				throw new AssertionError("a film that was seen should not come back by itself");
			}
			inStep(context, "from the start", 120, 160, 260, 360, 430, 499, 530, 559, 600, 700);
			StarClientGameTest.setting("cinematics", "all");

			// Somebody in a hurry, in the third person, who was already hiding the interface.
			context.runOnClient(client -> {
				client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				client.gui.hud.toggle();
			});
			Before hurried = context.computeOnClient(Before::of);
			ignite(context, server);
			waitForAge(context, 130);
			playing(context, "before the skip");
			context.getInput().holdKeyFor(options -> options.keyShift, 8);
			context.waitTicks(4);
			playing(context, "after a key that was only touched");
			context.getInput().holdKeyFor(options -> options.keyShift, 26);
			context.waitTicks(4);
			back(context, hurried, "after the skip");
			inStep(context, "after the skip", 170, 200);
			context.runOnClient(client -> {
				client.options.setCameraType(CameraType.FIRST_PERSON);
				client.gui.hud.toggle();
			});

			// A star that fails, a death, another world: the camera is given back at once.
			ignite(context, server);
			waitForAge(context, 130);
			playing(context, "before the failure");
			StarClientGameTest.onAnchor(server, anchor -> anchor.extinguish((net.minecraft.server.level.ServerLevel) anchor.getLevel()));
			context.waitTicks(6);
			back(context, before, "after the star has gone");
			context.waitTicks(10);
			context.runOnClient(client -> {
				if (Overture.isPlaying() || !Float.isNaN(Overture.drift())) {
					throw new AssertionError("the music of a star that failed should have faded out");
				}
			});

			// Somebody who arrives in the middle.
			StarClientGameTest.setting("starMusic", false);
			StarClientGameTest.setting("cinematics", "none");
			ignite(context, server);
			waitForAge(context, 250);
			StarClientGameTest.setting("starMusic", true);
			inStep(context, "for a late guest", 280, 330, 450, 559);
			StarClientGameTest.setting("starMusic", false);
			StarClientGameTest.setting("cinematics", "all");

			ignite(context, server);
			waitForAge(context, 130);
			playing(context, "before the death");
			server.runCommand("kill @a");
			context.waitTicks(30);
			mine(context, "after a death");
			ProtostarClientGameTest.view(context, server, PLACE);

			ignite(context, server);
			waitForAge(context, 130);
			playing(context, "before the journey");
			server.runCommand("execute in minecraft:the_nether run tp @a 0 100 0");
			context.waitTicks(60);
			mine(context, "in another world");
			server.runCommand("execute in minecraft:overworld run tp @a " + PLACE);
			context.waitTicks(40);

			// Leaving in the middle.
			ignite(context, server);
			waitForAge(context, 130);
			playing(context, "before leaving");
		}
		context.waitTicks(5);
		context.runOnClient(client -> {
			if (Cinema.state() != null || client.gui.hud.isHidden() || client.options.getCameraType() != CameraType.FIRST_PERSON) {
				throw new AssertionError("a film should end with its world: " + Cinema.state());
			}
		});
		StarClientGameTest.setting("cinematics", "none");
	}

	private static void readAll(Minecraft client) {
		int read = 0;
		for (var file : client.getResourceManager().listResources("cinema", name -> name.getPath().endsWith(".film")).keySet()) {
			if (!file.getNamespace().equals(Protostar.MOD_ID)) {
				continue;
			}
			String name = file.getPath().substring("cinema/".length(), file.getPath().length() - ".film".length());
			Film film = Cinema.read(name);
			if (film == null || film.end() - film.start() > 35 * 20 || film.end() - film.start() < 8 * 20 || film.shots().size() < 3 || film.shots().size() > 6) {
				throw new AssertionError("the film " + name + " must be readable, and last between 8 and 35 seconds in 3 to 6 shots");
			}
			for (Film.Shot shot : film.shots()) {
				for (Film.Words words : shot.words()) {
					if (!net.minecraft.locale.Language.getInstance().has(words.key()) || !net.minecraft.locale.Language.getInstance().has(words.key() + ".unnamed")) {
						throw new AssertionError("no text for " + words.key());
					}
				}
			}
			read++;
		}
		if (read == 0) {
			throw new AssertionError("no film was found");
		}
	}

	private static void ignite(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(running -> {
			if (running.overworld().getBlockEntity(ANCHOR) instanceof fr.vyral.protostar.machine.StarAnchorBlockEntity anchor && anchor.star() != null) {
				anchor.extinguish(running.overworld());
			}
		});
		context.waitTicks(10);
		server.runCommand("protostar star 0 -60 0 build");
		context.waitTicks(25);
		server.runCommand("protostar star 0 -60 0 ignite");
		context.waitFor(client -> ClientStars.at(ANCHOR) != null && ClientStars.at(ANCHOR).view().phase() == fr.vyral.protostar.star.StarPhase.IGNITING, 60);
	}

	/** How far the music is from the great moment: a quarter of a second at most, and it is never cut. */
	private static void inStep(ClientGameTestContext context, String who, int... ages) {
		StringBuilder drifts = new StringBuilder();
		for (int age : ages) {
			waitForAge(context, age);
			float drift = context.computeOnClient(client -> Overture.isPlaying() ? Overture.drift() : Float.NaN);
			drifts.append(' ').append(Math.round(drift * 50)).append(" ms");
			if (!(Math.abs(drift) <= 5)) {
				throw new AssertionError("the music " + who + " is " + drift + " ticks away at " + age);
			}
		}
		Protostar.LOGGER.info("Benchmark: the music {} against the ignition:{}", who, drifts);
	}

	private static void waitForAge(ClientGameTestContext context, int age) {
		context.waitFor(client -> {
			ClientStar star = ClientStars.at(ANCHOR);
			long now = client.level.getGameTime();
			return star != null && (star.view().phase() == fr.vyral.protostar.star.StarPhase.IGNITING ? star.age(now, 0) : fr.vyral.protostar.star.Ignition.BIRTH + star.sinceBirth(now, 0)) >= age;
		}, 900);
	}

	private static void playing(ClientGameTestContext context, String when) {
		context.runOnClient(client -> {
			if (Cinema.state() == null || !Cinema.state().startsWith("shot") || client.getCameraEntity() == client.player || !client.gui.hud.isHidden()) {
				throw new AssertionError("the film should be playing " + when + ", it is " + Cinema.state());
			}
			if (!client.level.getBlockState(client.gameRenderer.mainCamera().blockPosition()).isAir()) {
				throw new AssertionError("the camera is inside a block " + when);
			}
		});
	}

	private static void mine(ClientGameTestContext context, String when) {
		context.runOnClient(client -> {
			if (Cinema.state() != null || client.getCameraEntity() != client.player || client.gui.hud.isHidden()) {
				throw new AssertionError("the camera should be back " + when);
			}
		});
	}

	private static void back(ClientGameTestContext context, Before before, String when) {
		context.runOnClient(client -> {
			Before now = Before.of(client);
			if (Cinema.state() != null || client.getCameraEntity() != client.player || now.place.distanceTo(before.place) > 0.01 || Math.abs(now.yaw - before.yaw) > 0.01F || Math.abs(now.pitch - before.pitch) > 0.01F
					|| now.hidden != before.hidden || now.camera != before.camera) {
				throw new AssertionError("everything should be as before " + when + ": " + before + ", then " + now);
			}
		});
	}
}
