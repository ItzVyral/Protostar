package fr.vyral.protostar.dome;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.command.DomeCommand;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.star.Quasar;
import fr.vyral.protostar.star.StarArena;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;

/** The quasar: only a real factory lights it, it never uses up its hole, it gives no more than it should, and it always goes out in peace. */
public class QuasarGameTest {
	private static final StarState.Meal PEBBLE = new StarState.Meal(0.002, 1, 0);

	private static StarState hole(double mass) {
		StarState star = StarState.igniting(12);
		star.become(StarStage.BLACK_HOLE);
		star.enter(StarPhase.BURNING);
		star.set(mass, 22_000, 0.95);
		return star;
	}

	/** @return how long it takes to light, in ticks, or -1 */
	private static int feed(StarState star, double itemsPerSecond, double hydrogen, int most) {
		double owed = 0;
		for (int tick = 0; tick < most; tick++) {
			// Eight at a time, like the parcels of the rails.
			for (owed += itemsPerSecond / 20; owed >= 8; owed -= 8) {
				star.eat(PEBBLE.times(8));
			}
			if (star.quasar().tick(star.mass(), StarBalance.worth(hydrogen), true, true) == Quasar.Event.LIT) {
				return tick;
			}
		}
		return -1;
	}

	@GameTest
	public void onlyARealFactoryLightsIt(GameTestHelper helper) {
		int lit = feed(hole(80), 22, 0, 4_000);
		helper.assertTrue(lit > Quasar.GORGING + Quasar.OMEN && lit < Quasar.GORGING + Quasar.OMEN + 700, "twenty-two things a second light the lightest one after " + lit + " ticks");
		helper.assertValueEqual(-1, feed(hole(80), 17, 0, 6_000), "seventeen a second are not enough");
		helper.assertValueEqual(-1, feed(hole(100), 22, 0, 6_000), "a heavier one wants more");
		helper.assertTrue(feed(hole(100), 28, 0, 4_000) > 0, "and gets it");
		for (int mass = 80; mass <= 100; mass += 5) {
			StarState star = hole(mass);
			helper.assertValueEqual(-1, feed(star, 0, StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES), 6_000), "hydrogen alone");
			helper.assertTrue(star.quasar().appetite() < 0.6, "hydrogen alone at mass " + mass + ": " + star.quasar().appetite());
		}
		helper.assertTrue(feed(hole(80), 13, StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES), 6_000) > 0, "but it helps");
		// One rich thing now and then is not a flood: a chest of diamonds thrown by hand does nothing.
		StarState spoiled = hole(80);
		for (int tick = 0; tick < 6_000; tick++) {
			if (tick % 60 == 0) {
				spoiled.eat(new StarState.Meal(19, 0, 0));
			}
			helper.assertTrue(spoiled.quasar().tick(80, 0, true, true) != Quasar.Event.OMEN, "a stack of diamonds every three seconds");
		}
		// A break costs a little, never everything.
		Quasar quasar = hole(80).quasar();
		quasar.serve(900);
		for (int tick = 0; tick < 900; tick++) {
			quasar.tick(80, 0, true, true);
		}
		int before = quasar.gorgedIn();
		for (int tick = 0; tick < 60; tick++) {
			quasar.tick(80, 0, true, true);
		}
		helper.assertTrue(before <= 300 && quasar.gorgedIn() > before && quasar.gorgedIn() < before + 130, "from " + before + " to " + quasar.gorgedIn());
		// Never without a witness, nor when it is badly held.
		for (boolean ready : new boolean[] {true, false}) {
			Quasar other = hole(80).quasar();
			other.serve(3_000);
			for (int tick = 0; tick < 3_000; tick++) {
				other.tick(80, 0, ready, !ready);
			}
			helper.assertFalse(other.lit(), "ready " + ready + ", watched " + !ready);
		}
		helper.succeed();
	}

	@GameTest
	public void itAlwaysGoesOutInPeace(GameTestHelper helper) {
		Quasar quasar = hole(90).quasar();
		light(quasar);
		int seconds = 0;
		for (int tick = 0; quasar.burning() && tick < 2_000; tick++) {
			quasar.tick(90, 0, true, true);
			seconds = tick / 20;
		}
		helper.assertTrue(seconds >= 27 && seconds <= 31, "without food it goes out in " + seconds + " s");
		// Fed, but nobody is there.
		light(quasar);
		quasar.serve(5_000);
		int alone = 0;
		while (quasar.burning() && alone < 2_000) {
			quasar.tick(90, 0, true, false);
			alone++;
		}
		helper.assertValueEqual(Quasar.FADING, alone, "ticks without a witness");
		// In the middle of the omen.
		quasar.serve(0);
		light(quasar);
		quasar.calm();
		quasar.serve(20);
		quasar.hurry();
		helper.assertValueEqual(Quasar.Event.OMEN, quasar.tick(90, 0, true, true), "the omen");
		helper.assertValueEqual(Quasar.Event.BROKEN, quasar.tick(90, 0, false, true), "a dome that fails");
		helper.assertTrue(quasar.gorgedIn() == Quasar.GORGING / 2, "half of the way is left");
		// What was saved while it burned is a quiet hole of the very same mass. An old save knows nothing of all this.
		StarState star = hole(91.234567);
		light(star.quasar());
		StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, star).getOrThrow()).getOrThrow();
		helper.assertTrue(!again.quasar().lit() && again.quasar().gorgedIn() < 0 && again.mass() == star.mass() && again.stage() == StarStage.BLACK_HOLE, "after a reload");
		StarState old = StarState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\":3,\"stage\":\"black_hole\",\"phase\":\"burning\",\"age\":5000,\"mass\":88.5,\"kelvin\":22000,\"stability\":0.9,\"shudder_in\":2000}")).getOrThrow();
		helper.assertTrue(old.mass() == 88.5 && old.stability() == 0.9 && old.quasar().appetite() == 0 && !old.quasar().lit(), "an old save");
		helper.succeed();
	}

	private static void light(Quasar quasar) {
		quasar.serve(3);
		quasar.hurry();
		quasar.tick(90, 0, true, true);
		quasar.hurry();
		quasar.tick(90, 0, true, true);
		quasar.serve(0);
	}

	/** Eight times the hottest hole, only while it eats, and never enough hydrogen in all of its energy to feed it alone. */
	@GameTest
	public void itsLightIsPaidFor(GameTestHelper helper) {
		double most = Quasar.light(100, 1, StarBalance.NOTCHES);
		Protostar.LOGGER.info("Quasar: {} E/t at mass 80, {} at mass 100, {} held tight", (int) Quasar.light(80, 1, 0), (int) Quasar.light(100, 1, 0), (int) most);
		helper.assertTrue(most > 95_000 && most < 105_000, "about a hundred thousand: " + most);
		helper.assertTrue(Quasar.light(100, 0, 4) == 0 && Quasar.light(100, 5, 0) == Quasar.light(100, 1, 0), "nothing without food, and no more for too much of it");
		for (double mass = 80; mass <= 100; mass++) {
			double gas = StarBalance.worth(StarBalance.hydrogenUse(StarStage.BLACK_HOLE, StarBalance.NOTCHES)) / Quasar.need(mass);
			helper.assertTrue(gas < Quasar.STARVING, "what its own energy could make keeps it alight at mass " + mass);
		}
		helper.succeed();
	}

	/** Each minute, a shard falls around the dome. It shines, it stays, and no star may eat it. Whoever enters the jet goes up unhurt. */
	@GameTest(maxTicks = 1_200)
	public void theJetThrowsAndCarries(GameTestHelper helper) {
		StarArena arena = DomeGameTest.open(helper);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity anchor = arena.core();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		ServerPlayer player = arena.witness(helper);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		player.setNoGravity(true);
		var pig = net.minecraft.world.entity.EntityTypes.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		net.minecraft.world.entity.item.ItemEntity[] shard = new net.minecraft.world.entity.item.ItemEntity[12];
		double[] height = new double[1];
		helper.startSequence().thenWaitUntil(() -> helper.assertFalse(anchor.asleep() || dome.asleep(), "asleep")).thenExecute(() -> {
			dome.ripen(level);
			anchor.bear(level).become(StarStage.BLACK_HOLE);
			anchor.star().set(85, 22_000, 0.95);
			anchor.setValve(0);
			anchor.gorgeNow(level, 100_000);
			anchor.star().quasar().hurry();
		}).thenExecuteAfter(4, () -> anchor.star().quasar().hurry()).thenExecuteAfter(4, () -> {
			helper.assertTrue(anchor.star().quasar().burning(), "it burns");
			var middle = anchor.middle();
			pig.snapTo(middle.x + 2, middle.y + 60, middle.z);
			height[0] = pig.getY();
			level.addFreshEntity(pig);
			for (int index = 0; index < shard.length; index++) {
				shard[index] = fr.vyral.protostar.star.QuasarShards.launch(level, arena.anchor());
			}
		}).thenExecuteAfter(12, () -> {
			helper.assertTrue(pig.getY() > height[0] + 20, "carried up, from " + height[0] + " to " + pig.getY());
			helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) && pig.getHealth() == pig.getMaxHealth(), "and it will come down gently");
			pig.discard();
			helper.assertTrue(shard[0].isCurrentlyGlowing() && fr.vyral.protostar.star.StarEater.holdsSomething(shard[0].getItem()), "a shard shines, and no star keeps it");
			anchor.star().quasar().serve(0);
			var best = anchor.star().quasar().best();
			StarState again = StarState.CODEC.parse(JsonOps.INSTANCE, StarState.CODEC.encodeStart(JsonOps.INSTANCE, anchor.star()).getOrThrow()).getOrThrow();
			helper.assertTrue(best.ticks() >= 12 && best.energy() > 50_000 && again.quasar().best().equals(best), "the record is kept: " + best);
			helper.assertFalse(fr.vyral.protostar.progress.WholeSky.TIERS.contains(fr.vyral.protostar.progress.WholeSky.SECRET), "nothing asks for the secret figure");
		}).thenWaitUntil(() -> {
			for (var one : shard) {
				helper.assertTrue(one.onGround() || one.isNoGravity(), "still falling, at " + one.position());
			}
		}).thenExecute(() -> {
			for (var one : shard) {
				double away = one.position().subtract(net.minecraft.world.phys.Vec3.atBottomCenterOf(arena.anchor())).horizontalDistance();
				helper.assertTrue(!one.isRemoved() && away > DomeShape.WIDE && away < 105, "it lies around the dome, at " + away);
				one.discard();
			}
			arena.leave(player);
			anchor.extinguish(level);
			DomeGameTest.close(arena);
		}).thenSucceed();
	}

	private static final int STRIP = 60;

	/** A strip of land to the east, where the jet will come down. Nothing is there but what the test puts there. */
	private static void strip(StarArena arena, net.minecraft.world.level.block.state.BlockState state) {
		for (int x = STRIP >> 4; x <= 7; x++) {
			for (int z = -1; z <= 1; z++) {
				arena.level().getChunk((arena.anchor().getX() >> 4) + x, (arena.anchor().getZ() >> 4) + z);
			}
		}
		for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(STRIP, state.isAir() ? -13 : -12, -10), arena.anchor().offset(104, state.isAir() ? 3 : -1, 10))) {
			arena.level().setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static void look(ServerPlayer player, StarArena arena) {
		var at = DomeShape.middle(arena.anchor()).add(6, 0, 0);
		player.snapTo(at.x, at.y, at.z);
		player.setXRot(-85);
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(fr.vyral.protostar.registry.ModItems.HELM));
		player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
	}

	/** The jet comes down on the land: a real trench, never closer than the feet of the dome, and what matters is spared. */
	@GameTest(maxTicks = 400)
	public void theTrenchSparesWhatMatters(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.level().getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.DRAGON, net.minecraft.world.level.ChunkPos.containing(arena.anchor()), 9);
		strip(arena, Blocks.STONE.defaultBlockState());
		BlockPos chest = arena.anchor().offset(80, -1, 0);
		level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
		((ChestBlockEntity) level.getBlockEntity(chest)).setItem(4, new ItemStack(Items.DIAMOND, 7));
		var pig = net.minecraft.world.entity.EntityTypes.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		pig.setPersistenceRequired();
		pig.snapTo(chest.getX() + 6.5, chest.getY() + 1, chest.getZ() + 0.5);
		level.addFreshEntity(pig);
		helper.startSequence().thenExecuteAfter(10, () -> fr.vyral.protostar.star.StarAccident.trench(level, arena.anchor(), Math.PI / 2, 90, 12, 30)).thenExecuteAfter(100, () -> {
			int dug = 0;
			for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(STRIP, -12, -10), arena.anchor().offset(104, -1, 10))) {
				boolean gone = level.getBlockState(pos).isAir();
				int x = pos.getX() - arena.anchor().getX();
				int z = Math.abs(pos.getZ() - arena.anchor().getZ());
				dug += gone ? 1 : 0;
				helper.assertTrue(!gone || x > DomeShape.WIDE + DomeShape.RIB_OUT && x <= 90 && z <= 6, "dug too far: " + x + " " + z);
			}
			Protostar.LOGGER.info("Quasar: a trench of {} blocks", dug);
			helper.assertTrue(dug > 500, "a trench, of " + dug + " blocks");
			helper.assertTrue(level.getBlockEntity(chest) instanceof ChestBlockEntity box && box.getItem(4).getCount() == 7, "the chest is still there, and full");
			helper.assertTrue(pig.isAlive() && pig.getHealth() == pig.getMaxHealth(), "nobody is hurt");
			pig.discard();
			level.setBlock(chest, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			strip(arena, Blocks.AIR.defaultBlockState());
			level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(arena.anchor()).inflate(120)).forEach(net.minecraft.world.entity.Entity::discard);
			level.getChunkSource().removeTicketWithRadius(net.minecraft.server.level.TicketType.DRAGON, net.minecraft.world.level.ChunkPos.containing(arena.anchor()), 9);
			arena.close();
		}).thenSucceed();
	}

	/** Eight seconds, a rib, three times. Then the hole is loose, and the alarm gives its whole last chance. */
	@GameTest(maxTicks = 2_400)
	public void threeRibsThenItGetsLoose(GameTestHelper helper) {
		StarArena arena = DomeGameTest.open(helper);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity anchor = arena.core();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		ServerPlayer player = arena.witness(helper);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		player.setNoGravity(true);
		double[] mass = new double[1];
		var sequence = helper.startSequence().thenWaitUntil(() -> helper.assertFalse(anchor.asleep() || dome.asleep(), "asleep")).thenExecute(() -> {
			dome.ripen(level);
			anchor.bear(level).become(StarStage.BLACK_HOLE);
			anchor.star().set(85, 22_000, 0.95);
			// Otherwise its hydrogen makes it heavier as soon as it does not burn any more.
			anchor.setValve(0);
			anchor.gorgeNow(level, 100_000);
			anchor.star().quasar().hurry();
		}).thenExecuteAfter(4, () -> anchor.star().quasar().hurry()).thenExecuteAfter(180, () -> {
			helper.assertTrue(anchor.star().quasar().axis() != null, "it burns");
			helper.assertTrue(anchor.star().quasar().axis().angle() < 3, "it stays straight at first");
			mass[0] = anchor.star().mass();
		});
		for (int rib = 1; rib <= 2; rib++) {
			int cut = rib;
			sequence.thenExecute(() -> anchor.star().quasar().axis().push(2, 9)).thenExecuteAfter(100, () -> {
				helper.assertValueEqual(cut - 1, anchor.star().quasar().axis().cut(), "nothing is cut in five seconds");
				helper.assertValueEqual(MachineStatus.QUASAR_LEANS, dome.status(), "the console says it");
				anchor.star().quasar().axis().push(2, 11);
			}).thenExecuteAfter(75, () -> {
				helper.assertValueEqual(cut, anchor.star().quasar().axis().cut(), "ribs cut");
				helper.assertValueEqual(DomeShape.SIDES - cut, Integer.bitCount(dome.standing(level.getGameTime())), "ribs left");
			});
		}
		sequence.thenExecute(() -> anchor.star().quasar().axis().push(2, 9)).thenExecuteAfter(100, () -> anchor.star().quasar().axis().push(2, 11)).thenWaitUntil(() -> helper.assertValueEqual(StarPhase.ALARM, anchor.star().phase(), "phase")).thenExecute(() -> {
			helper.assertTrue(anchor.star().age() < 5 && !anchor.star().quasar().lit(), "a whole alarm");
			helper.assertTrue(anchor.star().mass() == mass[0], "the same hole");
		}).thenExecuteAfter(120, () -> {
			helper.assertTrue(anchor.star().phase() == StarPhase.ALARM && anchor.star().stability() < 0.02, "its ring is not enough: " + anchor.star().stability());
			// Kneeling, the helm straight up.
			look(player, arena);
			player.setShiftKeyDown(true);
		}).thenExecuteAfter(300, () -> helper.assertValueEqual(StarPhase.ALARM, anchor.star().phase(), "not yet")).thenExecuteAfter(75, () -> {
			helper.assertValueEqual(StarPhase.BURNING, anchor.star().phase(), "caught, at " + anchor.star().stability());
			helper.assertTrue(anchor.star().mass() == mass[0], "and it is still the same hole");
			player.stopUsingItem();
			anchor.gorgeNow(level, 100_000);
			anchor.star().quasar().hurry();
			helper.assertTrue(!anchor.star().quasar().lit(), "five ribs are not enough to light it again");
			anchor.star().quasar().serve(0);
			for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(arena.anchor()).inflate(120))) {
				item.discard();
			}
			arena.leave(player);
			anchor.extinguish(level);
			DomeGameTest.close(arena);
		}).thenSucceed();
	}

	/** What one side of the console would give right now. */
	private static long poured(DomeCoreBlockEntity dome) {
		try (Transaction transaction = Transaction.openOuter()) {
			return dome.energyFrom(net.minecraft.core.Direction.EAST).extract(1_000_000, transaction);
		}
	}

	/** In a real hall, fed through the slots of the anchor. */
	@GameTest(maxTicks = 1_600)
	public void theSameHoleBeforeAndAfter(GameTestHelper helper) {
		StarArena arena = DomeGameTest.open(helper);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity anchor = arena.core();
		DomeCoreBlockEntity dome = DomeCommand.build(level, arena.anchor(), true, true);
		ServerPlayer player = arena.witness(helper);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		BlockPos lens = arena.anchor().offset(20, 0, 0);
		double[] mass = new double[1];
		double[] sums = new double[3];
		helper.startSequence().thenWaitUntil(() -> helper.assertFalse(anchor.asleep() || dome.asleep(), "asleep")).thenExecute(() -> {
			dome.ripen(level);
			anchor.bear(level).become(StarStage.BLACK_HOLE);
			anchor.star().set(85, 22_000, 0.95);
			anchor.setValve(0);
		}).thenExecuteFor(200, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertTrue(anchor.star().quasar().gorgedIn() >= 0, "gorged: " + anchor.star().quasar().appetite());
			helper.assertValueEqual(MachineStatus.QUASAR_SOON, dome.status(), "the console warns");
			helper.assertTrue(anchor.star().mass() > 85, "until then, it grows as before");
			anchor.star().quasar().hurry();
		}).thenExecuteFor(20, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertValueEqual(Quasar.Stage.OMEN, anchor.star().quasar().stage(), "stage");
			helper.assertValueEqual(Quasar.Stage.OMEN, StarIndex.of(level).at(arena.anchor()).quasar().stage(), "everybody sees it");
			mass[0] = anchor.star().mass();
			anchor.star().quasar().hurry();
		}).thenExecuteFor(4, () -> anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64))).thenExecute(() -> {
			helper.assertTrue(anchor.star().quasar().burning(), "lit");
			anchor.setValve(4);
			dome.energy().setAmount(dome.energy().capacity() / 4);
			sums[0] = dome.energy().amount();
		}).thenExecuteFor(100, () -> {
			anchor.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
			sums[1] += anchor.light();
			sums[2] += anchor.lightFor(level, lens, 10);
		}).thenExecute(() -> {
			double drunk = dome.energy().amount() - sums[0];
			helper.assertTrue(drunk > 0.8 * sums[1] && drunk + sums[2] <= sums[1] * 1.03, "of " + sums[1] + " the console drank " + drunk + " and the lens took " + sums[2]);
			helper.assertValueEqual(MachineStatus.QUASAR_BURNS, dome.status(), "status");
			long now = dome.energy().amount();
			dome.energy().setAmount(dome.energy().capacity() / 2);
			helper.assertValueEqual(0L, poured(dome), "what the dome keeps for itself");
			dome.energy().setAmount(dome.energy().capacity());
			helper.assertTrue(poured(dome) > 100_000, "the console gives the rest: " + poured(dome));
			dome.energy().setAmount(now);
			helper.assertTrue(anchor.star().mass() == mass[0], "it does not grow: " + anchor.star().mass() + " and " + mass[0]);
			CompoundTag saved = anchor.saveWithFullMetadata(level.registryAccess());
			StarAnchorBlockEntity again = new StarAnchorBlockEntity(anchor.getBlockPos(), anchor.getBlockState());
			again.setLevel(level);
			again.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
			helper.assertTrue(again.star().mass() == mass[0] && !again.star().quasar().lit() && again.star().phase() == StarPhase.BURNING, "after a reload, the same quiet hole");
			anchor.setItem(0, ItemStack.EMPTY);
			anchor.setValve(0);
		}).thenExecuteAfter(200, () -> {
			helper.assertValueEqual(MachineStatus.QUASAR_FADES, dome.status(), "status without food");
			helper.assertTrue(anchor.light() < 20_000, "it only shines while it eats: " + anchor.light());
		}).thenExecuteAfter(440, () -> {
			helper.assertTrue(!anchor.star().quasar().lit() && anchor.star().phase() == StarPhase.BURNING, "out, without an alarm");
			helper.assertTrue(anchor.star().mass() == mass[0], "the same mass: " + anchor.star().mass() + " and " + mass[0]);
			helper.assertValueEqual(DomeShape.SIDES, dome.ready(level.getGameTime()), "cannons in place");
			long kept = dome.energy().amount();
			dome.energy().setAmount(dome.energy().capacity());
			helper.assertValueEqual(0L, poured(dome), "without a quasar, the reserve is only for the dome");
			helper.assertTrue(kept > 0, "and the energy stays in the console");
			arena.leave(player);
			anchor.extinguish(level);
			DomeGameTest.close(arena);
		}).thenSucceed();
	}
}
