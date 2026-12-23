package fr.vyral.protostar.star;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.gadget.Sail;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.Rounds;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The later ages of a star: what they give, how they are chosen, what they throw, the music of the lenses, and the forge. */
public class StellarGameTest {
	private static void near(GameTestHelper helper, String what, double expected, double found, double part) {
		helper.assertTrue(Math.abs(expected - found) <= expected * part, what + ": expected " + expected + ", found " + found);
	}

	private static StarState star(StarStage stage, double mass) {
		StarState star = StarState.igniting(7);
		star.enter(StarPhase.BURNING);
		star.set(mass, 11_000, 1);
		star.become(stage);
		return star;
	}

	/** Light, then field and hydrogen at 4 E for each millibucket, as the plan announces them. */
	@GameTest
	public void theLaterStagesPayWhatTheyPromise(GameTestHelper helper) {
		double[][] giants = {{80, 0, 0, 6_305, 880}, {100, 2, 1, 12_620, 1_440}};
		for (double[] row : giants) {
			int squeeze = (int) row[1];
			double kelvin = StarBalance.settledKelvin(StarStage.BLUE_GIANT, row[0], squeeze, row[2] > 0);
			near(helper, "light of a giant", row[3], StarBalance.light(StarStage.BLUE_GIANT, row[0], kelvin, squeeze, 0), 0.01);
			near(helper, "cost of a giant", row[4], StarBalance.fieldWanted(StarStage.BLUE_GIANT, row[0], squeeze, false) + 0.6 * row[0] * 4, 0.01);
		}
		near(helper, "light of a pulsar", 7_200, StarBalance.light(StarStage.PULSAR, 60, 600_000, 0, 4), 0.001);
		near(helper, "cost of a pulsar", 224, StarBalance.fieldWanted(StarStage.PULSAR, 60, 0, false) + StarBalance.hydrogenUse(StarStage.PULSAR, 4) * 4, 0.001);
		helper.assertTrue(StarFury.of(StarStage.BLUE_GIANT, StarBalance.radius(StarStage.BLUE_GIANT, 100)).danger() >= 38, "the end of the biggest giant must be huge");
		helper.succeed();
	}

	@GameTest
	public void aNeglectedGiantOrPulsarIsGoldenAgain(GameTestHelper helper) {
		StarState light = star(StarStage.BLUE_GIANT, 80);
		light.set(59.9, light.kelvin(), 1);
		StarState cold = star(StarStage.BLUE_GIANT, 80);
		cold.set(80, 13_990, 1);
		StarState pulsar = star(StarStage.PULSAR, 60);
		pulsar.vent();
		helper.assertValueEqual(StarStage.PULSAR, pulsar.stage(), "a pulsar vented once");
		pulsar.vent();
		for (StarState star : new StarState[] {light, cold, pulsar}) {
			helper.assertValueEqual(StarStage.YELLOW_DWARF, star.stage(), "stage");
			helper.assertValueEqual(StarBalance.FALLEN_KELVIN, star.kelvin(), "temperature");
		}
		helper.succeed();
	}

	/** A save of the tier before knows nothing of eruptions, and one of today keeps all of it. */
	@GameTest
	public void starsOfTheLastTierStillLoad(GameTestHelper helper) {
		var old = JsonParser.parseString("{\"version\":1,\"stage\":\"yellow_dwarf\",\"phase\":\"burning\",\"age\":900,\"mass\":62.5,\"kelvin\":7700,\"stability\":0.8,\"shudder_in\":20,\"seed\":5,\"name\":\"Sirius\"}");
		StarState star = StarState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		helper.assertValueEqual(StarStage.YELLOW_DWARF, star.stage(), "stage");
		helper.assertValueEqual(62.5, star.mass(), "mass");
		helper.assertValueEqual(-1, star.eruptAge(), "eruption");
		star.set(85, 9_500, 1);
		star.turnInto(StarStage.PULSAR);
		star.setAge(123);
		StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, star).getOrThrow()).getOrThrow();
		helper.assertValueEqual(StarPhase.TURNING, again.phase(), "phase");
		helper.assertValueEqual(123, again.age(), "age");
		helper.assertValueEqual(StarStage.PULSAR, again.next(), "what it was becoming");
		again.become(again.next());
		again.enter(StarPhase.BURNING);
		StarState pulsar = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, again).getOrThrow()).getOrThrow();
		helper.assertValueEqual(600_000.0, pulsar.kelvin(), "temperature of a saved pulsar");
		helper.succeed();
	}

	// ---- Seeds

	private static StarAnchorBlockEntity dwarf(GameTestHelper helper, StarArena arena, double mass, double kelvin, double stability) {
		StarAnchorBlockEntity anchor = arena.ring();
		anchor.fillUp();
		StarState star = anchor.bear(arena.level());
		star.set(mass, 11_000, stability);
		star.set(mass, kelvin, stability);
		helper.assertValueEqual(StarStage.YELLOW_DWARF, star.stage(), "a dwarf to start with");
		return anchor;
	}

	@GameTest(maxTicks = 60)
	public void aSeedOneStepTooEarlyComesBack(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 79, 9_500, 1);
		double[][] giants = {{79, 9_500, 1}, {80, 8_990, 1}, {80, 9_500, 0.49}};
		double[][] pulsars = {{59, 4_500, 1}, {60, 5_010, 1}, {60, 4_500, 0.29}};
		for (double[] row : giants) {
			anchor.star().set(row[0], row[1], row[2]);
			helper.assertFalse(anchor.plant(arena.level(), StarSeed.GIANT), "a giant must not come from mass " + row[0] + ", " + row[1] + " K, " + row[2]);
		}
		for (double[] row : pulsars) {
			anchor.star().set(row[0], row[1], row[2]);
			helper.assertFalse(anchor.plant(arena.level(), StarSeed.PULSAR), "a pulsar must not come from mass " + row[0] + ", " + row[1] + " K, " + row[2]);
		}
		arena.level().setBlock(arena.anchor().above(38), Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
		anchor.star().set(80, 9_500, 1);
		helper.assertFalse(anchor.plant(arena.level(), StarSeed.GIANT), "a giant needs room");
		// Thrown for real, it is spat back whole.
		Vec3 middle = StarView.centre(arena.anchor());
		ItemEntity seed = new ItemEntity(arena.level(), middle.x + 1, middle.y, middle.z, new ItemStack(ModItems.SEEDS.get(StarSeed.GIANT)), 0, 0, 0);
		arena.level().addFreshEntity(seed);
		helper.runAfterDelay(20, () -> {
			helper.assertFalse(seed.isRemoved(), "a refused seed must come back");
			helper.assertValueEqual(1, seed.getItem().getCount(), "seeds");
			helper.assertValueEqual(StarPhase.BURNING, anchor.star().phase(), "phase");
			seed.discard();
			arena.level().setBlock(arena.anchor().above(38), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			anchor.star().set(81, 9_500, 1);
			helper.assertTrue(anchor.plant(arena.level(), StarSeed.GIANT), "with everything right, it must take");
			helper.assertFalse(anchor.plant(arena.level(), StarSeed.GIANT), "a star changes once at a time");
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 420)
	public void aThrownSeedMakesAGiant(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 85, 9_600, 0.9);
		Vec3 middle = StarView.centre(arena.anchor());
		ItemEntity seed = new ItemEntity(arena.level(), middle.x + 1, middle.y, middle.z, new ItemStack(ModItems.SEEDS.get(StarSeed.GIANT)), 0, 0, 0);
		arena.level().addFreshEntity(seed);
		double[] held = {0};
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(seed.isRemoved(), "the seed must be gone");
			helper.assertValueEqual(StarPhase.TURNING, anchor.star().phase(), "phase");
			held[0] = anchor.star().stability();
		});
		helper.runAfterDelay(200, () -> helper.assertValueEqual(held[0], anchor.star().stability(), "stability while it changes"));
		helper.runAfterDelay(20 + StarBalance.TURNING_TICKS + 5, () -> {
			helper.assertValueEqual(StarStage.BLUE_GIANT, anchor.star().stage(), "stage");
			helper.assertTrue(anchor.star().kelvin() > StarBalance.GIANT_LEAST_KELVIN, "a new giant must be hot enough to stay one");
			StarView view = StarIndex.of(arena.level()).at(arena.anchor());
			helper.assertTrue(view.centre().y - view.radius() - arena.anchor().getY() > 16, "the base under a giant must stay clear");
			arena.close();
			helper.succeed();
		});
	}

	// ---- Rhythm

	@GameTest
	public void theIrisOpensFourToTenTicksBefore(GameTestHelper helper) {
		boolean[] wanted = {false, true, true, false};
		int[] leads = {3, 4, 10, 11};
		for (int row = 0; row < leads.length; row++) {
			helper.assertValueEqual(wanted[row], Rhythm.inRhythm(leads[row]), "in rhythm " + leads[row] + " ticks before");
		}
		helper.assertValueEqual(1, Rhythm.error(3, 80), "one tick late");
		helper.assertValueEqual(-1, Rhythm.error(11, 80), "one tick early");
		helper.assertValueEqual(6, Rhythm.error(78, 80), "just after the beam");
		for (int period : new int[] {80, 64, 48, 40, 32}) {
			double before = Rhythm.angle(1_000, 13, period);
			int until = Rhythm.untilPass(1_000, 13, period, 200);
			double after = Rhythm.angle(1_000 + until, 13, period);
			helper.assertTrue(Math.abs(after - 200) <= 180.0 / period + 0.01, "the beam should be there after " + until + " ticks from " + before + ", it is at " + after);
		}
		helper.assertValueEqual(90.0, Rhythm.bearing(BlockPos.ZERO, new BlockPos(5, 0, 0)), "east");
		helper.assertTrue(Sail.push(Vec3.ZERO, new Vec3(1, 0, 0), true).x > Sail.push(Vec3.ZERO, new Vec3(1, 0, 0), false).x, "sprinting pushes more");
		helper.succeed();
	}

	/** Three lenses and two repeaters on a line: the first one is blind, and wakes the two others just in time. */
	@GameTest(maxTicks = 400)
	public void lensesWakeEachOther(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		anchor.star().become(StarStage.PULSAR);
		anchor.setValve(0);
		BlockPos row = arena.anchor().offset(0, 2, -6);
		for (int x = 0; x <= 9; x++) {
			arena.level().setBlock(row.offset(x, -1, 0), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		}
		for (int x : new int[] {0, 4, 9}) {
			arena.level().setBlock(row.offset(x, 0, 0), ModBlocks.STAR_LENS.defaultBlockState(), Block.UPDATE_ALL);
		}
		for (int x : new int[] {2, 6}) {
			// A repeater faces the side its signal comes from.
			arena.level().setBlock(row.offset(x, 0, 0), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
		}
		for (int x : new int[] {1, 3, 5, 7, 8}) {
			arena.level().setBlock(row.offset(x, 0, 0), Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
		}
		double[] most = {0};
		long[] gathered = {0};
		helper.onEachTick(() -> {
			if (anchor.star() != null) {
				anchor.fillUp();
				most[0] = Math.max(most[0], anchor.light() * 80);
				// Emptied at once, as by a good battery.
				for (int x : new int[] {0, 4, 9}) {
					if (arena.level().getBlockEntity(row.offset(x, 0, 0)) instanceof StarLensBlockEntity lens) {
						gathered[0] += lens.energy().amount();
						lens.energy().setAmount(0);
					}
				}
			}
		});
		helper.runAfterDelay(340, () -> {
			StarLensBlockEntity[] lenses = new StarLensBlockEntity[3];
			int index = 0;
			for (int x : new int[] {0, 4, 9}) {
				lenses[index++] = (StarLensBlockEntity) arena.level().getBlockEntity(row.offset(x, 0, 0));
			}
			helper.assertValueEqual(MachineStatus.PULSE_CAUGHT, lenses[1].status(), "the second lens");
			helper.assertValueEqual(MachineStatus.PULSE_CAUGHT, lenses[2].status(), "the third lens");
			helper.assertTrue(lenses[0].status() != MachineStatus.PULSE_CAUGHT, "nobody wakes the first lens");
			helper.assertTrue(gathered[0] > 0 && gathered[0] <= most[0] * 5, "never more than the light: " + gathered[0]);
			arena.close();
			helper.succeed();
		});
	}

	// ---- Eruptions

	private static AABB around(StarArena arena) {
		return new AABB(arena.anchor()).inflate(60, 80, 60);
	}

	@GameTest(maxTicks = 700)
	public void anEruptionThrowsEightDropsToTheOneWhoIsThere(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.ground();
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 80, 9_500, 1);
		anchor.star().become(StarStage.BLUE_GIANT);
		StarArena lonely = StarArena.open(helper, true);
		StarAnchorBlockEntity alone = dwarf(helper, lonely, 80, 9_500, 1);
		alone.star().become(StarStage.BLUE_GIANT);
		ServerPlayer witness = arena.witness(helper);
		Set<UUID> seen = new HashSet<>();
		Set<UUID> unseen = new HashSet<>();
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(anchor.eruptNow(arena.level()), "a giant erupts");
			helper.assertTrue(alone.eruptNow(lonely.level()), "a giant erupts");
		});
		helper.onEachTick(() -> {
			if (anchor.star() != null) {
				anchor.fillUp();
				alone.fillUp();
			}
			arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(drop -> seen.add(drop.getUUID()));
			lonely.level().getEntitiesOfClass(StarDropEntity.class, around(lonely)).forEach(drop -> unseen.add(drop.getUUID()));
		});
		helper.runAfterDelay(300, () -> helper.assertValueEqual(0, seen.size(), "drops during the warning"));
		helper.runAfterDelay(620, () -> {
			helper.assertValueEqual(Eruption.DROPS, seen.size(), "drops");
			helper.assertValueEqual(0, unseen.size(), "drops that nobody saw");
			helper.assertTrue(anchor.star().stability() < 0.78, "an eruption must cost stability, left " + anchor.star().stability());
			arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(StarDropEntity::discard);
			arena.leave(witness);
			arena.close();
			lonely.close();
			helper.succeed();
		});
	}

	@GameTest
	public void oneDropFillsOneAmpoule(GameTestHelper helper) {
		ServerPlayer first = helper.makeMockServerPlayerInLevel();
		ServerPlayer second = helper.makeMockServerPlayerInLevel();
		first.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		second.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		StarDropEntity drop = StarDropEntity.launch(helper.getLevel(), helper.absoluteVec(new Vec3(2, 3, 2)), Vec3.ZERO);
		ItemStack empties = new ItemStack(ModItems.EMPTY_AMPOULE, 3);
		ItemStack others = new ItemStack(ModItems.EMPTY_AMPOULE, 3);
		helper.assertTrue(drop.bottle(first, empties), "the first one gets it");
		helper.assertFalse(drop.bottle(second, others), "the second one finds nothing");
		helper.assertValueEqual(2, empties.getCount(), "empty ampoules left to the first");
		helper.assertValueEqual(3, others.getCount(), "empty ampoules left to the second");
		helper.assertValueEqual(1, first.getInventory().countItem(ModItems.STAR_AMPOULE), "star ampoules");
		helper.assertValueEqual(0, second.getInventory().countItem(ModItems.STAR_AMPOULE), "star ampoules of the second");
		helper.getLevel().getServer().getPlayerList().remove(first);
		helper.getLevel().getServer().getPlayerList().remove(second);
		helper.succeed();
	}

	/** A creeper gives two drops, then nothing for a while: and the drops are not eaten at birth. */
	@GameTest(maxTicks = 120)
	public void aCreeperInsideMakesItSpit(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		Set<UUID> seen = new HashSet<>();
		anchor.provoke(arena.level(), 2);
		anchor.provoke(arena.level(), 4);
		helper.onEachTick(() -> arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(drop -> seen.add(drop.getUUID())));
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(2, seen.size(), "drops");
			helper.assertValueEqual(2, arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).size(), "drops that were not eaten again");
			arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(StarDropEntity::discard);
			arena.close();
			helper.succeed();
		});
	}

	// ---- The forge

	private static StarForgeBlockEntity forge(StarArena arena) {
		return forge(arena, 3);
	}

	private static StarForgeBlockEntity forge(StarArena arena, int z) {
		BlockPos pos = arena.anchor().offset(8, 0, z);
		arena.level().setBlock(pos, ModBlocks.STAR_FORGE.defaultBlockState(), Block.UPDATE_ALL);
		StarForgeBlockEntity forge = (StarForgeBlockEntity) arena.level().getBlockEntity(pos);
		forge.setItem(0, new ItemStack(Items.NETHERITE_SCRAP, 2));
		forge.setItem(1, new ItemStack(Items.IRON_INGOT, 9));
		forge.setItem(3, new ItemStack(ModItems.STAR_AMPOULE, 1));
		return forge;
	}

	private static void holds(GameTestHelper helper, StarForgeBlockEntity forge, int scrap, int iron, int full, int empty, int steel, String when) {
		Item[] items = {Items.NETHERITE_SCRAP, Items.IRON_INGOT, ModItems.STAR_AMPOULE, ModItems.EMPTY_AMPOULE, ModItems.STAR_STEEL};
		int[] wanted = {scrap, iron, full, empty, steel};
		for (int index = 0; index < items.length; index++) {
			helper.assertValueEqual(wanted[index], forge.countItem(items[index]), items[index] + " " + when);
		}
	}

	@GameTest(maxTicks = 300)
	public void theForgeLosesNothingAndDoublesNothing(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		ServerPlayer player = arena.witness(helper);
		StarForgeBlockEntity forge = forge(arena);
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(MachineStatus.FORGE_READY, forge.status(), "status");
			helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves");
			helper.assertTrue(forge.removeItem(1, 4).isEmpty() && forge.removeItemNoUpdate(0).isEmpty(), "what flies cannot be taken");
			holds(helper, forge, 2, 9, 1, 0, 0, "in flight");
			// Written and read again in the middle of the flight, it is still in flight.
			CompoundTag saved = forge.saveWithFullMetadata(arena.level().registryAccess());
			BlockState state = arena.level().getBlockState(forge.getBlockPos());
			StarForgeBlockEntity again = (StarForgeBlockEntity) BlockEntity.loadStatic(forge.getBlockPos(), state, saved, arena.level().registryAccess());
			helper.assertValueEqual(StarForgeBlockEntity.RISING, again.phase(), "phase after a reload");
			holds(helper, again, 2, 9, 1, 0, 0, "after a reload");
			helper.assertValueEqual(0F, state.getDestroyProgress(player, arena.level(), forge.getBlockPos()), "nobody may mine it now");
			forge.hurry(arena.level());
		});
		// Called back before the first lap.
		helper.runAfterDelay(40, () -> forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON));
		helper.runAfterDelay(41, () -> forge.hurry(arena.level()));
		helper.runAfterDelay(45, () -> {
			helper.assertValueEqual(StarForgeBlockEntity.IDLE, forge.phase(), "phase after an early call");
			holds(helper, forge, 2, 9, 1, 0, 0, "after an early call");
			helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves again");
		});
		// Then the three laps, and one more.
		for (int step = 0; step < 6; step++) {
			helper.runAfterDelay(50 + step * 4, () -> {
				if (forge.phase() != StarForgeBlockEntity.IDLE && forge.laps() < 4) {
					forge.hurry(arena.level());
				}
			});
		}
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(4, forge.laps(), "laps");
			helper.assertValueEqual(4, forge.comparatorSignal(), "comparator");
			forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON);
		});
		helper.runAfterDelay(82, () -> forge.hurry(arena.level()));
		helper.runAfterDelay(86, () -> {
			helper.assertValueEqual(StarForgeBlockEntity.IDLE, forge.phase(), "phase after the work");
			holds(helper, forge, 1, 5, 0, 1, 3, "after the work");
			// A nervous star sends everything home.
			forge.setItem(3, new ItemStack(ModItems.STAR_AMPOULE));
			helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves a third time");
			anchor.star().set(60, 7_500, 0.2);
		});
		helper.runAfterDelay(90, () -> {
			helper.assertValueEqual(StarForgeBlockEntity.FALLING, forge.phase(), "a nervous star sends it home");
			forge.hurry(arena.level());
		});
		helper.runAfterDelay(95, () -> {
			holds(helper, forge, 1, 5, 1, 1, 3, "after a scare");
			// Both places of what is ready are full: nothing leaves.
			anchor.star().set(60, 7_500, 1);
			forge.setItem(StarForgeBlockEntity.RESULT, new ItemStack(ModItems.STAR_STEEL, 64));
		});
		helper.runAfterDelay(130, () -> {
			helper.assertFalse(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "without room, it stays");
			helper.assertValueEqual(MachineStatus.OUTPUT_FULL, forge.status(), "status when full");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** Six forges that dare everything at once: a healthy star gets tired, and never angry. */
	@GameTest(maxTicks = 420)
	public void sixForgesNeverBreakAStar(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		ServerPlayer player = arena.witness(helper);
		java.util.List<StarForgeBlockEntity> forges = new java.util.ArrayList<>();
		for (int number = 0; number < 6; number++) {
			forges.add(forge(arena, number * 2 - 6));
		}
		double[] least = {1};
		int[] most = {0};
		helper.runAfterDelay(30, () -> forges.forEach(forge -> helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves, says " + forge.status())));
		helper.onEachTick(() -> {
			if (anchor.star() == null) {
				return;
			}
			anchor.fillUp();
			least[0] = Math.min(least[0], anchor.star().stability());
			for (StarForgeBlockEntity forge : forges) {
				most[0] = Math.max(most[0], forge.laps());
				if (forge.phase() == StarForgeBlockEntity.RISING || forge.phase() == StarForgeBlockEntity.CIRCLING) {
					forge.hurry(arena.level());
				}
			}
		});
		// What they took is only felt little by little.
		helper.runAfterDelay(390, () -> {
			helper.assertTrue(most[0] >= 3, "they should have worked, " + most[0] + " laps");
			helper.assertTrue(least[0] > 0.05, "the star went down to " + least[0]);
			helper.assertValueEqual(StarPhase.BURNING, anchor.star().phase(), "phase");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** The one who may not touch the star may not send anything to it either. */
	@GameTest(maxTicks = 60)
	public void aStrangerForgesElsewhere(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		dwarf(helper, arena, 60, 7_500, 1);
		ServerPlayer player = arena.witness(helper);
		StarForgeBlockEntity forge = forge(arena);
		helper.runAfterDelay(30, () -> {
			var zone = fr.vyral.protostar.test.TestProtection.protect(arena.anchor(), arena.anchor());
			helper.assertFalse(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "the star belongs to somebody else");
			helper.assertValueEqual(StarForgeBlockEntity.IDLE, forge.phase(), "phase");
			fr.vyral.protostar.test.TestProtection.open(zone);
			helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it is free again");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** After a reload, the forge may wake up before its star: it waits for it a little. */
	@GameTest(maxTicks = 100)
	public void aForgeWaitsForItsStarToWakeUp(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		ServerPlayer player = arena.witness(helper);
		StarForgeBlockEntity forge = forge(arena);
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves");
			forge.hurry(arena.level());
		});
		helper.runAfterDelay(33, () -> forge.hurry(arena.level()));
		helper.runAfterDelay(37, () -> {
			helper.assertValueEqual(1, forge.laps(), "laps");
			CompoundTag saved = anchor.saveWithFullMetadata(arena.level().registryAccess());
			StarAnchorBlockEntity again = (StarAnchorBlockEntity) BlockEntity.loadStatic(arena.anchor(), arena.level().getBlockState(arena.anchor()), saved, arena.level().registryAccess());
			arena.level().setBlockEntity(again);
			helper.assertTrue(again.asleep(), "a star that has just been loaded has not looked around yet");
			forge.serverTick(arena.level());
			helper.assertValueEqual(StarForgeBlockEntity.CIRCLING, forge.phase(), "phase while the star wakes up");
		});
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(StarForgeBlockEntity.CIRCLING, forge.phase(), "phase once it is awake");
			helper.assertValueEqual(1, forge.laps(), "laps that were paid");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** Whoever wants no eruptions still needs drops to forge anything. */
	@GameTest(maxTicks = 120)
	public void withoutEruptionsACreeperStillGivesDrops(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 60, 7_500, 1);
		Set<UUID> seen = new HashSet<>();
		StarArena.set("starEruptions", false);
		anchor.provoke(arena.level(), 2);
		helper.onEachTick(() -> arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(drop -> seen.add(drop.getUUID())));
		helper.runAfterDelay(80, () -> {
			StarArena.set("starEruptions", true);
			helper.assertValueEqual(2, seen.size(), "drops");
			arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(StarDropEntity::discard);
			arena.close();
			helper.succeed();
		});
	}

	/** Somebody who may not be hurt does not burn either. */
	@GameTest
	public void aRefusedSplashDoesNotBurn(GameTestHelper helper) {
		var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.ZOMBIE, new BlockPos(3, 2, 3));
		zombie.setPermanentlyInvulnerable(true);
		StarDropEntity drop = StarDropEntity.launch(helper.getLevel(), helper.absoluteVec(new Vec3(3, 3, 3)), Vec3.ZERO);
		drop.burst(helper.getLevel(), zombie, helper.getLevel().damageSources().magic());
		helper.assertFalse(zombie.getRemainingFireTicks() > 0, "a refused hit must not burn");
		zombie.discard();
		helper.succeed();
	}

	/** The enchantments and the name of the diamond one are still there, and the new one knows its star. */
	@GameTest(maxTicks = 120)
	public void theForgeKeepsWhatWasWrittenOnTheDiamond(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		dwarf(helper, arena, 60, 7_500, 1);
		ServerPlayer player = arena.witness(helper);
		StarForgeBlockEntity forge = forge(arena);
		ItemStack diamond = new ItemStack(Items.DIAMOND_CHESTPLATE);
		diamond.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Vieille peau"));
		var protection = arena.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
		diamond.enchant(protection, 4);
		forge.setItem(0, diamond);
		forge.setItem(1, new ItemStack(ModItems.STAR_STEEL, 5));
		helper.runAfterDelay(30, () -> helper.assertTrue(forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON), "it leaves, says " + forge.status()));
		for (int step = 0; step < 5; step++) {
			helper.runAfterDelay(34 + step * 4, () -> forge.hurry(arena.level()));
		}
		helper.runAfterDelay(56, () -> forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON));
		helper.runAfterDelay(58, () -> forge.hurry(arena.level()));
		helper.runAfterDelay(64, () -> {
			ItemStack made = forge.getItem(StarForgeBlockEntity.RESULT);
			helper.assertTrue(made.is(ModItems.STELLAR_CHESTPLATE), "a chestplate, found " + made + " after " + forge.laps() + " laps");
			helper.assertValueEqual("Vieille peau", made.getHoverName().getString(), "name");
			helper.assertValueEqual(4, made.getEnchantments().getLevel(protection), "protection");
			helper.assertTrue(StarLink.of(made) != null && StarLink.of(made).anchor().pos().equals(arena.anchor()), "it knows its star");
			helper.assertTrue(StarEater.holdsSomething(made), "no star may eat it");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** One giant that erupts, sixteen lenses and four forges at work. */
	@GameTest(maxTicks = 200)
	public void aStellarBaseIsCheap(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity anchor = dwarf(helper, arena, 80, 9_500, 1);
		anchor.star().become(StarStage.BLUE_GIANT);
		ServerPlayer player = arena.witness(helper);
		java.util.List<fr.vyral.protostar.machine.MachineBlockEntity> machines = new java.util.ArrayList<>(java.util.List.of(anchor));
		for (int index = 0; index < 20; index++) {
			BlockPos pos = arena.anchor().offset(index % 10 - 5, 0, 5 + index / 10 * 3);
			arena.level().setBlock(pos, (index < 16 ? ModBlocks.STAR_LENS : ModBlocks.STAR_FORGE).defaultBlockState(), Block.UPDATE_ALL);
			if (arena.level().getBlockEntity(pos) instanceof StarForgeBlockEntity forge) {
				forge.setItem(0, new ItemStack(Items.NETHERITE_SCRAP, 2));
				forge.setItem(1, new ItemStack(Items.IRON_INGOT, 9));
				forge.setItem(3, new ItemStack(ModItems.STAR_AMPOULE, 1));
				forge.setItem(StarForgeBlockEntity.FLASKS, new ItemStack(ModItems.EMPTY_AMPOULE, 8));
			}
			machines.add((fr.vyral.protostar.machine.MachineBlockEntity) arena.level().getBlockEntity(pos));
		}
		helper.runAfterDelay(30, () -> {
			anchor.eruptNow(arena.level());
			machines.stream().filter(StarForgeBlockEntity.class::isInstance).forEach(forge -> forge.pressButton(player, StarForgeBlockEntity.LAUNCH_BUTTON));
		});
		helper.runAfterDelay(60, () -> {
			for (int warm = 0; warm < 300; warm++) {
				machines.forEach(machine -> machine.serverTick(arena.level()));
			}
			long[] spent = new long[200];
			for (int tick = 0; tick < spent.length; tick++) {
				long start = System.nanoTime();
				anchor.fillUp();
				machines.forEach(machine -> machine.serverTick(arena.level()));
				spent[tick] = System.nanoTime() - start;
			}
			double millis = Rounds.median(spent);
			fr.vyral.protostar.Protostar.LOGGER.info("Benchmark: a giant, 16 lenses and 4 forges cost {} ms per tick", String.format(java.util.Locale.ROOT, "%.3f", millis));
			helper.assertTrue(millis < 0.5, "a stellar base must cost less than 0.5 ms per tick, it costs " + millis);
			arena.level().getEntitiesOfClass(StarDropEntity.class, around(arena)).forEach(StarDropEntity::discard);
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** The biggest hole of all, then the trenches: never past the line that was shown, and never a long tick. */
	@GameTest(maxTicks = 40)
	public void theLastCratersStayInsideTheirLine(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		BlockPos anchor = arena.anchor();
		int wide = 92;
		int deep = 44;
		SingularityGameTest.wake(arena, 7);
		for (StarStage stage : new StarStage[] {StarStage.BLUE_GIANT, StarStage.PULSAR}) {
			for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-wide, -deep, -wide), anchor.offset(wide, -1, wide))) {
				arena.level().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			StarFury fury = StarFury.of(stage, StarBalance.radius(stage, 100));
			int seed = 4_321;
			BlockPos chest = anchor.offset(stage == StarStage.PULSAR ? 3 : 20, 0, 0);
			arena.level().setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
			Crater crater = new Crater(arena.level(), anchor, fury, seed, (int) StarBalance.height(stage, 100));
			long longest = 0;
			long all = 0;
			int ticks = 0;
			boolean busy = true;
			// As an alarm does, long before: the one who asks for permissions takes a moment to create.
			Crater.nobody(arena.level());
			while (busy && ticks < 700) {
				long from = System.nanoTime();
				busy = crater.tick(ticks++);
				long spent = System.nanoTime() - from;
				longest = Math.max(longest, spent);
				all += spent;
			}
			int furthest = 0;
			int deepest = 0;
			for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-wide, -deep, -wide), anchor.offset(wide, -1, wide))) {
				if (arena.level().getBlockState(pos).isAir()) {
					int x = pos.getX() - anchor.getX();
					int z = pos.getZ() - anchor.getZ();
					helper.assertTrue(fury.outward(seed, x, z) < 1, "nothing may go past the line, but " + x + ", " + z + " is gone");
					furthest = Math.max(furthest, (int) Math.sqrt(x * x + z * z));
					deepest = Math.max(deepest, anchor.getY() - pos.getY());
				}
			}
			helper.assertTrue(arena.level().getBlockState(chest).is(Blocks.CHEST) && arena.level().getBlockState(chest.below()).is(Blocks.STONE), "a chest stays on its pillar");
			fr.vyral.protostar.Protostar.LOGGER.info("Benchmark: the crater of a {} reaches {} blocks, {} deep, dug in {} ticks, {} ms on average, {} ms for the longest one (slowest column {}, end {})", stage.id(), furthest, deepest, ticks,
					String.format(java.util.Locale.ROOT, "%.2f", all / 1.0E6 / ticks),
					String.format(java.util.Locale.ROOT, "%.2f", longest / 1.0E6), String.format(java.util.Locale.ROOT, "%.2f", crater.slowestColumn / 1.0E6), String.format(java.util.Locale.ROOT, "%.2f", crater.finishing / 1.0E6));
			helper.assertTrue(stage == StarStage.PULSAR ? furthest > 40 && deepest < 14 : furthest > 75 && deepest > 34, "a " + stage.id() + " dug " + furthest + " wide and " + deepest + " deep");
			arena.level().removeBlock(chest, false);
		}
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-wide, -deep, -wide), anchor.offset(wide, 2, wide))) {
			if (!arena.level().getBlockState(pos).isAir()) {
				arena.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		arena.level().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(anchor).inflate(90, 60, 90), entity -> !(entity instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
		arena.close();
		helper.succeed();
	}

	/** Twelve drops, no more and no less, and all of them inside the hole. */
	@GameTest(maxTicks = 460)
	public void aDeadGiantLeavesTwelveDrops(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.apron();
		BlockPos anchor = arena.anchor();
		double reach = StarFury.of(StarStage.BLUE_GIANT, StarBalance.radius(StarStage.BLUE_GIANT, 100)).reach();
		Set<UUID> seen = new HashSet<>();
		helper.runAfterDelay(5, () -> StarAccident.burst(arena.level(), arena.last(StarStage.BLUE_GIANT, 100, false)));
		helper.onEachTick(() -> {
			for (StarDropEntity drop : arena.level().getEntitiesOfClass(StarDropEntity.class, new AABB(anchor).inflate(80, 90, 80))) {
				if (seen.add(drop.getUUID())) {
					double away = Math.hypot(drop.getX() - anchor.getX() - 0.5, drop.getZ() - anchor.getZ() - 0.5);
					helper.assertTrue(away < reach, "a drop appeared " + away + " blocks away, out of the hole");
				}
			}
		});
		helper.runAfterDelay(290, () -> helper.assertValueEqual(0, seen.size(), "drops while the smoke is still thick"));
		helper.runAfterDelay(430, () -> {
			helper.assertValueEqual(StarAccident.CONSOLATION_DROPS, seen.size(), "drops of consolation");
			arena.level().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(anchor).inflate(90, 90, 90), entity -> !(entity instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
			arena.removeApron();
			arena.close();
			helper.succeed();
		});
	}

	/** The trenches of a pulsar go further than its crater, and never past the line that everybody can see. */
	@GameTest
	public void aPulsarCarvesTrenches(GameTestHelper helper) {
		StarFury fury = StarFury.of(StarStage.PULSAR, StarBalance.radius(StarStage.PULSAR, 60));
		RandomSource random = RandomSource.create(3);
		for (int seed = 0; seed < 20; seed++) {
			int number = random.nextInt();
			double furthest = 0;
			double closest = 1;
			for (int step = 0; step < 720; step++) {
				double angle = step * Math.PI / 360;
				double edge = 1 / fury.outward(number, Math.cos(angle) * fury.reach(), Math.sin(angle) * fury.reach());
				furthest = Math.max(furthest, edge);
				closest = Math.min(closest, edge);
			}
			helper.assertTrue(furthest > 0.75 && furthest <= 1, "the longest trench reaches " + furthest);
			helper.assertTrue(closest > 0.2 && closest < 0.36, "the crater in the middle reaches " + closest);
		}
		helper.succeed();
	}
}
