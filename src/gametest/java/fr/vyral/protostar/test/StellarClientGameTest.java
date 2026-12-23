package fr.vyral.protostar.test;

import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.gadget.OrbitalHammer;
import fr.vyral.protostar.gadget.OrbitalHammerItem;
import fr.vyral.protostar.gadget.SuitModule;
import fr.vyral.protostar.gadget.SuitModules;
import fr.vyral.protostar.gadget.ToggleSailPayload;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarDropEntity;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import fr.vyral.protostar.star.StarTint;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;

/** The look of the Stellar tier: the giant, the pulsar and their births, the eruptions, the forge, the armour and the hammer. */
@SuppressWarnings("UnstableApiUsage")
public class StellarClientGameTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(0, -60, 0);
	private static final String NEAR = "8.5 -60 -24.5 18 -42";
	private static final String AROUND = "-30.5 -56 -38.5 -38 -14";
	private static final BlockPos FORGE = new BlockPos(5, -60, -10);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			for (String rule : new String[] {"advance_time false", "send_command_feedback false", "spawn_mobs false", "advance_weather false"}) {
				server.runCommand("gamerule " + rule);
			}
			server.runCommand("time set 18000");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(running -> StarClientGameTest.landscape(running.overworld(), -60));
			server.runCommand("protostar star 0 -60 0 build");
			ProtostarClientGameTest.view(context, server, NEAR);
			game.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.options.fov().set(70));
			interfaceShown(context, false);
			String only = System.getProperty("protostar.pictures", "");
			if (only.isEmpty() || only.contains("giant")) {
				giant(context, server);
			}
			if (only.isEmpty() || only.contains("pulsar")) {
				pulsar(context, server);
			}
			if (only.isEmpty() || only.contains("forge")) {
				forge(context, server);
			}
			if (only.isEmpty() || only.contains("armour")) {
				armour(context, server);
			}
			if (only.isEmpty() || only.contains("hammer")) {
				hammer(context, server);
			}
			if (only.isEmpty() || only.contains("modes")) {
				modes(context, server);
			}
			if (only.isEmpty() || only.contains("panel")) {
				panels(context, server);
			}
			if (only.isEmpty() || only.contains("accident")) {
				interfaceShown(context, false);
				accident(context, server, ANCHOR, StarStage.BLUE_GIANT, 100, "giant");
				accident(context, server, new BlockPos(-200, -60, 0), StarStage.PULSAR, 80, "pulsar");
			}
			interfaceShown(context, true);
		}
	}

	/** Whatever another test left behind. */
	private static void interfaceShown(ClientGameTestContext context, boolean shown) {
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden() == shown) {
				client.gui.hud.toggle();
			}
		});
	}

	private static void star(TestServerContext server, StarStage stage, double mass) {
		StarClientGameTest.onAnchor(server, anchor -> {
			ServerLevel level = (ServerLevel) anchor.getLevel();
			StarState star = anchor.star() != null ? anchor.star() : anchor.bear(level);
			anchor.fillUp();
			anchor.setSqueeze(0);
			star.set(mass, 11_000, 1);
			star.become(stage);
			star.enter(fr.vyral.protostar.star.StarPhase.BURNING);
			star.setAge(400);
		});
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, String place) {
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(4);
		StarClientGameTest.shot(context, name, false);
	}

	private static void time(ClientGameTestContext context, TestServerContext server, int time) {
		server.runCommand("time set " + time);
		context.waitTicks(20);
	}

	private static void plain(ClientGameTestContext context, String name) {
		StarClientGameTest.quality("simple");
		context.waitTicks(4);
		StarClientGameTest.shot(context, name + "-simple", false);
		StarClientGameTest.quality("full");
		context.runOnClient(client -> client.options.improvedTransparency().set(true));
		context.waitTicks(20);
		StarClientGameTest.shot(context, name + "-fabulous", false);
		context.runOnClient(client -> client.options.improvedTransparency().set(false));
		context.waitTicks(10);
	}

	private static void turn(ClientGameTestContext context, TestServerContext server, StarSeed seed, String name, int... ages) {
		star(server, StarStage.YELLOW_DWARF, 85);
		StarClientGameTest.onAnchor(server, anchor -> anchor.star().set(85, seed.hot() ? 9_500 : 4_500, 1));
		ProtostarClientGameTest.view(context, server, AROUND);
		context.waitTicks(40);
		StarClientGameTest.onAnchor(server, anchor -> {
			if (!anchor.plant((ServerLevel) anchor.getLevel(), seed)) {
				throw new AssertionError("the seed should take");
			}
		});
		int at = 0;
		for (int age : ages) {
			context.waitTicks(age - at - 1);
			StarClientGameTest.shot(context, name + "-" + age, false);
			at = age;
		}
		context.waitTicks(StarBalance.TURNING_TICKS - at + 30);
		StarClientGameTest.onAnchor(server, anchor -> {
			if (anchor.star().stage() != seed.stage()) {
				throw new AssertionError("the star should have changed, it is a " + anchor.star().stage());
			}
		});
	}

	private static void giant(ClientGameTestContext context, TestServerContext server) {
		turn(context, server, StarSeed.GIANT, "p6-into-giant", 50, 110, 150, 200, 250);
		star(server, StarStage.BLUE_GIANT, 90);
		context.waitTicks(40);
		picture(context, server, "p6-giant-night-near", NEAR);
		picture(context, server, "p6-giant-night", AROUND);
		picture(context, server, "p6-giant-under", "0.5 -60 -6.5 0 -80");
		picture(context, server, "p6-giant-roof", "8.5 -60 9.5 160 -12");
		picture(context, server, "p6-giant-night-100", "-70.5 -56 -70.5 -45 -10");
		picture(context, server, "p6-giant-night-300", "0.5 -40 -300.5 0 -4");
		ProtostarClientGameTest.view(context, server, NEAR);
		plain(context, "p6-giant");
		time(context, server, 6_000);
		picture(context, server, "p6-giant-day", AROUND);
		picture(context, server, "p6-giant-day-near", NEAR);
		time(context, server, 18_000);
		// The eruption, seen from its side.
		server.runCommand("gamemode creative @a");
		String[] side = {""};
		StarClientGameTest.onAnchor(server, anchor -> {
			anchor.eruptNow((ServerLevel) anchor.getLevel());
			// Seen from its side, wherever it leaves.
			Vec3 out = fr.vyral.protostar.star.Eruption.direction(anchor.star().direction());
			Vec3 place = Vec3.atBottomCenterOf(ANCHOR).add(out.scale(12)).add(out.cross(new Vec3(0, 1, 0)).scale(44));
			Vec3 look = Vec3.atBottomCenterOf(ANCHOR).add(out.scale(12)).subtract(place);
			side[0] = String.format(java.util.Locale.ROOT, "%.1f -58 %.1f %.1f -24", place.x, place.z, Math.toDegrees(Math.atan2(-look.x, look.z)));
		});
		ProtostarClientGameTest.view(context, server, side[0]);
		context.waitTicks(186);
		StarClientGameTest.shot(context, "p6-eruption-200", false);
		context.waitTicks(185);
		StarClientGameTest.shot(context, "p6-eruption-385", false);
		context.waitTicks(65);
		StarClientGameTest.shot(context, "p6-eruption-450", false);
		context.waitTicks(80);
		StarClientGameTest.shot(context, "p6-eruption-530", false);
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			for (int drop = 0; drop < 3; drop++) {
				StarDropEntity made = StarDropEntity.launch(level, new Vec3(-24.5 + drop * 1.3, -57.5 + drop * 0.6, -20.5), new Vec3(0, 0.05, 0));
				if (drop == 0) {
					made.setNoGravity(true);
				}
			}
		});
		ProtostarClientGameTest.view(context, server, "-23.5 -60 -25.5 0 5");
		StarClientGameTest.shot(context, "p6-drops", false);
		time(context, server, 6_000);
		server.runOnServer(running -> StarDropEntity.launch(running.overworld(), new Vec3(-23.5, -58, -22.5), new Vec3(0, 0.1, 0)));
		context.waitTicks(8);
		StarClientGameTest.shot(context, "p6-drops-day", false);
		time(context, server, 18_000);
		server.runCommand("kill @e[type=protostar:star_drop]");
		server.runCommand("gamemode spectator @a");
	}

	private static void pulsar(ClientGameTestContext context, TestServerContext server) {
		turn(context, server, StarSeed.PULSAR, "p6-into-pulsar", 80, 130, 164, 200, 290);
		star(server, StarStage.PULSAR, 80);
		context.waitTicks(30);
		ProtostarClientGameTest.view(context, server, AROUND);
		for (int shot = 0; shot < 3; shot++) {
			context.waitTicks(27);
			StarClientGameTest.shot(context, "p6-pulsar-night-" + shot, false);
		}
		picture(context, server, "p6-pulsar-near", NEAR);
		picture(context, server, "p6-pulsar-100", "-70.5 -56 -70.5 -45 -10");
		picture(context, server, "p6-pulsar-300", "0.5 -40 -300.5 0 -4");
		ProtostarClientGameTest.view(context, server, AROUND);
		plain(context, "p6-pulsar");
		StarClientGameTest.setting("flashes", false);
		context.waitTicks(20);
		StarClientGameTest.shot(context, "p6-pulsar-calm", false);
		StarClientGameTest.setting("flashes", true);
		time(context, server, 6_000);
		picture(context, server, "p6-pulsar-day", AROUND);
		time(context, server, 18_000);
	}

	private static void forge(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.YELLOW_DWARF, 60);
		StarClientGameTest.onAnchor(server, anchor -> anchor.star().set(60, 7_600, 1));
		time(context, server, 6_000);
		server.runOnServer(running -> {
			ServerLevel level = running.overworld();
			level.setBlock(FORGE, ModBlocks.STAR_FORGE.defaultBlockState(), Block.UPDATE_ALL);
			StarForgeBlockEntity forge = (StarForgeBlockEntity) level.getBlockEntity(FORGE);
			forge.setItem(0, new ItemStack(Items.NETHERITE_SCRAP, 2));
			forge.setItem(1, new ItemStack(Items.IRON_INGOT, 9));
			forge.setItem(2, new ItemStack(ModItems.STAR_AMPOULE, 2));
			forge.setItem(StarForgeBlockEntity.FLASKS, new ItemStack(ModItems.EMPTY_AMPOULE, 8));
		});
		ProtostarClientGameTest.view(context, server, "3.7 -59.6 -12.2 -36 25");
		context.waitTicks(20);
		StarClientGameTest.shot(context, "p6-forge-day", false);
		time(context, server, 18_000);
		StarClientGameTest.shot(context, "p6-forge-night", false);
		server.runCommand("gamemode creative @a");
		forgeButton(server);
		ProtostarClientGameTest.view(context, server, "3.5 -60 -20.5 -8 -38");
		context.waitTicks(14);
		StarClientGameTest.shot(context, "p6-forge-rising", false);
		context.waitTicks(60);
		StarClientGameTest.shot(context, "p6-forge-lap-1", false);
		context.waitTicks(330);
		StarClientGameTest.shot(context, "p6-forge-golden", false);
		openForge(context, server, "p6-gui-forge-flying");
		ProtostarClientGameTest.view(context, server, "3.5 -60 -20.5 -8 -30");
		forgeButton(server);
		context.waitTicks(27);
		StarClientGameTest.shot(context, "p6-forge-meteor", false);
		context.waitTicks(8);
		StarClientGameTest.shot(context, "p6-forge-returning", false);
		context.waitTicks(40);
		openForge(context, server, "p6-gui-forge");
		server.runCommand("gamemode spectator @a");
	}

	private static void forgeButton(TestServerContext server) {
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			StarForgeBlockEntity forge = (StarForgeBlockEntity) running.overworld().getBlockEntity(FORGE);
			if (!forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON)) {
				throw new AssertionError("the forge should obey, it says " + forge.status());
			}
		});
	}

	private static void openForge(ClientGameTestContext context, TestServerContext server, String name) {
		ProtostarClientGameTest.view(context, server, "5.5 -60 -12.5 0 30");
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().openMenu((StarForgeBlockEntity) running.overworld().getBlockEntity(FORGE)));
		context.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
		context.runOnClient(client -> client.player.closeContainer());
		context.waitTicks(4);
	}

	private static ItemStack bound(ItemStack stack, int kind, int heat) {
		// Another dimension: the item then remembers its own colour, whatever hangs in this sky.
		stack.set(ModComponents.STAR_LINK, new StarLink(GlobalPos.of(Level.END, new BlockPos(1, 1, 1)), kind, heat));
		stack.set(EnergyStorage.ENERGY_COMPONENT, 700_000L);
		return stack;
	}

	private static void dress(net.minecraft.world.entity.LivingEntity body, int kind, int heat, boolean jetpack, boolean sail) {
		ItemStack helmet = bound(new ItemStack(ModItems.STELLAR_HELMET), kind, heat);
		SuitModules.add(helmet, new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.GAZE)));
		body.setItemSlot(EquipmentSlot.HEAD, helmet);
		ItemStack chest = bound(new ItemStack(ModItems.STELLAR_CHESTPLATE), kind, heat);
		if (jetpack) {
			ItemStack flying = new ItemStack(ModItems.JETPACK);
			flying.set(ModComponents.JETPACK, new JetpackState(JetpackItem.CAPACITY, false, false));
			SuitModules.add(chest, flying);
		}
		if (sail) {
			SuitModules.add(chest, new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.SAIL)));
		}
		body.setItemSlot(EquipmentSlot.CHEST, chest);
		body.setItemSlot(EquipmentSlot.LEGS, bound(new ItemStack(ModItems.STELLAR_LEGGINGS), kind, heat));
		body.setItemSlot(EquipmentSlot.FEET, bound(new ItemStack(ModItems.STELLAR_BOOTS), kind, heat));
	}

	/** Put on again just before each picture: a star that does not exist soon loses its colour. */
	private static void dressAll(TestServerContext server, int[][] looks) {
		server.runOnServer(running -> running.overworld().getEntitiesOfClass(ArmorStand.class, new net.minecraft.world.phys.AABB(23, -60, -28, 24, -58, -27).inflate(12)).forEach(stand -> {
			int index = (int) Math.round((stand.getX() - 20.5) / 1.7);
			dress(stand, looks[index][0], looks[index][1], index == 1 || index == 2, index >= 2);
		}));
	}

	private static void armour(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.YELLOW_DWARF, 60);
		int[][] looks = {{StarTint.HEAT, 28}, {StarTint.HEAT, 64}, {StarTint.GIANT, 55}, {StarTint.PULSAR, 90}};
		server.runOnServer(running -> {
			for (int index = 0; index < 8; index++) {
				ArmorStand stand = EntityTypes.ARMOR_STAND.create(running.overworld(), EntitySpawnReason.EVENT);
				boolean back = index >= 4;
				stand.snapTo(20.5 + index % 4 * 1.7, -60, back ? -26.5 : -30.5, back ? 0 : 180, 0);
				stand.setYBodyRot(back ? 0 : 180);
				stand.setYHeadRot(back ? 0 : 180);
				dress(stand, looks[index % 4][0], looks[index % 4][1], index % 4 == 1 || index % 4 == 2, index % 4 >= 2);
				running.overworld().addFreshEntity(stand);
			}
		});
		time(context, server, 6_000);
		dressAll(server, looks);
		picture(context, server, "p6-armour-day", "23.05 -60 -34.6 0 6");
		picture(context, server, "p6-armour-near", "21.4 -59.8 -32.4 0 5");
		picture(context, server, "p6-armour-back", "23.05 -60 -22.6 180 6");
		time(context, server, 18_000);
		ProtostarClientGameTest.view(context, server, "23.05 -60 -34.6 0 6");
		dressAll(server, looks);
		context.waitTicks(3);
		StarClientGameTest.shot(context, "p6-armour-night", false);
		server.runCommand("gamemode survival @a");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		for (int turn = 0; turn < 2; turn++) {
			int kind = turn;
			server.runOnServer(running -> dress(running.getPlayerList().getPlayers().getFirst(), kind == 0 ? StarTint.HEAT : StarTint.GIANT, 62, kind == 1, true));
			time(context, server, turn == 0 ? 6_000 : 18_000);
			server.runCommand("execute as @a run tp @s 40.5 40 -40.5 60 5");
			context.waitTicks(6);
			server.runOnServer(running -> dress(running.getPlayerList().getPlayers().getFirst(), kind == 0 ? StarTint.HEAT : StarTint.GIANT, 62, kind == 1, true));
			context.runOnClient(client -> ClientPlayNetworking.send(ToggleSailPayload.INSTANCE));
			context.waitTicks(4);
			context.getInput().holdKey(options -> options.keyJump);
			context.waitTicks(26);
			if (context.computeOnClient(client -> !client.player.isFallFlying())) {
				throw new AssertionError("the sail should be open");
			}
			StarClientGameTest.shot(context, "p6-sail-" + (turn == 0 ? "day" : "night"), false);
			context.runOnClient(client -> client.options.setCameraType(turnFront(kind)));
			context.waitTicks(3);
			StarClientGameTest.shot(context, "p6-sail-front-" + (turn == 0 ? "day" : "night"), false);
			context.getInput().releaseKey(options -> options.keyJump);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			server.runCommand("gamemode creative @a");
			server.runCommand("execute as @a run tp @s 30.5 -60 -40.5 0 0");
			context.waitTicks(20);
			server.runCommand("gamemode survival @a");
		}
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		server.runCommand("kill @e[type=minecraft:armor_stand]");
	}

	private static CameraType turnFront(int turn) {
		return CameraType.THIRD_PERSON_FRONT;
	}

	private static void hammer(ClientGameTestContext context, TestServerContext server) {
		StarStage[] stages = {StarStage.YELLOW_DWARF, StarStage.BLUE_GIANT, StarStage.PULSAR};
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		for (int index = 0; index < stages.length; index++) {
			StarStage stage = stages[index];
			star(server, stage, 80);
			context.waitTicks(30);
			server.runCommand("gamemode creative @a");
			// A hill of its own for each of them.
			int z = -60 - index * 40;
			server.runCommand("fill 34 -60 " + (z - 6) + " 48 -56 " + (z + 6) + " stone");
			server.runCommand("fill 36 -55 " + (z - 4) + " 46 -54 " + (z + 4) + " grass_block");
			ProtostarClientGameTest.view(context, server, "22.5 -53 " + (z + 0.5) + " -90 8");
			server.runCommand("execute as @a at @s run setblock ~ ~-1 ~ glass");
			server.runOnServer(running -> {
				ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
				player.getAbilities().flying = false;
				player.onUpdateAbilities();
				player.getCooldowns().addCooldown(new ItemStack(ModItems.ORBITAL_HAMMER), 0);
				ItemStack hammer = OrbitalHammerItem.charged();
				hammer.set(ModComponents.STAR_LINK, StarLink.to(running.overworld(), StarIndex.of(running.overworld()).at(ANCHOR)));
				player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
			});
			context.waitTicks(10);
			String name = "p6-hammer-" + stage.id();
			interfaceShown(context, true);
			context.getInput().holdKey(options -> options.keyUse);
			context.waitTicks(16);
			StarClientGameTest.shot(context, name + "-aim", false);
			context.waitTicks(24);
			context.getInput().releaseKey(options -> options.keyUse);
			interfaceShown(context, false);
			context.waitTicks(OrbitalHammer.FALL - 8);
			StarClientGameTest.shot(context, name + "-call", false);
			context.waitTicks(11);
			StarClientGameTest.shot(context, name + "-fall", false);
			context.waitTicks(12);
			StarClientGameTest.shot(context, name + "-shock", false);
			context.waitTicks(80);
			StarClientGameTest.shot(context, name + "-hole", false);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(3);
			StarClientGameTest.shot(context, name + "-held", false);
			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			context.waitTicks(500);
		}
		server.runCommand("gamemode spectator @a");
	}

	/** The end of each of them, from the red line on the ground to what is left. */
	private static void accident(ClientGameTestContext context, TestServerContext server, BlockPos anchor, StarStage stage, double mass, String name) {
		server.runCommand("gamemode creative @a");
		server.runCommand("clear @a");
		server.runCommand("time set 18000");
		String place = (anchor.getX() - 46.5) + " -30 " + (anchor.getZ() - 50.5) + " -43 22";
		ProtostarClientGameTest.view(context, server, place);
		context.waitTicks(40);
		String command = "protostar star " + anchor.getX() + " " + anchor.getY() + " " + anchor.getZ();
		server.runCommand(command + " build");
		ProtostarClientGameTest.view(context, server, place);
		server.runOnServer(running -> {
			running.getPlayerList().getPlayers().getFirst().getAbilities().flying = true;
			running.getPlayerList().getPlayers().getFirst().onUpdateAbilities();
			var ring = (fr.vyral.protostar.machine.StarAnchorBlockEntity) running.overworld().getBlockEntity(anchor);
			StarState star = ring.star() != null ? ring.star() : ring.bear(running.overworld());
			star.enter(fr.vyral.protostar.star.StarPhase.BURNING);
			star.set(mass, 11_000, 1);
			star.become(stage);
			ring.setSqueeze(4);
			star.set(mass, star.kelvin(), 0);
		});
		context.waitTicks(60);
		StarClientGameTest.shot(context, "p6-end-" + name + "-alarm", false);
		server.runOnServer(running -> ((fr.vyral.protostar.machine.StarAnchorBlockEntity) running.overworld().getBlockEntity(anchor)).star().setAge(StarBalance.ALARM_TICKS - 2));
		context.waitTicks(50);
		StarClientGameTest.shot(context, "p6-end-" + name + "-collapse-1", false);
		context.waitTicks(60);
		StarClientGameTest.shot(context, "p6-end-" + name + "-collapse-2", false);
		context.waitTicks(62);
		StarClientGameTest.shot(context, "p6-end-" + name + "-burst-1", false);
		context.waitTicks(22);
		StarClientGameTest.shot(context, "p6-end-" + name + "-burst-2", false);
		context.waitTicks(130);
		StarClientGameTest.shot(context, "p6-end-" + name + "-burst-3", false);
		server.runCommand("time set 6000");
		context.waitTicks(700);
		StarClientGameTest.shot(context, "p6-end-" + name + "-after", false);
	}

	/** Everything see-through at once, in the modes of the game that draw it in another way. */
	private static void modes(ClientGameTestContext context, TestServerContext server) {
		star(server, StarStage.YELLOW_DWARF, 60);
		StarClientGameTest.onAnchor(server, anchor -> anchor.star().set(60, 7_600, 1));
		server.runCommand("time set 18000");
		server.runCommand("gamemode creative @a");
		server.runOnServer(running -> {
			ArmorStand stand = EntityTypes.ARMOR_STAND.create(running.overworld(), EntitySpawnReason.EVENT);
			stand.snapTo(-20.5, -60, -26.5, 180, 0);
			stand.setYBodyRot(180);
			stand.setYHeadRot(180);
			dress(stand, StarTint.GIANT, 62, true, true);
			running.overworld().addFreshEntity(stand);
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.getInventory().clearContent();
			dress(player, StarTint.HEAT, 62, false, false);
		});
		for (int mode = 0; mode < 3; mode++) {
			int now = mode;
			context.runOnClient(client -> {
				if (now == 2) {
					client.options.graphicsPreset().set(net.minecraft.client.GraphicsPreset.FAST);
				} else {
					client.options.improvedTransparency().set(now == 1);
				}
			});
			StarClientGameTest.quality(now == 2 ? "auto" : "full");
			ProtostarClientGameTest.view(context, server, "-20.5 -60 -31.5 -8 4");
			context.waitTicks(40);
			server.runOnServer(running -> {
				ServerLevel level = running.overworld();
				for (int drop = 0; drop < 3; drop++) {
					StarDropEntity.launch(level, new Vec3(-22.3 + drop * 1.9, -58.6 + drop * 0.4, -27.5 + drop), new Vec3(0, 0.02, 0)).setNoGravity(true);
				}
				fr.vyral.protostar.gadget.HammerPayloads.Strike strike = new fr.vyral.protostar.gadget.HammerPayloads.Strike(ANCHOR, new Vec3(-12, -60, 2), level.getGameTime() - OrbitalHammer.FALL + 8, OrbitalHammer.Style.COLUMN, 0x9AD0FF, 0);
				net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(running.getPlayerList().getPlayers().getFirst(), strike);
			});
			context.waitTicks(14);
			StarClientGameTest.shot(context, "p6-mode-" + new String[] {"normal", "fabulous", "fast"}[now], false);
			server.runCommand("kill @e[type=protostar:star_drop]");
			context.waitTicks(60);
		}
		context.runOnClient(client -> client.options.graphicsPreset().set(net.minecraft.client.GraphicsPreset.FANCY));
		StarClientGameTest.quality("full");
		context.waitTicks(40);
		server.runCommand("kill @e[type=minecraft:armor_stand]");
	}

	private static void panels(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		interfaceShown(context, true);
		for (StarStage stage : new StarStage[] {StarStage.BLUE_GIANT, StarStage.PULSAR}) {
			star(server, stage, 80);
			ProtostarClientGameTest.view(context, server, "2.5 -60 -2.5 45 20");
			context.waitTicks(20);
			server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().openMenu((net.minecraft.world.MenuProvider) running.overworld().getBlockEntity(ANCHOR)));
			context.waitTicks(20);
			context.takeScreenshot(TestScreenshotOptions.of("p6-gui-" + stage.id()).disableCounterPrefix());
			context.runOnClient(client -> client.player.closeContainer());
			context.waitTicks(4);
		}
		server.runOnServer(running -> {
			ServerPlayer player = running.getPlayerList().getPlayers().getFirst();
			player.getInventory().clearContent();
			ItemStack[] items = {new ItemStack(ModBlocks.STAR_FORGE), new ItemStack(ModItems.STAR_STEEL), new ItemStack(ModItems.STAR_AMPOULE), bound(new ItemStack(ModItems.STELLAR_HELMET), StarTint.GIANT, 60),
					bound(new ItemStack(ModItems.STELLAR_CHESTPLATE), StarTint.HEAT, 28), new ItemStack(ModItems.STELLAR_LEGGINGS), bound(new ItemStack(ModItems.STELLAR_BOOTS), StarTint.PULSAR, 90),
					bound(OrbitalHammerItem.charged(), StarTint.GIANT, 60), new ItemStack(ModItems.SEEDS.get(StarSeed.GIANT)), new ItemStack(ModItems.SEEDS.get(StarSeed.PULSAR)),
					new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.SAIL)), new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.GAZE)), new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.TRAIL)),
					new ItemStack(ModItems.SUIT_MODULES.get(SuitModule.IMPACT))};
			for (int slot = 0; slot < items.length; slot++) {
				player.getInventory().setItem(slot, items[slot]);
			}
			dress(player, StarTint.GIANT, 62, true, true);
			player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		});
		// The helmet knows the giant over there, that is about to burst out.
		star(server, StarStage.BLUE_GIANT, 80);
		context.waitTicks(15);
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().getItemBySlot(EquipmentSlot.HEAD).set(ModComponents.STAR_LINK,
				StarLink.to(running.overworld(), StarIndex.of(running.overworld()).at(ANCHOR))));
		StarClientGameTest.onAnchor(server, anchor -> anchor.eruptNow((ServerLevel) anchor.getLevel()));
		context.waitTicks(10);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		context.takeScreenshot(TestScreenshotOptions.of("p6-hud").disableCounterPrefix());
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(5);
		context.takeScreenshot(TestScreenshotOptions.of("p6-inventory").disableCounterPrefix());
		context.setScreen(() -> null);
		server.runCommand("execute as @a run protostar tier 5");
		context.waitTicks(20);
		context.setScreen(fr.vyral.protostar.client.screen.ObservatoryScreen::new);
		context.waitTicks(10);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		context.takeScreenshot(TestScreenshotOptions.of("p6-observatory").disableCounterPrefix());
		server.runCommand("execute as @a run protostar tier 6");
		context.waitTicks(20);
		context.runOnClient(client -> client.gui.toastManager().clear());
		context.waitTicks(1);
		context.takeScreenshot(TestScreenshotOptions.of("p6-observatory-complete").disableCounterPrefix());
		context.setScreen(() -> null);
	}
}
