package fr.vyral.protostar.star;

import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.progress.WholeSky;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.Wait;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The black hole: what it gives, what it wants, and how it lets go. */
public class SingularityGameTest {
	private static void near(GameTestHelper helper, String what, double expected, double found, double part) {
		helper.assertTrue(Math.abs(expected - found) <= expected * part, what + ": expected " + expected + ", found " + found);
	}

	private static StarState hole(double mass) {
		StarState star = StarState.igniting(7);
		star.enter(StarPhase.BURNING);
		star.set(90, 20_000, 1);
		star.become(StarStage.BLACK_HOLE);
		star.set(mass, 22_000, 1);
		return star;
	}

	/** Light, then field and hydrogen at 4 E for each millibucket, as the plan announces them. */
	@GameTest
	public void aHolePaysWhatItPromises(GameTestHelper helper) {
		double[][] rows = {{35, 1, 0, 0, 1_148, 694}, {60, 2, 0, 0, 2_970, 944}, {100, 4, 2, 1, 10_800, 1_960}};
		for (double[] row : rows) {
			int valve = (int) row[1];
			int squeeze = (int) row[2];
			double hydrogen = StarBalance.hydrogenUse(StarStage.BLACK_HOLE, valve);
			double kelvin = StarBalance.settledKelvin(StarStage.BLACK_HOLE, row[0], squeeze, row[3] > 0, hydrogen);
			near(helper, "light of a hole", row[4], StarBalance.light(StarStage.BLACK_HOLE, row[0], kelvin, squeeze, 0), 0.01);
			near(helper, "cost of a hole", row[5], StarBalance.fieldWanted(StarStage.BLACK_HOLE, row[0], squeeze, false) + hydrogen * 4, 0.01);
		}
		int[] reaches = {31, 56, 100};
		double[] masses = {35, 60, 100};
		for (int row = 0; row < 3; row++) {
			helper.assertValueEqual(reaches[row], StarFury.of(StarStage.BLACK_HOLE, StarBalance.radius(StarStage.BLACK_HOLE, masses[row])).danger(), "danger around a hole of mass " + masses[row]);
		}
		helper.succeed();
	}

	/** Held but forgotten, it takes eight minutes and a half to open. Fed, it only gets heavier. */
	@GameTest
	public void onlyAHungryHoleSlipsAway(GameTestHelper helper) {
		RandomSource random = RandomSource.create(1);
		StarState forgotten = hole(60);
		StarState.Supply nothing = new StarState.Supply(0, false, 0, 1);
		int ticks = 0;
		while (forgotten.stability() > 0 && ticks < 20_000) {
			forgotten.live(nothing, random);
			ticks++;
			helper.assertValueEqual(ticks >= StarBalance.FASTING_TICKS, forgotten.hungry(), "hunger after " + ticks + " ticks");
		}
		near(helper, "life of a forgotten hole", 10_200, ticks, 0.01);
		near(helper, "mass of a forgotten hole", 60, forgotten.mass(), 0.001);
		near(helper, "a cold disc", 4_000, forgotten.kelvin(), 0.01);
		StarState fed = hole(60);
		fed.set(60, 22_000, 0.5);
		for (int tick = 0; tick < 1_200; tick++) {
			fed.live(new StarState.Supply(20, false, 0, 1), random);
		}
		near(helper, "mass of a fed hole", 60.6, fed.mass(), 0.001);
		near(helper, "stability of a fed hole", 0.75, fed.stability(), 0.01);
		// A single meal is enough to be quiet for a while.
		for (int tick = 0; tick < 700; tick++) {
			fed.live(nothing, random);
		}
		fed.feast();
		helper.assertFalse(fed.hungry(), "it has just eaten");
		helper.succeed();
	}

	@GameTest
	public void twoPurgesGiveTheDwarfBack(GameTestHelper helper) {
		StarState star = hole(60);
		star.vent();
		helper.assertValueEqual(StarStage.BLACK_HOLE, star.stage(), "after one purge");
		star.vent();
		helper.assertValueEqual(StarStage.YELLOW_DWARF, star.stage(), "after two purges");
		near(helper, "mass", 40, star.mass(), 0.001);
		near(helper, "heat", 8_000, star.kelvin(), 0.001);
		helper.succeed();
	}

	private static StarAnchorBlockEntity anchor(GameTestHelper helper, StarArena arena, StarStage stage, double mass, double kelvin) {
		StarAnchorBlockEntity anchor = arena.ring();
		anchor.fillUp();
		StarState star = anchor.bear(arena.level());
		star.set(90, 20_000, 1);
		star.become(stage);
		star.set(mass, kelvin, 1);
		return anchor;
	}

	private static ItemEntity drop(StarArena arena, Vec3 place, ItemStack stack) {
		ItemEntity item = new ItemEntity(arena.level(), place.x, place.y, place.z, stack, 0, 0, 0);
		arena.level().addFreshEntity(item);
		return item;
	}

	/** Only a calm, heavy giant with room around takes the iron heart. Refused, it comes back whole. */
	@GameTest(maxTicks = 560)
	public void theIronHeartOnlyStopsAGiant(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = anchor(helper, arena, StarStage.YELLOW_DWARF, 95, 9_500);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.IRON_HEART), "a dwarf must not become a hole");
		anchor.star().become(StarStage.BLUE_GIANT);
		anchor.star().set(89, 20_000, 1);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.IRON_HEART), "too light");
		anchor.star().set(95, 20_000, 0.59);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.IRON_HEART), "too nervous");
		anchor.star().set(95, 20_000, 1);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.GIANT), "a giant does not take the seed of a giant");
		anchor.star().announce(arena.level().getRandom());
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.IRON_HEART), "not during an eruption");
		anchor.star().calmDown();
		BlockPos rim = arena.anchor().offset(14, 26 + 6, 0);
		arena.level().setBlock(rim, Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.IRON_HEART), "the disc needs room");
		ItemEntity refused = drop(arena, anchor.middle().add(1, 0, 0), new ItemStack(ModItems.SEEDS.get(StarSeed.IRON_HEART)));
		Wait.after(helper, 20, () -> {
			helper.assertTrue(!refused.isRemoved() && refused.getItem().getCount() == 1, "a refused heart must come back");
			refused.discard();
			arena.level().setBlock(rim, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			anchor.star().set(95, 20_000, 1);
			drop(arena, anchor.middle().add(1, 0, 0), new ItemStack(ModItems.SEEDS.get(StarSeed.IRON_HEART)));
		});
		Wait.after(helper, 60, () -> helper.assertValueEqual(StarPhase.TURNING, anchor.star().phase(), "phase"));
		Wait.after(helper, 60 + StarBalance.HOLE_TURNING_TICKS, () -> {
			helper.assertValueEqual(StarStage.BLACK_HOLE, anchor.star().stage(), "stage");
			helper.assertValueEqual(StarPhase.BURNING, anchor.star().phase(), "phase");
			arena.close();
			helper.succeed();
		});
	}

	/** It eats everything but what belongs to somebody, gets heavier from anything, and lets a player go through it unhurt. */
	@GameTest(maxTicks = 500)
	public void aHoleEatsEverythingExceptWhatMatters(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = anchor(helper, arena, StarStage.BLACK_HOLE, 60, 22_000);
		anchor.setValve(0);
		Wait.until(helper, "a ring that is awake", 300, () -> !anchor.asleep() && anchor.star() != null, () -> feast(helper, arena, anchor));
	}

	private static void feast(GameTestHelper helper, StarArena arena, StarAnchorBlockEntity anchor) {
		anchor.star().set(60, 22_000, 1);
		Vec3 rim = anchor.middle().add(anchor.star().radius() * 2, 0, 0);
		ItemEntity cobble = drop(arena, rim, new ItemStack(Items.COBBLESTONE, 64));
		ItemStack filled = new ItemStack(Items.CHEST);
		filled.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND, 3))));
		ItemEntity chest = drop(arena, rim.add(0, 1, 0), filled);
		ItemEntity heart = drop(arena, rim.add(0, -1, 0), new ItemStack(ModItems.SEEDS.get(StarSeed.IRON_HEART)));
		ServerPlayer diver = arena.witness(helper);
		diver.setGameMode(GameType.SURVIVAL);
		diver.setHealth(6);
		Wait.after(helper, 30, () -> diver.snapTo(anchor.middle().x, anchor.middle().y - 1.5, anchor.middle().z));
		Wait.after(helper, 33, () -> {
			helper.assertTrue(cobble.isRemoved(), "cobblestone is food for a hole");
			helper.assertFalse(chest.isRemoved() || heart.isRemoved(), "a full chest and a heart must be spat back");
			helper.assertValueEqual(6F, diver.getHealth(), "health of the diver");
			helper.assertTrue(diver.position().distanceTo(anchor.middle()) > 400, "the diver must have come out very far away, not at " + diver.position());
			helper.assertFalse(diver.isOnFire(), "a hole does not burn");
		});
		Wait.after(helper, 150, () -> {
			near(helper, "mass after 64 cobblestones", 60.128, anchor.star().mass(), 0.001);
			helper.assertFalse(anchor.star().hungry(), "it has eaten");
			arena.close();
			helper.succeed();
		});
	}

	/** Two pieces for the three laps and one that was dared, one point of mass each lap, and the glass comes back. */
	@GameTest(maxTicks = 560)
	public void exoticMatterIsOnlyForgedAroundAHole(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = anchor(helper, arena, StarStage.YELLOW_DWARF, 60, 7_500);
		ServerPlayer player = arena.witness(helper);
		BlockPos pos = arena.anchor().offset(8, 0, 3);
		arena.level().setBlock(pos, ModBlocks.STAR_FORGE.defaultBlockState(), Block.UPDATE_ALL);
		StarForgeBlockEntity forge = (StarForgeBlockEntity) arena.level().getBlockEntity(pos);
		forge.setItem(0, new ItemStack(ModItems.PLASMA_AMPOULE, 2));
		forge.setItem(1, new ItemStack(Items.ENDER_PEARL, 5));
		Wait.until(helper, "a forge that asks for a hole", 200, () -> forge.status() == MachineStatus.NEEDS_HOLE, () -> exotic(helper, arena, anchor, forge, player));
	}

	private static void exotic(GameTestHelper helper, StarArena arena, StarAnchorBlockEntity anchor, StarForgeBlockEntity forge, ServerPlayer player) {
		Wait.after(helper, 1, () -> {
			anchor.star().become(StarStage.BLACK_HOLE);
			anchor.star().set(41, 22_000, 1);
			anchor.setValve(0);
		});
		Wait.after(helper, 60, () -> {
			helper.assertValueEqual(MachineStatus.HOLE_TOO_LIGHT, forge.status(), "around a light hole");
			anchor.star().set(50, 22_000, 1);
		});
		Wait.after(helper, 90, () -> helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves, says " + forge.status()));
		for (int step = 0; step < 12; step++) {
			Wait.after(helper, 95 + step * 4, () -> {
				if (forge.phase() != StarForgeBlockEntity.IDLE && forge.laps() < 4) {
					forge.hurry(arena.level());
				}
			});
		}
		Wait.after(helper, 150, () -> {
			helper.assertValueEqual(4, forge.laps(), "laps");
			forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON);
			forge.hurry(arena.level());
		});
		Wait.after(helper, 290, () -> {
			helper.assertValueEqual(2, forge.countItem(ModItems.EXOTIC_MATTER), "exotic matter");
			helper.assertValueEqual(1, forge.countItem(ModItems.PLASMA_AMPOULE), "ampoules left");
			helper.assertValueEqual(1, forge.countItem(ModItems.EMPTY_AMPOULE), "glass given back");
			helper.assertValueEqual(3, forge.countItem(Items.ENDER_PEARL), "pearls left");
			helper.assertTrue(anchor.star().mass() < 49 && anchor.star().stage() == StarStage.BLACK_HOLE, "it must have lost weight, not its stage: " + anchor.star().mass());
			ItemEntity floating = drop(arena, Vec3.atCenterOf(arena.anchor().above(3)), new ItemStack(ModItems.EXOTIC_MATTER));
			helper.assertTrue(floating.isNoGravity(), "exotic matter does not fall");
			floating.discard();
			arena.close();
			helper.succeed();
		});
	}

	// ---- Its end

	/** All the land that the biggest ones reach. */
	static void wake(StarArena arena, int chunks) {
		for (int x = -chunks; x <= chunks; x++) {
			for (int z = -chunks; z <= chunks; z++) {
				arena.level().getChunk(net.minecraft.core.SectionPos.blockToSectionCoord(arena.anchor().getX()) + x, net.minecraft.core.SectionPos.blockToSectionCoord(arena.anchor().getZ()) + z);
			}
		}
	}

	// ---- The end

	/** Every point lit, and only then, the sky waits outside. It ends when it was seen, or when somebody sneaks away from it. */
	@GameTest(maxTicks = 700)
	public void theWholeSkyComesOnceEverythingIsLit(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerPlayer player = arena.witness(helper);
		var server = arena.level().getServer();
		var whole = server.getAdvancements().get(WholeSky.ID);
		helper.assertTrue(whole != null, "the last advancement must exist");
		int[] points = {0};
		for (var star : server.getAdvancements().getAllAdvancements()) {
			String path = star.id().getPath();
			if (star.id().getNamespace().equals(Protostar.MOD_ID) && path.contains("/") && WholeSky.TIERS.contains(path.substring(0, path.indexOf('/'))) && !path.equals("spark/root")) {
				helper.assertFalse(WholeSky.allLit(server, player), "one is still missing: " + path);
				points[0]++;
				for (String criterion : player.getAdvancements().getOrStartProgress(star).getRemainingCriteria()) {
					player.getAdvancements().award(star, criterion);
				}
			}
		}
		for (String criterion : player.getAdvancements().getOrStartProgress(server.getAdvancements().get(Protostar.id("spark/root"))).getRemainingCriteria()) {
			player.getAdvancements().award(server.getAdvancements().get(Protostar.id("spark/root")), criterion);
		}
		Protostar.LOGGER.info("The whole sky holds {} points", points[0] + 1);
		helper.assertTrue(WholeSky.allLit(server, player), "everything is lit");
		// Under a roof, nothing starts.
		BlockPos roof = player.blockPosition().above(6);
		arena.level().setBlock(roof, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		Wait.after(helper, 130, () -> {
			helper.assertFalse(WholeSky.watching(player), "not under a roof");
			helper.assertFalse(player.getAdvancements().getOrStartProgress(whole).isDone(), "not seen yet");
			arena.level().setBlock(roof, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		});
		Wait.until(helper, "the last show", 500, () -> WholeSky.watching(player), () -> Wait.after(helper, 40, () -> {
			helper.assertTrue(WholeSky.watching(player), "it goes on for a minute");
			player.setShiftKeyDown(true);
			Wait.after(helper, 3, () -> {
				helper.assertFalse(WholeSky.watching(player), "sneaking ends it");
				helper.assertTrue(player.getAdvancements().getOrStartProgress(whole).isDone(), "and the sky stays");
				arena.leave(player);
				arena.close();
				helper.succeed();
			});
		}));
	}

	/** Sneaking only skips the ending when it begins after the start. */
	@GameTest(maxTicks = 100)
	public void aPlayerAlreadySneakingStillSeesTheEnding(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setShiftKeyDown(true);
		WholeSky.start(player);
		Wait.after(helper, 40, () -> {
			helper.assertTrue(WholeSky.watching(player), "the one who was already sneaking watches");
			player.setShiftKeyDown(false);
		});
		Wait.after(helper, 42, () -> player.setShiftKeyDown(true));
		Wait.after(helper, 45, () -> {
			helper.assertFalse(WholeSky.watching(player), "a new sneak ends it");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void dyingDoesNotUseUpTheEnding(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		WholeSky.start(player);
		Wait.after(helper, 5, () -> player.setHealth(0));
		Wait.after(helper, 8, () -> unseen(helper, player));
	}

	@GameTest(maxTicks = 100)
	public void leavingForTheNetherDoesNotUseUpTheEnding(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		if (nether == null) {
			helper.succeed();
			return;
		}
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		WholeSky.start(player);
		Wait.after(helper, 5, () -> player.teleport(new TeleportTransition(nether, new Vec3(0.5, 90, 0.5), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING)));
		Wait.after(helper, 8, () -> unseen(helper, player));
	}

	private static void unseen(GameTestHelper helper, ServerPlayer player) {
		helper.assertFalse(WholeSky.watching(player), "the show stops");
		var whole = helper.getLevel().getServer().getAdvancements().get(WholeSky.ID);
		var seen = player.getAdvancements().getOrStartProgress(whole).getCriterion(WholeSky.SEEN);
		helper.assertTrue(seen == null || !seen.isDone(), "and it has not been seen");
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	/** What the last version wrote, without any of the new fields. */
	@GameTest
	public void olderSavesStillLoad(GameTestHelper helper) {
		String saved = "{\"version\":2,\"stage\":\"blue_giant\",\"phase\":\"burning\",\"age\":900,\"mass\":88.5,\"kelvin\":21000.0,\"stability\":0.9,\"shudder_in\":2000,\"seed\":12,\"name\":\"Suzie\","
				+ "\"later\":{\"next\":\"blue_giant\",\"erupt_in\":3000,\"erupt_age\":-1,\"direction\":3,\"provoked_ago\":50,\"spin\":0,\"turned\":0}}";
		StarState star = StarState.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(saved)).getOrThrow();
		helper.assertValueEqual(StarStage.BLUE_GIANT, star.stage(), "stage");
		helper.assertValueEqual("Suzie", star.name(), "name");
		near(helper, "mass", 88.5, star.mass(), 0.001);
		StarState hole = hole(70);
		for (int tick = 0; tick < 650; tick++) {
			hole.live(new StarState.Supply(0, false, 0, 1), RandomSource.create(2));
		}
		StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, hole).getOrThrow()).getOrThrow();
		helper.assertTrue(again.hungry() && again.stage() == StarStage.BLACK_HOLE, "a hungry hole stays hungry after a reload");
		helper.succeed();
	}
}
