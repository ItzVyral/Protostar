package fr.vyral.protostar.dome;

import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.command.DomeCommand;
import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarArena;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarStage;
import java.util.Random;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

/** The controlled explosion, from the button of the console to the last lock: what it asks, what it costs, and that luck cannot be tried twice. */
public class ExperimentGameTest {
	private static void near(GameTestHelper helper, String what, double wanted, double found) {
		helper.assertTrue(Math.abs(wanted - found) < 1.0E-6, what + ": " + found + ", wanted " + wanted);
	}

	/** Five in a hundred at worst, sixty before anything is thrown, seventy-five at the very most. */
	@GameTest
	public void theChanceIsWhatWasPromised(GameTestHelper helper) {
		near(helper, "the worst", 0.05, Experiment.chance(60, 0, 0.5));
		near(helper, "the best before the start", 0.60, Experiment.chance(100, 1, 1));
		Experiment best = new Experiment(5, 100, Experiment.chance(100, 1, 1), 0.7499, 0);
		int age = 0;
		for (; age <= Experiment.SQUEEZE; age++) {
			best.push(age, true);
		}
		helper.assertValueEqual(Experiment.BULGES, best.caught(), "bulges pushed back");
		near(helper, "the very best", 0.75, best.chance());
		helper.assertValueEqual(Experiment.Outcome.HOLE, best.decide(), "just enough luck");
		Experiment lazy = new Experiment(5, 100, Experiment.chance(100, 1, 1), 0.7499, 0.9);
		for (age = 0; age <= Experiment.SQUEEZE; age++) {
			lazy.push(age, false);
		}
		helper.assertValueEqual(Experiment.Outcome.CONTAINED, lazy.decide(), "the same luck without the bulges");
		for (int seed = -50; seed < 50; seed++) {
			for (int bulge = 1; bulge < Experiment.BULGES; bulge++) {
				helper.assertTrue(Experiment.bulgeSide(seed, bulge) != Experiment.bulgeSide(seed, bulge - 1), "two bulges in a row at the same place, seed " + seed);
			}
		}
		// Whatever is drawn stays drawn.
		Random random = new Random(12);
		int[] ends = new int[3];
		for (int draw = 0; draw < 6_000; draw++) {
			Experiment one = new Experiment(draw, 80, 0.4, random.nextDouble(), random.nextDouble());
			Experiment again = Experiment.CODEC.parse(JsonOps.INSTANCE, Experiment.CODEC.encodeStart(JsonOps.INSTANCE, one).getOrThrow()).getOrThrow();
			helper.assertValueEqual(one.decide(), again.decide(), "after a reload");
			ends[one.decide().ordinal()]++;
		}
		helper.assertTrue(Math.abs(ends[0] / 6_000.0 - 0.4) < 0.03 && Math.abs(ends[1] / 6_000.0 - 0.39) < 0.03 && Math.abs(ends[2] / 6_000.0 - 0.21) < 0.03, "the shares: " + java.util.Arrays.toString(ends));
		helper.succeed();
	}

	private record Hall(StarArena arena, ServerLevel level, StarAnchorBlockEntity anchor, DomeCoreBlockEntity dome) {
		HoleFight fight() {
			return anchor.experiment().fight();
		}

		Vec3 floor(double x, double z) {
			return DomeShape.middle(arena.anchor()).add(x, 0, z);
		}

		/** Its land comes when it can: nothing can be asked of a ring that sleeps. */
		void awake(GameTestHelper helper) {
			helper.assertFalse(anchor.asleep() || dome.asleep(), "still asleep");
		}

		void close() {
			if (anchor.star() != null) {
				Laboratory.sweep(level, arena.anchor());
				anchor.extinguish(level);
			}
			DomeGameTest.close(arena);
		}
	}

	private static Hall open(GameTestHelper helper) {
		StarArena arena = DomeGameTest.open(helper);
		StarAnchorBlockEntity anchor = arena.core();
		return new Hall(arena, arena.level(), anchor, DomeCommand.build(arena.level(), arena.anchor(), true, true));
	}

	private static void giant(Hall hall) {
		hall.dome.ripen(hall.level);
		hall.anchor.bear(hall.level).set(90, 20_000, 1);
		hall.anchor.star().become(StarStage.BLUE_GIANT);
		hall.anchor.star().set(80, 21_000, 0.95);
	}

	private static ServerPlayer helmsman(GameTestHelper helper, Hall hall) {
		ServerPlayer player = hall.arena.witness(helper);
		player.setGameMode(GameType.CREATIVE);
		player.setNoGravity(true);
		player.getAbilities().flying = false;
		Vec3 at = hall.floor(3, 3);
		player.snapTo(at.x, at.y, at.z);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.HELM));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		return player;
	}

	/** Turns the eyes of somebody towards a rib, or to the sky for -1. */
	private static void look(ServerPlayer player, Hall hall, int side) {
		if (side < 0) {
			player.setXRot(-85);
			return;
		}
		Vec3 way = DomeShape.middle(hall.arena.anchor()).add(DomeShape.at(DomeShape.angle(side), 50, 0)).subtract(player.position());
		player.setXRot(-10);
		player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
	}

	/** The rib to push from: the one that the hole is the closest to. */
	private static void hold(ServerPlayer player, Hall hall) {
		HoleFight fight = hall.fight();
		double x = fight.x() + fight.speedX() * 0.5;
		double z = fight.z() + fight.speedZ() * 0.5;
		look(player, hall, Math.hypot(x, z) < 0.1 ? -1 : DomeShape.side(DomeShape.angleOf(x, z)));
	}

	/** Arming asks for everything, and the heart is only taken then. Then five bulges, the night, and a hole that fights. */
	@GameTest(maxTicks = 700)
	public void theWholeDareUpToTheFight(GameTestHelper helper) {
		Hall hall = open(helper);
		ServerPlayer player = helmsman(helper, hall);
		helper.startSequence().thenWaitUntil(() -> hall.awake(helper)).thenExecute(() -> {
			helper.assertTrue(hall.dome.arm(hall.level) != null, "nothing to arm without a giant");
			giant(hall);
		}).thenExecuteAfter(4, () -> {
			helper.assertFalse(hall.anchor.plant(hall.level, StarSeed.IRON_HEART), "not before it is armed");
			hall.dome.energy().setAmount(hall.dome.energy().capacity() / 3);
			helper.assertTrue(hall.dome.arm(hall.level) != null, "not with a third of the reserve");
			hall.dome.fillUp();
			helper.assertTrue(hall.dome.arm(hall.level) == null && hall.dome.armed() && hall.dome.closing(), "armed, and the shutters close");
			helper.assertTrue(hall.anchor.plant(hall.level, StarSeed.IRON_HEART), "the heart is taken");
			helper.assertTrue(!hall.anchor.plant(hall.level, StarSeed.IRON_HEART), "one is enough");
			helper.assertValueEqual(StarPhase.SQUEEZING, hall.anchor.star().phase(), "phase");
			double chance = hall.anchor.experiment().chance();
			helper.assertTrue(Math.abs(chance - 0.4) < 0.001, "chance " + chance);
			hall.anchor.star().setAge(55);
			look(player, hall, Experiment.bulgeSide(hall.anchor.experiment().seed(), 0));
		}).thenExecuteAfter(80, () -> {
			helper.assertValueEqual(1, hall.anchor.experiment().caught(), "the first bulge was pushed back");
			CompoundTag saved = hall.anchor.saveWithFullMetadata(hall.level.registryAccess());
			StarAnchorBlockEntity again = new StarAnchorBlockEntity(hall.anchor.getBlockPos(), hall.anchor.getBlockState());
			again.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, hall.level.registryAccess(), saved));
			helper.assertTrue(again.star().phase() == StarPhase.SQUEEZING && again.experiment() != null && again.experiment().caught() == 1, "the same after a reload");
			helper.assertValueEqual(hall.anchor.experiment().decide(), again.experiment().decide(), "the luck after a reload");
			hall.anchor.experiment().force(Experiment.Outcome.HOLE);
			hall.anchor.star().setAge(Experiment.SQUEEZE - 1);
		}).thenExecuteAfter(4, () -> {
			helper.assertValueEqual(StarPhase.TURNING, hall.anchor.star().phase(), "the night");
			hall.anchor.star().setAge(StarBalance.HOLE_TURNING_TICKS - 10);
		}).thenExecuteAfter(14, () -> {
			helper.assertValueEqual(StarPhase.STRUGGLING, hall.anchor.star().phase(), "it fights");
			helper.assertValueEqual(StarStage.BLACK_HOLE, hall.anchor.star().stage(), "stage");
			helper.assertTrue(Math.abs(hall.anchor.star().mass() - 72) < 0.05, "its mass: " + hall.anchor.star().mass());
			// Somebody who looks at the right rib keeps it in the middle.
		}).thenExecuteFor(200, () -> hold(player, hall)).thenExecute(() -> {
			helper.assertTrue(hall.fight().offset() < 0.6, "held with the eyes: " + hall.fight().offset());
			near(helper, "the stability is the grip", hall.fight().grip(), hall.anchor.star().stability());
			hall.arena.leave(player);
			hall.close();
		}).thenSucceed();
	}

	/** Slag on a cannon that somebody breaks, a hunger that anything calms, a strike that one kneels under, and nobody: it waits. */
	@GameTest(maxTicks = 900)
	public void everyThreatHasItsAnswer(GameTestHelper helper) {
		Hall hall = open(helper);
		ServerPlayer player = helmsman(helper, hall);
		int[] age = {0};
		helper.startSequence().thenWaitUntil(() -> hall.awake(helper)).thenExecute(() -> {
			giant(hall);
			helper.assertTrue(hall.anchor.dareNow(hall.level), "dared");
			hall.anchor.experiment().force(Experiment.Outcome.HOLE);
			hall.anchor.star().setAge(Experiment.SQUEEZE - 1);
		}).thenExecuteAfter(4, () -> hall.anchor.star().setAge(StarBalance.HOLE_TURNING_TICKS - 2)).thenExecuteAfter(6, () -> {
			// The slag, laid as it would be by the hole.
			Laboratory.landSlag(hall.level, hall.arena.anchor(), 2);
			helper.assertTrue(Laboratory.hasSlag(hall.level, hall.arena.anchor(), 2) && !Laboratory.hasSlag(hall.level, hall.arena.anchor(), 3), "slag on the second cannon only");
			BlockPos found = null;
			for (BlockPos pos : BlockPos.betweenClosed(hall.arena.anchor().offset(38, 28, -6), hall.arena.anchor().offset(50, 34, 6))) {
				found = hall.level.getBlockState(pos).is(ModBlocks.SINGULAR_SLAG) ? pos.immutable() : found;
			}
			helper.assertTrue(found != null && hall.level.getBlockState(found.below()).is(ModBlocks.WALKWAY), "it lies on the balcony, not on " + found);
			hall.level.destroyBlock(found, true);
			helper.assertFalse(Laboratory.hasSlag(hall.level, hall.arena.anchor(), 2), "broken");
			// What feeds it.
			Vec3 at = hall.floor(8, 2);
			for (ItemStack stack : new ItemStack[] {new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIRT), new ItemStack(ModItems.SEEDS.get(StarSeed.GIANT))}) {
				ItemEntity item = new ItemEntity(hall.level, at.x, at.y + 1, at.z, stack, 0, 0, 0);
				item.setNoGravity(true);
				hall.level.addFreshEntity(item);
			}
		}).thenExecuteAfter(12, () -> {
			helper.assertValueEqual(4, Laboratory.bites(hall.level, hall.anchor), "a stack is three bites, a block of dirt is one, a seed is spared");
			helper.assertValueEqual(0, Laboratory.bites(hall.level, hall.anchor), "eaten once");
			// The strike.
			player.setShiftKeyDown(true);
			helper.assertFalse(Laboratory.strike(hall.level, hall.arena.anchor(), hall.anchor.middle()), "who kneels stays there");
			player.setShiftKeyDown(false);
			player.setDeltaMovement(Vec3.ZERO);
			helper.assertTrue(Laboratory.strike(hall.level, hall.arena.anchor(), hall.anchor.middle()), "who stands is thrown");
			helper.assertTrue(player.getDeltaMovement().horizontalDistance() > 1, "thrown far");
			player.setDeltaMovement(Vec3.ZERO);
			player.startUsingItem(InteractionHand.MAIN_HAND);
			// Behind a pylon.
			Vec3 behind = hall.floor(0.2, -18);
			player.snapTo(behind.x, behind.y, behind.z);
			helper.assertFalse(Laboratory.strike(hall.level, hall.arena.anchor(), DomeShape.middle(hall.arena.anchor()).add(0, 30, 0)), "a pylon is a shelter");
			// Nobody at all: it waits.
			player.snapTo(behind.x + 2_000, behind.y, behind.z);
		}).thenExecuteAfter(10, () -> age[0] = hall.fight().age()).thenExecuteAfter(60, () -> {
			helper.assertValueEqual(age[0], hall.fight().age(), "age of a fight without anybody");
			Vec3 back = hall.floor(3, 3);
			player.snapTo(back.x, back.y, back.z);
		}).thenExecuteAfter(60, () -> helper.assertValueEqual(age[0], hall.fight().age(), "five seconds to come back")).thenExecuteAfter(70, () -> {
			helper.assertTrue(hall.fight().age() > age[0], "then it goes on");
			hall.arena.leave(player);
			hall.close();
		}).thenSucceed();
	}

	/** Lost: thirty seconds of alarm, and the helm may still catch it. Won: three locks, and it is an ordinary hole. */
	@GameTest(maxTicks = 1_200)
	public void aLastChanceThenThreeLocks(GameTestHelper helper) {
		Hall hall = open(helper);
		ServerPlayer player = helmsman(helper, hall);
		var start = helper.startSequence().thenWaitUntil(() -> hall.awake(helper)).thenExecute(() -> {
			giant(hall);
			hall.anchor.dareNow(hall.level);
			hall.anchor.experiment().force(Experiment.Outcome.HOLE);
			hall.anchor.star().setAge(Experiment.SQUEEZE - 1);
		}).thenExecuteAfter(4, () -> hall.anchor.star().setAge(StarBalance.HOLE_TURNING_TICKS - 2)).thenExecuteAfter(6, () -> {
			helper.assertValueEqual(StarPhase.STRUGGLING, hall.anchor.star().phase(), "it fights");
			hall.fight().setGrip(0);
		}).thenExecuteAfter(3, () -> {
			helper.assertValueEqual(StarPhase.ALARM, hall.anchor.star().phase(), "the alarm");
			hall.fight().setGrip(0.24);
		}).thenExecuteFor(60, () -> {
			if (hall.anchor.star().phase() == StarPhase.ALARM) {
				hold(player, hall);
			}
		}).thenExecute(() -> {
			helper.assertValueEqual(StarPhase.STRUGGLING, hall.anchor.star().phase(), "caught");
			helper.assertTrue(hall.fight().stage() == HoleFight.Stage.WAVE, "it goes on");
		});
		for (int lock = 0; lock < HoleFight.WAVES; lock++) {
			int number = lock;
			start = start.thenExecute(() -> {
				hall.fight().setGrip(0.8);
				hall.fight().openLock();
			}).thenExecuteFor(150, () -> {
				if (hall.anchor.experiment() != null && hall.fight().wave() == number && hall.fight().stage() == HoleFight.Stage.LOCK) {
					hold(player, hall);
				}
			}).thenExecute(() -> helper.assertTrue(hall.anchor.experiment() == null ? number == HoleFight.WAVES - 1 : hall.fight().wave() == number + 1, "lock " + (number + 1) + " is closed"));
		}
		start.thenExecuteAfter(4, () -> {
			helper.assertValueEqual(StarPhase.BURNING, hall.anchor.star().phase(), "held for good");
			helper.assertValueEqual(StarStage.BLACK_HOLE, hall.anchor.star().stage(), "stage");
			helper.assertFalse(hall.dome.closing(), "the shutters open on the land");
			hall.arena.leave(player);
			hall.close();
		}).thenSucceed();
	}

	/** Held for good, or nearly: a heavy hole jumps now and then. Whoever looks at the right rib in time loses nothing. */
	@GameTest(maxTicks = 1_700)
	public void aHeldHoleStillJolts(GameTestHelper helper) {
		Hall hall = open(helper);
		ServerPlayer player = helmsman(helper, hall);
		double[] before = {0};
		helper.startSequence().thenWaitUntil(() -> hall.awake(helper)).thenExecute(() -> {
			giant(hall);
			hall.anchor.star().become(StarStage.BLACK_HOLE);
			hall.anchor.star().set(85, 22_000, 0.9);
			player.stopUsingItem();
		}).thenExecuteAfter(4, hall.anchor::joltNow).thenExecuteAfter(4, () -> helper.assertTrue(hall.anchor.joltSide() >= 0, "announced, asleep: " + hall.anchor.asleep() + ", grip " + hall.dome.grip())).thenExecuteAfter(740, () -> {
			helper.assertTrue(hall.anchor.joltSide() >= 0, "it lasts eight seconds");
			hall.anchor.star().feast();
			before[0] = hall.anchor.star().stability();
		}).thenExecuteAfter(24, () -> {
			helper.assertTrue(hall.anchor.joltSide() < 0, "over");
			double lost = before[0] - hall.anchor.star().stabilityLeft();
			helper.assertTrue(lost > 0.2 && lost < 0.35, "nobody held it, it lost " + lost);
			hall.anchor.star().set(85, 22_000, 0.9);
			hall.anchor.star().feast();
			hall.anchor.joltNow();
			player.startUsingItem(InteractionHand.MAIN_HAND);
		}).thenExecuteAfter(4, () -> look(player, hall, hall.anchor.joltSide())).thenExecuteAfter(640, () -> {
			helper.assertTrue(hall.anchor.joltSide() < 0, "held, it is over at once");
			helper.assertTrue(hall.anchor.star().stability() > 0.85, "and nothing was lost: " + hall.anchor.star().stability());
			hall.arena.leave(player);
			hall.close();
		}).thenSucceed();
	}

	/** The two other ends: a pulsar, or nothing but two ribs less. Never a crater. */
	@GameTest(maxTicks = 700)
	public void theOtherEndsCostNoGround(GameTestHelper helper) {
		Hall hall = open(helper);
		ServerPlayer player = helmsman(helper, hall);
		BlockPos witness = hall.arena.anchor().offset(12, 0, 5);
		hall.level.setBlock(witness, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
		helper.startSequence().thenWaitUntil(() -> hall.awake(helper)).thenExecute(() -> {
			giant(hall);
			hall.anchor.dareNow(hall.level);
			hall.anchor.experiment().force(Experiment.Outcome.PULSAR);
			hall.anchor.star().setAge(Experiment.SQUEEZE - 1);
		}).thenExecuteAfter(4, () -> hall.anchor.star().setAge(StarBalance.HOLE_REVEAL - 2)).thenExecuteAfter(150, () -> {
			helper.assertValueEqual(StarStage.PULSAR, hall.anchor.star().stage(), "stage");
			helper.assertTrue(hall.anchor.star().phase() == StarPhase.BURNING && hall.anchor.experiment() == null, "an ordinary pulsar");
			helper.assertTrue(hall.anchor.star().mass() <= 60.001, "a light one");
			hall.dome.fillUp();
			hall.anchor.star().set(90, 20_000, 1);
			hall.anchor.star().become(StarStage.BLUE_GIANT);
			hall.anchor.star().set(80, 21_000, 1);
			hall.anchor.dareNow(hall.level);
			hall.anchor.experiment().force(Experiment.Outcome.CONTAINED);
			hall.anchor.star().setAge(Experiment.SQUEEZE - 1);
		}).thenExecuteAfter(4, () -> hall.anchor.star().setAge(StarBalance.HOLE_REVEAL - 2)).thenExecuteAfter(30, () -> {
			helper.assertTrue(hall.anchor.star() == null, "the star is gone");
			helper.assertValueEqual(DomeShape.SIDES - 2, Integer.bitCount(hall.dome.standing(hall.level.getGameTime())), "ribs left");
			helper.assertTrue(hall.level.getBlockState(witness).is(Blocks.OAK_PLANKS), "the base stands");
			helper.assertTrue(player.isAlive(), "and so does the player");
			hall.level.setBlock(witness, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			hall.arena.leave(player);
			hall.close();
		}).thenSucceed();
	}
}
