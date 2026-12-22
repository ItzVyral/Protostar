package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.StarLensBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.multiblock.PartPlacer;
import fr.vyral.protostar.multiblock.StructureCheck;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.TestProtection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The ring, the great moment, what a star eats, how it ends, and the light it gives. */
public class StarRingGameTest {
	private static final long BUCKET = FluidConstants.BUCKET;

	private static void check(GameTestHelper helper, boolean right, String what) {
		helper.assertTrue(right, what);
	}

	// ---- The ring

	@GameTest(maxTicks = 60)
	public void everyMissingBlockIsSeenWithinASecond(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.ring();
		check(helper, RingBlueprint.PLAN.cells().size() == 73, "the ring has 73 blocks");
		StructureCheck check = new StructureCheck(RingBlueprint.PLAN, arena.anchor());
		check.tick(arena.level());
		check(helper, check.result() == StructureCheck.Result.COMPLETE, "the ring should be whole");
		for (Blueprint.Cell cell : RingBlueprint.PLAN.cells()) {
			if (cell.part() == RingBlueprint.ANCHOR) {
				continue;
			}
			BlockPos pos = arena.anchor().offset(cell.offset());
			BlockState state = arena.level().getBlockState(pos);
			arena.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_NONE);
			for (int tick = 0; tick < 20; tick++) {
				check.tick(arena.level());
			}
			check(helper, check.result() == StructureCheck.Result.BROKEN && check.missing() == 1, "the hole at " + cell.offset() + " should be seen");
			arena.level().setBlock(pos, state, Block.UPDATE_NONE);
			check.look(arena.level(), pos);
			check(helper, check.result() == StructureCheck.Result.COMPLETE, "and the ring whole again");
		}
		arena.close();
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void partsFlyToTheirPlaceAcrossTheRing(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.level().setBlock(arena.anchor(), ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_ALL);
		ServerPlayer player = arena.witness(helper);
		player.snapTo(arena.anchor().getX() + 1.5, arena.anchor().getY(), arena.anchor().getZ() + 0.5);
		int placed = 0;
		for (Block block : new Block[] {ModBlocks.MACHINE_CASING, ModBlocks.CONFINEMENT_COIL, ModBlocks.PYLON_MAST, ModBlocks.PYLON_HEAD}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block, 64));
			while (PartPlacer.place(arena.core(), arena.level(), player, InteractionHand.MAIN_HAND) != null && placed < 100) {
				placed++;
			}
			int used = 64 - player.getItemInHand(InteractionHand.MAIN_HAND).getCount();
			int wanted = (int) RingBlueprint.PLAN.cells().stream().filter(cell -> cell.part().accepts(block)).count();
			check(helper, used == wanted, block.getName().getString() + ": " + used + " used for " + wanted);
		}
		helper.runAfterDelay(4, () -> {
			check(helper, arena.core().isWhole(), "the ring should be whole");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** The far end of the ring may stand on the land of somebody else. */
	@GameTest(maxTicks = 40)
	public void noPartLandsOnProtectedGround(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.level().setBlock(arena.anchor(), ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_ALL);
		ServerPlayer player = arena.witness(helper);
		BlockPos foot = arena.anchor().offset(Pylons.FEET.getFirst());
		player.snapTo(foot.getX() + 0.5, foot.getY(), foot.getZ() + 2.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.MACHINE_CASING, 4));
		var zone = TestProtection.protect(foot, foot);
		var result = PartPlacer.place(arena.core(), arena.level(), player, InteractionHand.MAIN_HAND);
		TestProtection.open(zone);
		check(helper, result != null && !result.consumesAction(), "the placement should be refused: " + result);
		check(helper, arena.level().getBlockState(foot).isAir() && player.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 4, "and cost nothing");
		arena.leave(player);
		arena.close();
		helper.succeed();
	}

	/** What the star takes with it when its anchor is destroyed: nothing but its light. */
	@GameTest(maxTicks = 60)
	public void anAnchorThatVanishesLeavesNoGhost(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		core.bear(arena.level());
		helper.runAfterDelay(25, () -> {
			check(helper, arena.level().getBlockState(Pylons.head(arena.anchor(), 2)).getValue(PylonHeadBlock.LIT), "the heads should shine");
			arena.level().setBlock(arena.anchor(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			StarView last = StarIndex.of(arena.level()).at(arena.anchor());
			check(helper, last != null && last.phase() == StarPhase.FADING, "the star should fade");
			check(helper, !arena.level().getBlockState(Pylons.head(arena.anchor(), 2)).getValue(PylonHeadBlock.LIT), "and the heads go dark");
			arena.close();
			helper.succeed();
		});
	}

	/** A chunk that sleeps is not a broken pylon: everything waits. */
	@GameTest(maxTicks = 40)
	public void aSleepingRingFreezesTheStar(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, false);
		arena.level().setBlock(arena.anchor(), ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_ALL);
		StarAnchorBlockEntity core = arena.core();
		core.fillUp();
		StarState star = core.bear(arena.level());
		star.set(33, 5_000, 0.5);
		long energy = core.energy().amount();
		for (int tick = 0; tick < 60; tick++) {
			core.serverTick(arena.level());
		}
		check(helper, core.asleep() && core.status() == MachineStatus.STAR_ASLEEP, "the ring should be asleep, it says " + core.status());
		check(helper, star.mass() == 33 && star.kelvin() == 5_000 && star.stability() == 0.5 && core.energy().amount() == energy, "nothing may change while it sleeps");
		StarView view = StarIndex.of(arena.level()).at(arena.anchor());
		check(helper, view != null && view.asleep(), "the others should see it asleep");
		star.set(33, 5_000, 0);
		star.enter(StarPhase.ALARM);
		star.setAge(1_400);
		core.serverTick(arena.level());
		check(helper, star.age() == 0, "the countdown should start again from the beginning");
		arena.close();
		helper.succeed();
	}

	// ---- The great moment

	@GameTest(maxTicks = 60)
	public void theIgnitionIsPaidOnceAtTheBirth(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		helper.runAfterDelay(3, () -> {
			var refusal = core.light(arena.level());
			check(helper, refusal == null, "nothing should forbid it: " + (refusal == null ? "" : refusal.getString()));
			core.star().setAge(Ignition.BIRTH - 10);
		});
		helper.runAfterDelay(8, () -> {
			check(helper, core.star() != null && core.star().phase() == StarPhase.IGNITING, "not born yet");
			check(helper, core.energy().amount() == 4_000_000 && core.tanks().get(0).amount == 64 * BUCKET, "nothing is paid before the birth");
		});
		helper.runAfterDelay(20, () -> {
			check(helper, core.star() != null && core.star().phase() == StarPhase.BURNING, "the star should be born");
			long energy = core.energy().amount();
			check(helper, energy <= 1_000_000 && energy > 990_000, "3,000,000 E should be paid once: " + energy);
			long hydrogen = core.tanks().get(0).amount;
			check(helper, hydrogen <= 16 * BUCKET && hydrogen > 15 * BUCKET, "48 buckets of hydrogen should be paid: " + hydrogen / 81);
			check(helper, core.tanks().get(1).amount == 2 * BUCKET, "6 buckets of helium should be paid");
			for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
				BlockState head = arena.level().getBlockState(Pylons.head(arena.anchor(), pylon));
				check(helper, !head.getValue(PylonHeadBlock.PRIMED) && head.getValue(PylonHeadBlock.LIT), "each ampoule should be used");
			}
			check(helper, StarIndex.of(arena.level()).at(arena.anchor()).phase() == StarPhase.BURNING, "everybody should see it");
			check(helper, arena.level().getBlockState(arena.anchor()).getDestroyProgress(helper.makeMockPlayer(GameType.SURVIVAL), arena.level(), arena.anchor()) == 0, "nobody may mine the anchor now");
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void aRingBrokenAtTheLastMomentCostsNothing(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		helper.runAfterDelay(3, () -> {
			core.light(arena.level());
			core.star().setAge(Ignition.BIRTH - 8);
		});
		helper.runAfterDelay(6, () -> arena.level().setBlock(arena.anchor().offset(16, 3, 0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
		helper.runAfterDelay(24, () -> {
			check(helper, core.star() == null, "the ignition should have stopped");
			check(helper, core.energy().amount() == 4_000_000 && core.tanks().get(0).amount == 64 * BUCKET && core.tanks().get(1).amount == 8 * BUCKET, "nothing should be paid");
			check(helper, arena.level().getBlockState(Pylons.head(arena.anchor(), 0)).getValue(PylonHeadBlock.PRIMED), "the ampoules should still be there");
			check(helper, StarIndex.of(arena.level()).at(arena.anchor()) == null, "no star should be left in the sky");
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void anIgnitionGoesOnAfterAReload(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		helper.runAfterDelay(3, () -> {
			core.light(arena.level());
			core.star().setAge(300);
			CompoundTag saved = core.saveWithFullMetadata(arena.level().registryAccess());
			StarAnchorBlockEntity read = (StarAnchorBlockEntity) BlockEntity.loadStatic(arena.anchor(), arena.level().getBlockState(arena.anchor()), saved, arena.level().registryAccess());
			arena.level().removeBlockEntity(arena.anchor());
			arena.level().setBlockEntity(read);
		});
		helper.runAfterDelay(8, () -> {
			StarAnchorBlockEntity read = arena.core();
			check(helper, read != core && read.star() != null && read.star().phase() == StarPhase.IGNITING, "it should still be igniting");
			check(helper, read.star().age() >= 300 && read.star().age() < 320, "from where it was: " + read.star().age());
			read.star().setAge(Ignition.BIRTH - 4);
		});
		helper.runAfterDelay(20, () -> {
			check(helper, arena.core().star().phase() == StarPhase.BURNING, "and the star should be born");
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void aBlockedSkyIsExplained(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		arena.level().setBlock(arena.anchor().above(StarView.HEIGHT + 3), Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
		helper.runAfterDelay(25, () -> {
			check(helper, core.status() == MachineStatus.SKY_BLOCKED, "it should say that the sky is blocked, not " + core.status());
			check(helper, core.light(arena.level()) != null && core.star() == null, "and refuse to start");
			arena.close();
			helper.succeed();
		});
	}

	// ---- Food

	private static <T extends Entity> T into(StarArena arena, T entity, double x, double y, double z) {
		Vec3 middle = StarView.centre(arena.anchor());
		entity.snapTo(middle.x + x, middle.y + y, middle.z + z);
		arena.level().addFreshEntity(entity);
		return entity;
	}

	@GameTest(maxTicks = 200)
	public void itEatsWhatIsThrownAndSpitsWhatBelongsToSomebody(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(level);
		star.set(30, 5_000, 0.9);
		ItemEntity diamonds = into(arena, new ItemEntity(level, 0, 0, 0, new ItemStack(Items.DIAMOND, 4)), 0, -9, 0);
		ItemStack box = new ItemStack(Items.SHULKER_BOX.asItem());
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.NETHERITE_INGOT, 5))));
		ItemEntity full = into(arena, new ItemEntity(level, 0, 0, 0, box), 6, 0, 0);
		Creeper creeper = into(arena, EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND), 0, 0, 7);
		var wolf = into(arena, EntityTypes.WOLF.create(level, EntitySpawnReason.COMMAND), 0, 0, -7);
		ServerPlayer owner = arena.witness(helper);
		wolf.tame(owner);
		ChestBlockEntity chest = new ChestBlockEntity(arena.anchor(), Blocks.CHEST.defaultBlockState());
		chest.setItem(0, new ItemStack(Items.EMERALD, 9));
		LiftedBlockEntity lifted = LiftedBlockEntity.create(level, arena.anchor().above(StarView.HEIGHT).east(4), Blocks.CHEST.defaultBlockState(), chest.saveWithoutMetadata(level.registryAccess()), owner);
		level.addFreshEntity(lifted);
		into(arena, lifted, -6, 0, 0);
		helper.runAfterDelay(60, () -> {
			check(helper, diamonds.isRemoved(), "the diamonds should be eaten");
			check(helper, creeper.isRemoved(), "the creeper should be swallowed");
			check(helper, star.mass() > 30.5, "it should have grown: " + star.mass());
			check(helper, full.isAlive() && !full.getItem().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).equals(ItemContainerContents.EMPTY), "a full box must come back full");
			check(helper, wolf.isAlive(), "a tamed wolf must come back");
			check(helper, !lifted.isRemoved() && lifted.hasContent() || countEmeralds(level, arena.anchor()) == 9, "a full chest must come back full");
			for (Entity entity : List.of(full, wolf, lifted)) {
				entity.discard();
			}
			arena.leave(owner);
			arena.close();
			helper.succeed();
		});
	}

	private static int countEmeralds(ServerLevel level, BlockPos around) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(around.offset(-24, -30, -24), around.offset(24, 34, 24))) {
			if (level.getBlockState(pos).is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				count += chest.countItem(Items.EMERALD);
			}
		}
		return count;
	}

	@GameTest(maxTicks = 60)
	public void theAnchorFeedsItsStar(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(arena.level());
		star.set(30, 5_000, 0.9);
		core.setItem(0, new ItemStack(Items.IRON_INGOT, 3));
		ItemStack box = new ItemStack(Items.SHULKER_BOX.asItem());
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIRT))));
		check(helper, !core.canPlaceItem(1, box), "a full box must not enter the anchor");
		helper.runAfterDelay(40, () -> {
			check(helper, core.getItem(0).isEmpty(), "the three ingots should be gone, one every ten ticks");
			check(helper, star.kelvin() < 4_960, "iron should have cooled it: " + star.kelvin());
			arena.close();
			helper.succeed();
		});
	}

	// ---- The end

	@GameTest(maxTicks = 160)
	public void withoutCratersTheAccidentOnlyBreaksTheRing(GameTestHelper helper) {
		StarArena.set("starAccidents", true);
		StarArena.set("starTerrainDamage", false);
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.ground();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		core.setItem(2, new ItemStack(Items.COAL, 1));
		ServerPlayer player = arena.witness(helper);
		level.setBlock(arena.anchor().offset(5, 0, 2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		ItemFrame frame = new ItemFrame(level, arena.anchor().offset(4, 0, 2), Direction.WEST);
		frame.setItem(new ItemStack(Items.DIAMOND));
		level.addFreshEntity(frame);
		StarState star = core.bear(level);
		star.set(50, 7_000, 0);
		Map<BlockPos, BlockState> before = new HashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(-20, -2, -20), arena.anchor().offset(20, 12, 20))) {
			before.put(pos.immutable(), level.getBlockState(pos));
		}
		core.setSqueeze(4);
		helper.runAfterDelay(4, () -> {
			check(helper, star.phase() == StarPhase.ALARM, "the alarm should ring, not " + star.phase());
			check(helper, star.age() < 10, "with the whole countdown");
			star.setAge(StarBalance.ALARM_TICKS - 2);
		});
		helper.runAfterDelay(9, () -> {
			check(helper, star.phase() == StarPhase.COLLAPSING, "it should collapse");
			star.setAge(Collapse.TICKS - 10);
		});
		helper.runAfterDelay(130, () -> {
			check(helper, core.star() == null, "the star should be gone");
			List<String> changed = new ArrayList<>();
			int heads = 0;
			int torn = 0;
			for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
				BlockState now = level.getBlockState(entry.getKey());
				if (now.getBlock() != entry.getValue().getBlock() && !(now.getBlock() instanceof PartBlock && entry.getValue().isAir())) {
					if (entry.getValue().is(ModBlocks.PYLON_HEAD)) {
						heads++;
					} else if (entry.getValue().getBlock() instanceof PartBlock) {
						torn++;
					} else {
						changed.add(entry.getKey() + " " + entry.getValue().getBlock() + " -> " + now.getBlock());
					}
				}
			}
			check(helper, heads == 8 && torn > 24 && torn <= 32, "the upper half of the pylons should be off: " + heads + ", " + torn);
			StarArena.set("starTerrainDamage", true);
			check(helper, changed.isEmpty(), "nothing else may change: " + changed);
			check(helper, core.energy().amount() > 3_900_000 && core.tanks().get(1).amount == 8 * BUCKET, "the anchor keeps what it holds");
			check(helper, frame.isAlive() && frame.getItem().is(Items.DIAMOND), "the frame should still hang");
			check(helper, player.isAlive(), "nobody dies of it");
			check(helper, StarIndex.of(level).at(arena.anchor()).phase() == StarPhase.BURST, "the players should still see its smoke");
			frame.discard();
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** Real craters, for the servers that ask for them. Even then, what holds something comes out whole. */
	@GameTest(maxTicks = 120)
	public void realDamageSparesWhatHoldsSomething(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.ground();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		BlockPos chestPos = arena.anchor().offset(3, 0, 3);
		level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		((ChestBlockEntity) level.getBlockEntity(chestPos)).setItem(4, new ItemStack(Items.EMERALD, 9));
		StarAccident.burst(level, arena.last(StarStage.PROTOSTAR, 40, true));
		helper.runAfterDelay(90, () -> {
			int holes = 0;
			for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(-14, -1, -14), arena.anchor().offset(14, -1, 14))) {
				holes += level.getBlockState(pos).isAir() ? 1 : 0;
			}
			check(helper, holes > 10, "the ground should be damaged: " + holes);
			check(helper, level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest && chest.countItem(Items.EMERALD) == 9, "the chest should keep everything");
			check(helper, arena.core() == core && core.energy().amount() == 4_000_000, "so should the anchor");
			check(helper, level.getBlockState(arena.anchor().offset(16, 3, 0)).is(ModBlocks.PYLON_MAST), "and the lower half of the pylons should stand");
			level.getEntitiesOfClass(ItemEntity.class, new AABB(arena.anchor()).inflate(30)).forEach(Entity::discard);
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void nobodyThereMeansNoAccident(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(arena.level());
		star.set(50, 7_000, 0);
		core.setSqueeze(4);
		ServerPlayer player = arena.witness(helper);
		helper.runAfterDelay(4, () -> {
			star.setAge(1_300);
			// The last witness runs away.
			player.snapTo(arena.anchor().getX() + 2_000, 100, arena.anchor().getZ());
		});
		helper.runAfterDelay(20, () -> {
			check(helper, star.phase() == StarPhase.ALARM && star.age() == 0, "the countdown should wait at its beginning, it is at " + star.age());
			star.vent();
		});
		helper.runAfterDelay(26, () -> {
			check(helper, star.phase() == StarPhase.BURNING && star.mass() < 38.5, "the relief valve should save it");
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	// ---- Light

	@GameTest(maxTicks = 120)
	public void theLensesShareTheLightAndNeverMakeMore(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(level);
		star.set(12, 3_200, 0.9);
		List<StarLensBlockEntity> lenses = new ArrayList<>();
		for (int index = 0; index < 4; index++) {
			BlockPos pos = arena.anchor().offset(index * 2 - 3, 2, 6);
			level.setBlock(pos, ModBlocks.STAR_LENS.defaultBlockState(), Block.UPDATE_ALL);
			lenses.add((StarLensBlockEntity) level.getBlockEntity(pos));
		}
		// Two of them look at each other: what goes round must melt away.
		lenses.get(0).aimAt(lenses.get(1).getBlockPos());
		lenses.get(1).aimAt(lenses.get(0).getBlockPos());
		BlockPos battery = arena.anchor().offset(8, 2, 12);
		level.setBlock(battery, ModBlocks.BATTERY.defaultBlockState(), Block.UPDATE_ALL);
		lenses.get(3).aimAt(battery);
		// And one sees nothing.
		BlockPos blind = arena.anchor().offset(0, 2, -6);
		level.setBlock(blind, ModBlocks.STAR_LENS.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(blind.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(blind.above().north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(blind.above().south(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		long[] start = new long[1];
		helper.runAfterDelay(50, () -> start[0] = total(lenses, level, battery));
		helper.runAfterDelay(90, () -> {
			long gained = total(lenses, level, battery) - start[0];
			double most = core.light() * 40;
			check(helper, gained > 0, "the lenses should gather something");
			check(helper, gained <= most * 1.01 + 8, "never more than the star gives: " + gained + " for " + most);
			long stored = ((MachineBlockEntity) level.getBlockEntity(battery)).energy().amount();
			check(helper, stored > 500, "the battery should be fed by the beam: " + stored);
			StarLensBlockEntity hidden = (StarLensBlockEntity) level.getBlockEntity(blind);
			check(helper, hidden.energy().amount() == 0 && hidden.status() == MachineStatus.LINE_BLOCKED, "a hidden lens gathers nothing, it says " + hidden.status());
			arena.close();
			helper.succeed();
		});
	}

	private static long total(List<StarLensBlockEntity> lenses, ServerLevel level, BlockPos battery) {
		return lenses.stream().mapToLong(lens -> lens.energy().amount()).sum() + ((MachineBlockEntity) level.getBlockEntity(battery)).energy().amount();
	}

	@GameTest(maxTicks = 60)
	public void nightsAreQuietUnderAGoldenStar(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(arena.level());
		star.set(50, 7_600, 0.9);
		helper.runAfterDelay(15, () -> {
			check(helper, star.stage() == StarStage.YELLOW_DWARF, "it should be golden");
			check(helper, QuietNights.isLit(arena.level(), arena.anchor().offset(3, 12, 3)), "under it, no monster is born");
			check(helper, !QuietNights.isLit(arena.level(), arena.anchor().offset(120, 0, 0)), "far away, the night is the night");
			arena.close();
			helper.succeed();
		});
	}

	// ---- Cost

	@GameTest(maxTicks = 60)
	public void eightStarsAndTheirLensesAreCheap(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(level);
		star.set(50, 7_600, 0.9);
		List<StarLensBlockEntity> lenses = new ArrayList<>();
		for (int index = 0; index < 8; index++) {
			BlockPos pos = arena.anchor().offset(index % 4 * 3 - 5, 1, 4 + index / 4 * 3);
			level.setBlock(pos, ModBlocks.STAR_LENS.defaultBlockState(), Block.UPDATE_ALL);
			StarLensBlockEntity lens = (StarLensBlockEntity) level.getBlockEntity(pos);
			lens.aimAt(arena.anchor());
			lenses.add(lens);
		}
		helper.runAfterDelay(25, () -> {
			for (int warm = 0; warm < 400; warm++) {
				tick(level, core, lenses);
			}
			// The best of five rounds: what else the computer is doing must not decide.
			double each = Double.MAX_VALUE;
			for (int round = 0; round < 5; round++) {
				long start = System.nanoTime();
				for (int tick = 0; tick < 200; tick++) {
					tick(level, core, lenses);
				}
				each = Math.min(each, (System.nanoTime() - start) / 1.0E6 / 200);
			}
			Protostar.LOGGER.info("One star and 8 lenses: {} ms per tick, so {} ms for 8 stars and 64 lenses", String.format("%.4f", each), String.format("%.3f", each * 8));
			check(helper, each * 8 < 1, "8 stars and 64 lenses must cost less than 1 ms per tick: " + each * 8);
			arena.close();
			helper.succeed();
		});
	}

	private static void tick(ServerLevel level, StarAnchorBlockEntity core, List<StarLensBlockEntity> lenses) {
		core.serverTick(level);
		lenses.forEach(lens -> lens.serverTick(level));
	}
}
