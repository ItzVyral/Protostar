package fr.vyral.protostar.water;

import com.mojang.serialization.JsonOps;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.CentrifugeBlockEntity;
import fr.vyral.protostar.machine.ElectrolyzerBlockEntity;
import fr.vyral.protostar.machine.FluidTankBlockEntity;
import fr.vyral.protostar.machine.HosePumpBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.OutfallBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.TestProtection;
import java.lang.reflect.Field;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The outfall, the water that it spoils, the lake that burns, and the electrolyzer that drinks it. */
public class SpoiledWaterGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;
	private static final FluidVariant HYDROGEN = FluidVariant.of(ModFluids.HYDROGEN);
	private static final FluidVariant SPOILED = FluidVariant.of(ModFluids.CONTAMINATED_WATER);
	private static final BlockPos GRILLE = new BlockPos(3, 3, 3);
	/** Six by six, two deep, less the grille. */
	private static final int WATER = 71;

	private static void pool(GameTestHelper helper) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				boolean bank = x == 0 || x == 7 || z == 0 || z == 7;
				helper.setBlock(x, 1, z, Blocks.STONE);
				helper.setBlock(x, 2, z, bank ? Blocks.STONE : Blocks.WATER);
				helper.setBlock(x, 3, z, bank ? Blocks.STONE : Blocks.WATER);
			}
		}
	}

	private static OutfallBlockEntity grille(GameTestHelper helper) {
		pool(helper);
		helper.setBlock(GRILLE, ModBlocks.OUTFALL);
		return helper.getBlockEntity(GRILLE, OutfallBlockEntity.class);
	}

	private static int count(GameTestHelper helper, Predicate<BlockState> wanted) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(7, 7, 7))) {
			if (wanted.test(helper.getBlockState(pos))) {
				count++;
			}
		}
		return count;
	}

	private static int spoiled(GameTestHelper helper) {
		return count(helper, state -> state.is(ModBlocks.CONTAMINATED_WATER));
	}

	private static int clean(GameTestHelper helper) {
		return count(helper, WaterSurvey::isClean);
	}

	/** Spoils exactly this many blocks at once, without waiting for any pipe. */
	private static Slick spoil(GameTestHelper helper, int blocks) {
		ServerLevel level = helper.getLevel();
		Slicks slicks = Slicks.of(level);
		BlockPos grille = helper.absolutePos(GRILLE);
		Slick slick = slicks.slick(level, grille);
		for (int guard = 0; slick.blocks.size() < blocks && guard < 2_000; guard++) {
			slicks.release(level, grille, BUCKET);
		}
		helper.assertValueEqual(blocks, slick.blocks.size(), "blocks spoiled on purpose");
		return slick;
	}

	private static void fill(FluidTankBlockEntity tank, FluidVariant fluid, long amount) {
		if (!tank.tanks().getFirst().produce(fluid, amount)) {
			throw new IllegalStateException("could not prepare the test");
		}
	}

	private static FluidTankBlockEntity tank(GameTestHelper helper, BlockPos pos) {
		helper.setBlock(pos, ModBlocks.FLUID_TANK);
		return helper.getBlockEntity(pos, FluidTankBlockEntity.class);
	}

	// ---- The grille

	/** Two tanks on the same pipes, half full together: what is above leaves, and not one drop more. */
	@GameTest(maxTicks = 300)
	public void onlyTheOverflowLeaves(GameTestHelper helper) {
		OutfallBlockEntity outfall = grille(helper);
		outfall.setStep(5);
		FluidTankBlockEntity full = tank(helper, new BlockPos(2, 4, 3));
		FluidTankBlockEntity other = tank(helper, new BlockPos(4, 4, 3));
		fill(full, HYDROGEN, 16 * BUCKET);
		fill(other, HYDROGEN, 3 * BUCKET);
		helper.setBlock(3, 4, 3, ModBlocks.FLUID_PIPE);
		ServerLevel level = helper.getLevel();
		helper.onEachTick(() -> {
			long kept = full.tanks().getFirst().amount + other.tanks().getFirst().amount;
			helper.assertTrue(kept >= 16 * BUCKET, "the tanks went under their level: " + (double) kept / BUCKET);
		});
		helper.runAfterDelay(120, () -> {
			long kept = full.tanks().getFirst().amount + other.tanks().getFirst().amount;
			helper.assertValueEqual(16 * BUCKET, kept, "hydrogen kept by both tanks");
			Slick slick = Slicks.of(level).slick(level, helper.absolutePos(GRILLE));
			helper.assertTrue(slick.dissolved > 0, "the water hides nothing");
			helper.assertValueEqual(spoiled(helper), slick.blocks.size(), "spoiled blocks");
			long found = slick.dissolved + slick.pending + slick.blocks.size() * Slicks.PER_BLOCK;
			helper.assertTrue(found <= 3 * BUCKET && found > 2.9 * BUCKET, "three buckets were released, found " + (double) found / BUCKET);
			helper.assertValueEqual(MachineStatus.WAITING_OVERFLOW, outfall.status(), "status");
			// A higher level: the same tanks may keep more.
			outfall.setStep(6);
			fill(other, HYDROGEN, 2 * BUCKET);
		});
		helper.runAfterDelay(200, () -> {
			helper.assertValueEqual(18 * BUCKET, full.tanks().getFirst().amount + other.tanks().getFirst().amount, "hydrogen under the new level");
			helper.succeed();
		});
	}

	/** Without any tank, a full electrolyzer never stops. */
	@GameTest(maxTicks = 500)
	public void theFactoryNeverBlocks(GameTestHelper helper) {
		grille(helper);
		helper.setBlock(2, 4, 3, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(2, 4, 3), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(FluidVariant.of(Fluids.WATER), BUCKET);
		machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).produce(HYDROGEN, 8 * BUCKET);
		helper.setBlock(3, 4, 3, ModBlocks.FLUID_PIPE);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "water left");
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount, "hydrogen left in the machine");
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.OXYGEN).amount, "oxygen left in the machine");
		});
	}

	/** In the open air, nothing is lost and nothing is touched. */
	@GameTest(maxTicks = 80)
	public void withoutWaterNothingLeaves(GameTestHelper helper) {
		helper.setBlock(3, 1, 3, ModBlocks.OUTFALL);
		OutfallBlockEntity outfall = helper.getBlockEntity(new BlockPos(3, 1, 3), OutfallBlockEntity.class);
		outfall.setStep(0);
		FluidTankBlockEntity tank = tank(helper, new BlockPos(3, 3, 3));
		fill(tank, HYDROGEN, 4 * BUCKET);
		helper.setBlock(3, 2, 3, ModBlocks.FLUID_PIPE);
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(4 * BUCKET, tank.tanks().getFirst().amount, "hydrogen");
			helper.assertValueEqual(MachineStatus.NO_WATER_AROUND, outfall.status(), "status");
			helper.succeed();
		});
	}

	@GameTest
	public void theOptionAndTheProtectedPlacesAreRespected(GameTestHelper helper) {
		grille(helper);
		ServerLevel level = helper.getLevel();
		BlockPos grille = helper.absolutePos(GRILLE);
		pollution(false);
		try {
			for (int bucket = 0; bucket < 40; bucket++) {
				helper.assertValueEqual(BUCKET, Slicks.of(level).release(level, grille, BUCKET), "released with the option off");
			}
		} finally {
			pollution(true);
		}
		helper.assertValueEqual(0, spoiled(helper), "blocks spoiled with the option off");
		var zone = TestProtection.protect(helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(7, 7, 3)));
		try {
			for (int bucket = 0; bucket < 120; bucket++) {
				Slicks.of(level).release(level, grille, BUCKET);
			}
		} finally {
			TestProtection.open(zone);
		}
		helper.assertValueEqual(36, spoiled(helper), "blocks spoiled outside of the protected half");
		for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(7, 7, 3))) {
			helper.assertFalse(helper.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER), "spoiled in a protected place");
		}
		helper.succeed();
	}

	private static void pollution(boolean wanted) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField("waterPollution");
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), wanted);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException(exception);
		}
	}

	/** Every drop is somewhere, the closest water goes first, the water inside a block is left alone, and a full pond takes no more. */
	@GameTest
	public void theClosestWaterIsSpoiledDropByDrop(GameTestHelper helper) {
		grille(helper);
		helper.setBlock(4, 3, 4, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true));
		ServerLevel level = helper.getLevel();
		BlockPos grille = helper.absolutePos(GRILLE);
		Slicks slicks = Slicks.of(level);
		Slick slick = slicks.slick(level, grille);
		long given = 0;
		for (int gulp = 0; gulp < 60; gulp++) {
			given += slicks.release(level, grille, BUCKET / 7);
			helper.assertValueEqual(given, slick.dissolved + slick.pending + slick.blocks.size() * Slicks.PER_BLOCK, "hydrogen in the water");
			helper.assertValueEqual(slick.blocks.size(), spoiled(helper), "spoiled blocks");
		}
		helper.assertTrue(slick.blocks.size() >= 5, "only " + slick.blocks.size() + " blocks for " + given / BUCKET + " buckets");
		for (long block : slick.blocks) {
			helper.assertTrue(BlockPos.of(block).distSqr(grille) <= 4, "a far block was spoiled first");
		}
		for (int bucket = 0; bucket < 200; bucket++) {
			slicks.release(level, grille, BUCKET);
		}
		helper.assertValueEqual(WATER - 1, spoiled(helper), "blocks of the whole pond");
		helper.assertValueEqual(0L, slicks.release(level, grille, BUCKET), "taken by a full pond");
		helper.assertTrue(slicks.look(level, grille).saturated(), "it should say that it is full");
		helper.assertTrue(helper.getBlockState(new BlockPos(4, 3, 4)).getValue(SlabBlock.WATERLOGGED), "the water of the slab");
		helper.succeed();
	}

	// ---- The way back

	/** Pumped back and split again, the hydrogen that was lost never comes back with more. */
	@GameTest(maxTicks = 2_400)
	public void neverMoreHydrogenThanWhatWasReleased(GameTestHelper helper) {
		grille(helper);
		ServerLevel level = helper.getLevel();
		long released = 0;
		Slick slick = Slicks.of(level).slick(level, helper.absolutePos(GRILLE));
		while (slick.blocks.size() < 2) {
			released += Slicks.of(level).release(level, helper.absolutePos(GRILLE), BUCKET / 10);
		}
		HosePumpBlockEntity pump = pumpAbove(level, BlockPos.of(slick.blocks.lastLong()));
		level.setBlockAndUpdate(pump.getBlockPos().above(), ModBlocks.ELECTROLYZER.defaultBlockState());
		ElectrolyzerBlockEntity machine = (ElectrolyzerBlockEntity) level.getBlockEntity(pump.getBlockPos().above());
		long total = released;
		helper.onEachTick(() -> {
			machine.energy().setAmount(machine.energy().capacity());
			pump.energy().setAmount(pump.energy().capacity());
			var pumped = pump.tanks().getFirst();
			if (pumped.variant.equals(SPOILED) && machine.tanks().get(ElectrolyzerBlockEntity.WATER).room() >= BUCKET) {
				machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(SPOILED, pumped.consume(BUCKET));
			}
		});
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0, spoiled(helper), "spoiled blocks left");
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "spoiled water left");
			// The same water, clean, would have given two buckets for one.
			long hydrogen = machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount;
			long given = hydrogen - 2 * 2 * BUCKET;
			helper.assertTrue(given > 0 && given <= total, "the lake was given " + (double) total / BUCKET + " and gave back " + (double) given / BUCKET);
			helper.assertTrue(slick.blocks.isEmpty(), "the lake still remembers blocks that are gone");
		});
	}

	@GameTest(maxTicks = 700)
	public void spoiledWaterGivesHalfAsMuchAgain(GameTestHelper helper) {
		helper.setBlock(2, 1, 2, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(2, 1, 2), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(SPOILED, 2 * BUCKET);
		helper.onEachTick(() -> machine.energy().setAmount(machine.energy().capacity()));
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0L, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "water left");
			helper.assertValueEqual(6 * BUCKET, machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount, "hydrogen: four of the water, two of the lake");
			helper.assertValueEqual(2 * BUCKET, machine.tanks().get(ElectrolyzerBlockEntity.OXYGEN).amount, "oxygen");
		});
	}

	@GameTest(maxTicks = 700)
	public void theCentrifugeClosesTheLoop(GameTestHelper helper) {
		helper.setBlock(2, 1, 2, ModBlocks.CENTRIFUGE);
		CentrifugeBlockEntity machine = helper.getBlockEntity(new BlockPos(2, 1, 2), CentrifugeBlockEntity.class);
		machine.tanks().get(CentrifugeBlockEntity.SPOILED).produce(SPOILED, BUCKET);
		helper.onEachTick(() -> machine.energy().setAmount(machine.energy().capacity()));
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0L, machine.tanks().get(CentrifugeBlockEntity.SPOILED).amount, "spoiled water left");
			helper.assertValueEqual(BUCKET, machine.tanks().get(CentrifugeBlockEntity.CLEAN).amount, "clean water");
			helper.assertValueEqual(BUCKET / 5, machine.tanks().get(CentrifugeBlockEntity.HYDROGEN).amount, "hydrogen");
			helper.assertTrue(machine.tanks().get(CentrifugeBlockEntity.CLEAN).variant.isOf(Fluids.WATER), "it should be plain water");
		});
	}

	/** Three days later, from the outside in, even when the world was closed in the middle. */
	@GameTest(maxTicks = 700)
	public void theWaterAlwaysComesBack(GameTestHelper helper) {
		grille(helper);
		ServerLevel level = helper.getLevel();
		Slick slick = spoil(helper, 30);
		long last = slick.blocks.lastLong();
		slick.spoiled = level.getGameTime() - Slicks.LIFETIME;
		helper.runAfterDelay(25, () -> {
			helper.assertFalse(level.getBlockState(BlockPos.of(last)).is(ModBlocks.CONTAMINATED_WATER), "the last one to be spoiled should be the first to be clean");
			int left = spoiled(helper);
			helper.assertTrue(left < 30 && left > 20, left + " blocks left");
			Slick again = Slick.CODEC.parse(JsonOps.INSTANCE, Slick.CODEC.encodeStart(JsonOps.INSTANCE, slick).getOrThrow()).getOrThrow();
			helper.assertTrue(again.grille.equals(slick.grille) && again.spoiled == slick.spoiled && again.dissolved == slick.dissolved && again.pending == slick.pending, "what is saved is not the same");
			helper.assertTrue(java.util.Arrays.equals(slick.blocks.toLongArray(), again.blocks.toLongArray()), "the order of the blocks is lost");
		});
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0, spoiled(helper), "spoiled blocks left");
			helper.assertValueEqual(WATER, clean(helper), "clean sources");
		});
	}

	/** Poured from a bucket, or forgotten: it needs nobody to become clean. */
	@GameTest
	public void evenForgottenWaterBecomesClean(GameTestHelper helper) {
		pool(helper);
		BlockPos poured = helper.absolutePos(new BlockPos(2, 3, 2));
		ServerLevel level = helper.getLevel();
		level.setBlockAndUpdate(poured, ModBlocks.CONTAMINATED_WATER.defaultBlockState());
		RandomSource random = RandomSource.create(5);
		int ticks = 0;
		while (level.getBlockState(poured).is(ModBlocks.CONTAMINATED_WATER) && ticks < 5_000) {
			level.getBlockState(poured).randomTick(level, poured, random);
			ticks++;
		}
		helper.assertTrue(level.getBlockState(poured).is(Blocks.WATER) && ticks > 1, "after " + ticks + " random ticks");
		// A block that its lake remembers waits for its lake.
		helper.setBlock(GRILLE, ModBlocks.OUTFALL);
		Slick slick = spoil(helper, 1);
		BlockPos known = BlockPos.of(slick.blocks.lastLong());
		for (int tick = 0; tick < 2_000; tick++) {
			level.getBlockState(known).randomTick(level, known, random);
		}
		helper.assertTrue(level.getBlockState(known).is(ModBlocks.CONTAMINATED_WATER), "it should have waited");
		helper.succeed();
	}

	/** The place is given as the game counts, and not as the test does. */
	private static HosePumpBlockEntity pumpAbove(ServerLevel level, BlockPos water) {
		level.setBlockAndUpdate(water.above(2), ModBlocks.HOSE_PUMP.defaultBlockState());
		return (HosePumpBlockEntity) level.getBlockEntity(water.above(2));
	}

	/** It is pumped for what it is, block by block. */
	@GameTest(maxTicks = 600)
	public void thePumpSaysWhatItDrinks(GameTestHelper helper) {
		grille(helper);
		Slick slick = spoil(helper, 2);
		HosePumpBlockEntity pump = pumpAbove(helper.getLevel(), BlockPos.of(slick.blocks.firstLong()));
		pump.energy().setAmount(pump.energy().capacity());
		boolean[] warned = new boolean[1];
		helper.onEachTick(() -> warned[0] |= pump.status() == MachineStatus.PUMPING_SPOILED);
		helper.succeedWhen(() -> {
			helper.assertTrue(warned[0], "it never said that the water is spoiled");
			helper.assertValueEqual(0, spoiled(helper), "spoiled blocks left");
			helper.assertValueEqual(SPOILED, pump.tanks().getFirst().variant, "what was pumped");
			helper.assertValueEqual(2 * BUCKET, pump.tanks().getFirst().amount, "amount");
		});
	}

	// ---- Fire

	/** A torch on the bank: the wave crosses the lake, burns whoever swims there, breaks nothing, and the water is clean. */
	@GameTest(maxTicks = 400)
	public void theLakeBurnsToTheLastBlock(GameTestHelper helper) {
		grille(helper);
		spoil(helper, 60);
		helper.setBlock(5, 4, 0, Blocks.OAK_FENCE);
		LivingEntity pig = helper.spawn(EntityTypes.PIG, new BlockPos(5, 3, 5));
		int stones = count(helper, state -> state.is(Blocks.STONE));
		int[] most = new int[1];
		float[] weakest = {pig.getHealth()};
		helper.onEachTick(() -> {
			most[0] = Math.max(most[0], count(helper, state -> state.is(ModBlocks.LAKE_FIRE)));
			weakest[0] = Math.min(weakest[0], pig.getHealth());
		});
		helper.setBlock(1, 4, 1, Blocks.TORCH);
		helper.assertTrue(burns(helper.getLevel(), helper.absolutePos(new BlockPos(1, 3, 1))), "the torch lit nothing");
		helper.setBlock(1, 4, 1, Blocks.AIR);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(0, spoiled(helper), "spoiled blocks left");
			helper.assertValueEqual(0, count(helper, state -> state.is(ModBlocks.LAKE_FIRE)), "flames left");
			helper.assertValueEqual(WATER, clean(helper), "clean sources");
			helper.assertValueEqual(stones, count(helper, state -> state.is(Blocks.STONE)), "stones of the bank");
			helper.assertTrue(helper.getBlockState(new BlockPos(5, 4, 0)).is(Blocks.OAK_FENCE), "the fence burnt");
			helper.assertTrue(most[0] >= 15, "only " + most[0] + " flames at once");
			helper.assertTrue(weakest[0] < pig.getMaxHealth(), "the pig felt nothing");
		});
	}

	/** The flames hurt a player, and never take the last heart. */
	@GameTest
	public void theFlamesNeverKillAPlayer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		BlockPos flame = helper.absolutePos(new BlockPos(3, 2, 3));
		player.setPos(Vec3.atBottomCenterOf(flame));
		level.setBlockAndUpdate(flame, ModBlocks.LAKE_FIRE.defaultBlockState());
		for (int time = 0; time < 40; time++) {
			player.damageCooldownTime = 0;
			level.getBlockState(flame).entityInside(level, flame, player, InsideBlockEffectApplier.NOOP, true);
		}
		boolean safe = player.isAlive() && player.getHealth() >= 1 && player.getHealth() < player.getMaxHealth();
		float health = player.getHealth();
		level.getServer().getPlayerList().remove(player);
		helper.assertTrue(safe, "health of the player: " + health);
		helper.succeed();
	}

	/** A fire that was running when the world was closed goes on where it was. */
	@GameTest
	public void aFireIsRemembered(GameTestHelper helper) {
		grille(helper);
		Slick slick = spoil(helper, 40);
		ServerLevel level = helper.getLevel();
		LakeFire fire = LakeFire.from(level, BlockPos.of(slick.blocks.lastLong()), Slicks.of(level));
		for (int tick = 0; tick < 8; tick++) {
			fire.tick(level);
		}
		LakeFire again = LakeFire.CODEC.parse(JsonOps.INSTANCE, LakeFire.CODEC.encodeStart(JsonOps.INSTANCE, fire).getOrThrow()).getOrThrow();
		int guard = 0;
		while (!again.tick(level) && guard < 1_000) {
			guard++;
		}
		helper.assertValueEqual(0, spoiled(helper), "spoiled blocks left");
		helper.assertValueEqual(WATER, clean(helper), "clean sources");
		helper.succeed();
	}

	/** Everything that burns, strikes or explodes, one after the other. */
	@GameTest
	public void everySparkCounts(GameTestHelper helper) {
		grille(helper);
		ServerLevel level = helper.getLevel();
		BlockPos bank = helper.absolutePos(new BlockPos(1, 4, 1));
		BlockPos water = bank.below();
		spoil(helper, 60);
		assertLights(helper, "an explosion", water, () -> level.explode(null, bank.getX() + 0.5, bank.getY() + 0.5, bank.getZ() + 0.5, 1, Level.ExplosionInteraction.NONE));
		assertLights(helper, "lightning", water, () -> level.gameEvent(null, GameEvent.LIGHTNING_STRIKE, bank));
		assertLights(helper, "lava", water, () -> {
			level.setBlockAndUpdate(bank, Blocks.LAVA.defaultBlockState());
			level.setBlockAndUpdate(bank, Blocks.AIR.defaultBlockState());
		});
		assertLights(helper, "a fire", water, () -> level.setBlockAndUpdate(water.west(), Blocks.FIRE.defaultBlockState()));
		level.setBlockAndUpdate(water.west(), Blocks.STONE.defaultBlockState());
		assertLights(helper, "the plasma lance", water, () -> Sparks.ray(level, Vec3.atCenterOf(bank.above()), Vec3.atCenterOf(water)));
		assertLights(helper, "a burning creature", water, () -> {
			LivingEntity pig = helper.spawn(EntityTypes.PIG, new BlockPos(1, 3, 1));
			pig.igniteForSeconds(5);
			level.getBlockState(water).entityInside(level, water, pig, InsideBlockEffectApplier.NOOP, true);
			pig.discard();
		});
		// Lava poured into the lake turns to stone at once, and still lights it.
		BlockPos middle = helper.absolutePos(new BlockPos(5, 3, 5));
		assertLights(helper, "lava poured in the water", helper.absolutePos(new BlockPos(5, 3, 4)), () -> level.setBlockAndUpdate(middle, Blocks.LAVA.defaultBlockState()));
		level.setBlockAndUpdate(bank, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
		helper.assertFalse(burns(level, water), "a dead campfire lit the water");
		level.setBlockAndUpdate(bank, Blocks.AIR.defaultBlockState());
		helper.succeed();
	}

	private static boolean burns(ServerLevel level, BlockPos water) {
		return Slicks.of(level).isBurning(water.asLong());
	}

	private static void assertLights(GameTestHelper helper, String what, BlockPos water, Runnable spark) {
		ServerLevel level = helper.getLevel();
		helper.assertTrue(level.getBlockState(water).is(ModBlocks.CONTAMINATED_WATER) && !burns(level, water), "the water was not ready for " + what);
		spark.run();
		helper.assertTrue(burns(level, water), what + " did not light the water");
		Slicks.of(level).putOut(water.asLong());
	}

	// ---- The electrolyzer

	private static ElectrolyzerBlockEntity splitter(GameTestHelper helper, float pressure) {
		helper.setBlock(3, 1, 3, ModBlocks.ELECTROLYZER);
		ElectrolyzerBlockEntity machine = helper.getBlockEntity(new BlockPos(3, 1, 3), ElectrolyzerBlockEntity.class);
		machine.energy().setAmount(machine.energy().capacity());
		machine.setPressure(pressure);
		return machine;
	}

	/** Siren, blast, pipes on the ground, contents intact, everybody alive, and two ingots later it works again. */
	@GameTest(maxTicks = 900)
	public void tooMuchPressureChokesItButLosesNothing(GameTestHelper helper) {
		ElectrolyzerBlockEntity machine = splitter(helper, 0.98F);
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(SPOILED, 4 * BUCKET);
		helper.setBlock(4, 1, 3, ModBlocks.FLUID_PIPE);
		helper.setBlock(5, 1, 3, ModBlocks.FLUID_PIPE);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		Vec3 close = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 1, 5)));
		player.setPos(close);
		int[] siren = new int[1];
		boolean[] blown = new boolean[1];
		helper.onEachTick(() -> {
			if (machine.status() == MachineStatus.PRESSURE_ALARM) {
				siren[0]++;
				player.setPos(close);
			}
			if (!machine.isChoked() || blown[0]) {
				return;
			}
			blown[0] = true;
			long hydrogen = machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount;
			long water = machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount;
			helper.assertTrue(siren[0] >= 195, "only " + siren[0] + " ticks of siren");
			helper.assertValueEqual(4 * BUCKET, water + hydrogen / 3, "water and hydrogen after the blast");
			helper.assertTrue(helper.getBlockState(new BlockPos(4, 1, 3)).isAir(), "the pipe that touches it should jump off");
			helper.assertTrue(helper.getBlockState(new BlockPos(5, 1, 3)).is(ModBlocks.FLUID_PIPE), "the other pipe should stay");
			int pipes = helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).filter(stack -> stack.is(ModBlocks.FLUID_PIPE.asItem())).mapToInt(ItemStack::getCount).sum();
			helper.assertValueEqual(1, pipes, "pipes on the ground");
			helper.assertTrue(player.isAlive() && player.getHealth() >= 1, "the player: " + player.getHealth());
			helper.assertTrue(player.getDeltaMovement().length() > 0.2, "the player was not pushed");
			helper.runAfterDelay(20, () -> {
				helper.assertValueEqual(MachineStatus.CHOKED, machine.status(), "status");
				helper.assertValueEqual(water, machine.tanks().get(ElectrolyzerBlockEntity.WATER).amount, "a choked machine should not work");
				BlockPos pos = machine.getBlockPos();
				player.getInventory().clearContent();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TUNING_WRENCH));
				Runnable click = () -> player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
				player.getInventory().add(new ItemStack(Items.COPPER_INGOT));
				click.run();
				helper.assertTrue(machine.isChoked() && player.getInventory().countItem(Items.COPPER_INGOT) == 1, "one ingot is not enough");
				player.getInventory().add(new ItemStack(Items.COPPER_INGOT, 2));
				click.run();
				helper.assertFalse(machine.isChoked(), "it should be clean");
				helper.assertValueEqual(1, player.getInventory().countItem(Items.COPPER_INGOT), "ingots left");
				helper.getLevel().getServer().getPlayerList().remove(player);
				helper.succeed();
			});
		});
	}

	/** A lever, or clean water: the pressure goes down, even when the siren has started. */
	@GameTest(maxTicks = 900)
	public void aLeverOrCleanWaterSavesIt(GameTestHelper helper) {
		ElectrolyzerBlockEntity machine = splitter(helper, 0.99F);
		machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(SPOILED, 4 * BUCKET);
		boolean[] pulled = new boolean[1];
		helper.onEachTick(() -> {
			if (pulled[0] || machine.status() != MachineStatus.PRESSURE_ALARM) {
				return;
			}
			pulled[0] = true;
			helper.assertTrue(machine.comparatorSignal() >= 14, "a comparator should see it");
			helper.runAfterDelay(100, () -> helper.setBlock(2, 1, 3, Blocks.REDSTONE_BLOCK));
			helper.runAfterDelay(200, () -> {
				helper.assertFalse(machine.isChoked(), "it blew up");
				helper.assertValueEqual(MachineStatus.PRESSURE_HELD, machine.status(), "status");
				float before = machine.pressure();
				helper.assertTrue(before < 0.85F, "pressure " + before);
				// Clean water: the lever no longer matters, and the pressure keeps falling while it works.
				machine.tanks().get(ElectrolyzerBlockEntity.WATER).consume(Long.MAX_VALUE);
				machine.tanks().get(ElectrolyzerBlockEntity.WATER).produce(FluidVariant.of(Fluids.WATER), BUCKET);
				long hydrogen = machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount;
				helper.runAfterDelay(150, () -> {
					helper.assertTrue(machine.pressure() < before - 0.3F, "pressure " + machine.pressure());
					helper.assertTrue(machine.tanks().get(ElectrolyzerBlockEntity.HYDROGEN).amount > hydrogen, "it should work with clean water");
					helper.succeed();
				});
			});
		});
	}
}
