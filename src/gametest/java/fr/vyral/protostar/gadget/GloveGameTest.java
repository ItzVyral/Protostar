package fr.vyral.protostar.gadget;

import fr.vyral.protostar.machine.BatteryBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.test.TestProtection;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

/** The gravity glove: what it catches, what it refuses, and above all that nothing it holds can ever be lost. */
public class GloveGameTest {
	private static final BlockPos TARGET = new BlockPos(5, 2, 3);

	/** A player in survival, with a charged glove, looking east along the row of the target. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		for (int x = 0; x < 7; x++) {
			for (int z = 1; z < 6; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
			}
		}
		BlockPos feet = helper.absolutePos(new BlockPos(1, 1, 3));
		player.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, -90, 0);
		player.setYHeadRot(-90);
		player.setNoGravity(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, GravityGloveItem.charged());
		return player;
	}

	private static void press(ServerPlayer player) {
		player.startUsingItem(InteractionHand.MAIN_HAND);
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		GravityGlove.end(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
	}

	private static long energy(ServerPlayer player) {
		return GravityGloveItem.getStored(player.getMainHandItem());
	}

	/** Everything of one kind around: in containers, in the air inside a block, on the ground. */
	private static int total(GameTestHelper helper, Item item) {
		int sum = 0;
		for (BlockPos pos : BlockPos.betweenClosed(-3, -2, -3, 11, 10, 11)) {
			if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof Container container) {
				sum += container.countItem(item);
			}
		}
		AABB area = new AABB(helper.absolutePos(new BlockPos(4, 4, 4))).inflate(8);
		for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area)) {
			sum += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
		}
		for (LiftedBlockEntity block : helper.getLevel().getEntitiesOfClass(LiftedBlockEntity.class, area)) {
			sum += contentOf(helper.getLevel(), block).countItem(item);
		}
		return sum;
	}

	private static Container contentOf(ServerLevel level, LiftedBlockEntity block) {
		CompoundTag saved = save(level, block);
		CompoundTag content = saved.getCompoundOrEmpty("content").copy();
		content.putString("id", "minecraft:barrel");
		return (Container) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(BlockPos.ZERO, Blocks.BARREL.defaultBlockState(), content, level.registryAccess());
	}

	private static CompoundTag save(ServerLevel level, Entity entity) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		entity.saveWithoutId(output);
		return output.buildResult();
	}

	private static void chest(GameTestHelper helper, Item item, int count) {
		helper.setBlock(TARGET, Blocks.BARREL);
		Container chest = (Container) helper.getLevel().getBlockEntity(helper.absolutePos(TARGET));
		chest.setItem(4, new ItemStack(item, count));
	}

	// ---- Holding and throwing

	@GameTest(maxTicks = 120)
	public void aThrownCreeperIsStillACreeper(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Creeper creeper = helper.spawn(EntityTypes.CREEPER, new BlockPos(5, 1, 3));
		press(player);
		long before = energy(player);
		helper.runAfterDelay(30, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == creeper, "the creeper should be held");
			helper.assertTrue(creeper.isAlive() && creeper.getSwellDir() < 0, "a held creeper must not blow up");
			double distance = creeper.getBoundingBox().getCenter().distanceTo(player.getEyePosition().add(player.getLookAngle().scale(4)));
			helper.assertTrue(distance < 1.6, "the creeper hangs " + distance + " blocks away from its place");
			long used = before - energy(player);
			helper.assertTrue(used >= GravityGlove.GRAB_USE + 15 * GravityGlove.HOLD_USE && used <= GravityGlove.GRAB_USE + 31 * GravityGlove.HOLD_USE, "energy used: " + used);
			// Straight up, against the ceiling of the test.
			player.setXRot(-90);
			GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.THROW, 0));
			helper.assertTrue(GravityGlove.heldBy(player) == null, "nothing should be held after the throw");
			helper.assertTrue(creeper.getDeltaMovement().y > 1.2, "speed of the throw: " + creeper.getDeltaMovement());
		});
		double[] top = {0};
		helper.onEachTick(() -> top[0] = Math.max(top[0], creeper.getY() - helper.absolutePos(BlockPos.ZERO).getY()));
		helper.runAfterDelay(50, () -> {
			helper.assertTrue(top[0] > 5, "the creeper only rose to " + top[0]);
			helper.assertTrue(creeper.isAlive(), "still a creeper");
			helper.assertTrue(GravityGlove.heldBy(player) == null, "the glove must wait for the button to go up");
			creeper.discard();
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aThrownBlockHurts(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
		press(player);
		Zombie[] zombie = new Zombie[1];
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) instanceof LiftedBlockEntity, "the stone should be held");
			helper.setBlock(new BlockPos(7, 1, 3), Blocks.STONE);
			helper.setBlock(new BlockPos(7, 2, 3), Blocks.STONE);
			zombie[0] = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(6, 1, 3));
			zombie[0].setNoAi(true);
			zombie[0].setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.THROW, 0));
		});
		helper.runAfterDelay(35, () -> {
			helper.assertTrue(zombie[0].getHealth() < 16, "health of the zombie: " + zombie[0].getHealth());
			helper.assertTrue(zombie[0].getLastHurtByMob() == player || zombie[0].getLastDamageSource() != null && zombie[0].getLastDamageSource().getEntity() == player, "the blow should be credited to the player");
			leave(helper, player);
		});
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(LiftedBlockEntity.class, zombie[0].getBoundingBox().inflate(8)).isEmpty(), "the stone should be a block again");
			helper.succeed();
		});
	}

	// ---- Blocks keep what they hold

	@GameTest(maxTicks = 160)
	public void aLiftedChestKeepsItsContent(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		chest(helper, Items.EMERALD, 37);
		press(player);
		helper.onEachTick(() -> {
			if (helper.getTick() < 100) {
				helper.assertValueEqual(37, total(helper, Items.EMERALD), "emeralds, at every moment");
			}
		});
		helper.runAfterDelay(20, () -> {
			helper.assertBlockPresent(Blocks.AIR, TARGET);
			helper.assertTrue(GravityGlove.heldBy(player) instanceof LiftedBlockEntity, "the barrel should be held");
			player.releaseUsingItem();
		});
		helper.runAfterDelay(70, () -> {
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(LiftedBlockEntity.class, player.getBoundingBox().inflate(10)).isEmpty(), "the barrel should have landed");
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(10)).isEmpty(), "nothing should have fallen out");
		});
		helper.runAfterDelay(100, () -> {
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void aLiftedBatteryKeepsItsEnergy(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, ModBlocks.BATTERY);
		helper.getBlockEntity(TARGET, BatteryBlockEntity.class).energy().setAmount(123_456);
		press(player);
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) instanceof LiftedBlockEntity, "the battery should be held");
			GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.TURN, 0));
			player.releaseUsingItem();
		});
		helper.runAfterDelay(80, () -> {
			long found = -1;
			for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 9, 6, 7)) {
				if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof BatteryBlockEntity battery) {
					found = battery.energy().amount();
				}
			}
			helper.assertValueEqual(123_456L, found, "energy of the battery once it has landed");
			leave(helper, player);
			helper.succeed();
		});
	}

	/** Each way for a player to stop holding, one after the other: the chest must always come back down whole. */
	private static void survives(GameTestHelper helper, Consumer<ServerPlayer> accident) {
		ServerPlayer player = player(helper);
		chest(helper, Items.LAPIS_LAZULI, 21);
		press(player);
		helper.onEachTick(() -> {
			if (helper.getTick() < 90) {
				helper.assertValueEqual(21, total(helper, Items.LAPIS_LAZULI), "lapis, at every moment");
			}
		});
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) != null, "the barrel should be held");
			accident.accept(player);
		});
		helper.runAfterDelay(17, () -> helper.assertTrue(GravityGlove.heldBy(player) == null, "the barrel should be free"));
		helper.runAfterDelay(80, () -> helper.assertTrue(
				helper.getLevel().getEntitiesOfClass(LiftedBlockEntity.class, new AABB(helper.absolutePos(TARGET)).inflate(10)).isEmpty(), "the barrel should be a block again"));
		helper.runAfterDelay(90, () -> {
			if (helper.getLevel().getServer().getPlayerList().getPlayer(player.getUUID()) != null) {
				leave(helper, player);
			}
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void changingItemLetsGo(GameTestHelper helper) {
		survives(helper, player -> player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)));
	}

	@GameTest(maxTicks = 120)
	public void dyingLetsGo(GameTestHelper helper) {
		survives(helper, player -> {
			player.setHealth(0);
			player.die(helper.getLevel().damageSources().genericKill());
		});
	}

	@GameTest(maxTicks = 120)
	public void leavingLetsGo(GameTestHelper helper) {
		survives(helper, player -> helper.getLevel().getServer().getPlayerList().remove(player));
	}

	@GameTest(maxTicks = 120)
	public void changingDimensionLetsGo(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		helper.assertTrue(nether != null, "the Nether should exist in the test world");
		survives(helper, player -> player.teleportTo(nether, 0.5, 100, 0.5, java.util.Set.of(), 0, 0, true));
	}

	@GameTest(maxTicks = 120)
	public void anEmptyGloveLetsGo(GameTestHelper helper) {
		survives(helper, player -> GravityGloveItem.drain(player.getMainHandItem(), GravityGloveItem.CAPACITY));
	}

	/** Thrown into solid rock, with no free place within reach: it breaks like any block, and spills what it holds. */
	@GameTest
	public void withoutRoomEverythingFallsAsItems(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos center = helper.absolutePos(new BlockPos(4, 60, 4));
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		ServerPlayer player = player(helper);
		chest(helper, Items.QUARTZ, 9);
		BlockPos chest = helper.absolutePos(TARGET);
		CompoundTag content = level.getBlockEntity(chest).saveWithoutMetadata(level.registryAccess());
		LiftedBlockEntity lifted = LiftedBlockEntity.create(level, center, Blocks.BARREL.defaultBlockState(), content, player);
		level.addFreshEntity(lifted);
		lifted.settle(level);
		int quartz = 0;
		int barrels = 0;
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(4))) {
			quartz += entity.getItem().is(Items.QUARTZ) ? entity.getItem().getCount() : 0;
			barrels += entity.getItem().is(Items.BARREL) ? entity.getItem().getCount() : 0;
			entity.discard();
		}
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		leave(helper, player);
		helper.assertValueEqual(9, quartz, "quartz spilled");
		helper.assertValueEqual(1, barrels, "barrels");
		helper.assertTrue(lifted.isRemoved(), "the lifted block should be gone");
		helper.succeed();
	}

	/** The server stops while a chest is in the air: it is saved like any entity, and falls once read again. */
	@GameTest(maxTicks = 120)
	public void aLiftedBlockIsSavedWithTheWorld(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		chest(helper, Items.REDSTONE, 12);
		press(player);
		helper.runAfterDelay(15, () -> {
			ServerLevel level = helper.getLevel();
			Entity held = GravityGlove.heldBy(player);
			helper.assertTrue(held instanceof LiftedBlockEntity, "the barrel should be held");
			CompoundTag saved = save(level, held);
			leave(helper, player);
			held.discard();
			LiftedBlockEntity read = new LiftedBlockEntity(fr.vyral.protostar.registry.ModEntities.LIFTED_BLOCK, level);
			read.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
			helper.assertFalse(read.isHeld(), "nobody holds it any more");
			level.addFreshEntity(read);
		});
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(12, total(helper, Items.REDSTONE), "redstone once it has landed");
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(LiftedBlockEntity.class, new AABB(helper.absolutePos(TARGET)).inflate(10)).isEmpty(), "the barrel should be a block again");
			helper.succeed();
		});
	}

	// ---- Limits

	@GameTest(maxTicks = 60)
	public void someThingsCannotBeMoved(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (Block block : List.of(Blocks.BEDROCK, Blocks.SPAWNER, Blocks.END_PORTAL_FRAME, Blocks.OAK_DOOR, Blocks.REINFORCED_DEEPSLATE)) {
			helper.setBlock(TARGET, block);
			helper.assertValueEqual(GravityGlove.Refusal.UNMOVABLE, GravityGlove.refuse(player, helper.absolutePos(TARGET)), "answer for " + block);
		}
		helper.setBlock(TARGET, Blocks.STONE);
		helper.assertTrue(GravityGlove.refuse(player, helper.absolutePos(TARGET)) == null, "a stone can be moved");
		player.setGameMode(GameType.ADVENTURE);
		helper.assertValueEqual(GravityGlove.Refusal.PROTECTED, GravityGlove.refuse(player, helper.absolutePos(TARGET)), "answer in adventure mode");
		player.setGameMode(GameType.SURVIVAL);

		Entity wither = helper.spawn(EntityTypes.WITHER, new BlockPos(5, 4, 5));
		helper.assertValueEqual(GravityGlove.Refusal.TOO_STRONG, GravityGlove.refuse(player, wither), "answer for a boss");
		wither.discard();
		ServerPlayer other = helper.makeMockServerPlayerInLevel();
		helper.assertValueEqual(GravityGlove.Refusal.TOO_STRONG, GravityGlove.refuse(player, other), "answer for a player");
		var horse = helper.spawn(EntityTypes.HORSE, new BlockPos(5, 1, 5));
		other.startRiding(horse, true, true);
		helper.assertValueEqual(GravityGlove.Refusal.TAKEN, GravityGlove.refuse(player, horse), "answer for a horse with its rider");
		other.stopRiding();
		var wolf = helper.spawn(EntityTypes.WOLF, new BlockPos(5, 1, 4));
		wolf.tame(other);
		helper.assertValueEqual(GravityGlove.Refusal.NOT_YOURS, GravityGlove.refuse(player, wolf), "answer for the dog of someone else");
		horse.discard();
		wolf.discard();
		helper.getLevel().getServer().getPlayerList().remove(other);
		leave(helper, player);
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void wallsAndDistanceProtect(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		var pig = helper.spawn(EntityTypes.PIG, new BlockPos(6, 1, 3));
		pig.setNoAi(true);
		player.setXRot(15);
		for (int y = 1; y < 4; y++) {
			helper.setBlock(new BlockPos(3, y, 3), Blocks.BEDROCK);
		}
		press(player);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == null, "nothing can be caught through a wall");
			// Orders without anything in hand, as a modified client could send them.
			for (GloveActionPayload.Action action : GloveActionPayload.Action.values()) {
				GravityGlove.act(player, new GloveActionPayload(action, 127));
			}
			helper.assertTrue(pig.getDeltaMovement().horizontalDistance() < 0.01, "the pig should not have moved");
			player.releaseUsingItem();
			for (int y = 1; y < 4; y++) {
				helper.setBlock(new BlockPos(3, y, 3), Blocks.AIR);
			}
			player.snapTo(player.getX() - 8, player.getY(), player.getZ(), -90, 5);
		});
		helper.runAfterDelay(12, () -> press(player));
		helper.runAfterDelay(22, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == null, "nothing can be caught from too far");
			pig.discard();
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void theWheelStaysWithinReach(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setXRot(-60);
		var item = new ItemEntity(helper.getLevel(), player.getX() + 1.5, player.getEyeY() + 2.6, player.getZ(), new ItemStack(Items.BRICK), 0, 0, 0);
		item.setNoGravity(true);
		helper.getLevel().addFreshEntity(item);
		press(player);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == item, "the brick should be held");
			for (int index = 0; index < 50; index++) {
				GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.REACH, 127));
			}
		});
		helper.runAfterDelay(45, () -> {
			double distance = item.position().distanceTo(player.getEyePosition());
			helper.assertTrue(GravityGlove.reach(player) == 9 && distance > 5 && distance < 10.5, "distance after turning the wheel madly: " + distance);
			item.discard();
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest
	public void aBatteryChargesTheGlove(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(fr.vyral.protostar.registry.ModItems.GRAVITY_GLOVE));
		helper.setBlock(TARGET, ModBlocks.BATTERY);
		BatteryBlockEntity battery = helper.getBlockEntity(TARGET, BatteryBlockEntity.class);
		battery.energy().setAmount(25_000);
		helper.assertValueEqual(25_000L, GloveCharging.charge(player, InteractionHand.MAIN_HAND, battery), "energy moved");
		helper.assertValueEqual(25_000L, energy(player), "energy of the glove");
		helper.assertValueEqual(0L, battery.energy().amount(), "energy left in the battery");
		battery.energy().setAmount(200_000);
		GloveCharging.charge(player, InteractionHand.MAIN_HAND, battery);
		helper.assertValueEqual(GravityGloveItem.CAPACITY, energy(player), "energy of the glove, full");
		helper.assertValueEqual(200_000 - (GravityGloveItem.CAPACITY - 25_000), battery.energy().amount(), "energy left in the full battery");
		leave(helper, player);
		helper.succeed();
	}

	// ---- Protected places

	private static int blocks(GameTestHelper helper, Block block, int fromX, int toX) {
		int sum = 0;
		for (BlockPos pos : BlockPos.betweenClosed(fromX, -2, -3, toX, 10, 9)) {
			sum += helper.getLevel().getBlockState(helper.absolutePos(pos)).is(block) ? 1 : 0;
		}
		return sum;
	}

	/** Leaving the game with a chest above a protected place must not put it there. */
	@GameTest(maxTicks = 120)
	public void leavingDoesNotOpenProtectedPlaces(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		chest(helper, Items.EMERALD, 37);
		press(player);
		BoundingBox[] zone = new BoundingBox[1];
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) instanceof LiftedBlockEntity, "the barrel should be held");
			zone[0] = TestProtection.protect(helper.absolutePos(new BlockPos(3, -3, -3)), helper.absolutePos(new BlockPos(12, 10, 9)));
			helper.getLevel().getServer().getPlayerList().remove(player);
		});
		helper.runAfterDelay(80, () -> {
			TestProtection.open(zone[0]);
			helper.assertValueEqual(0, blocks(helper, Blocks.BARREL, 3, 12), "barrels in the protected place");
			helper.assertValueEqual(37, total(helper, Items.EMERALD), "emeralds");
			helper.succeed();
		});
	}

	/** The rights are those of the last player who held the block, not of the one who lifted it. */
	@GameTest(maxTicks = 160)
	public void aCaughtBlockFollowsTheRightsOfItsNewHolder(GameTestHelper helper) {
		ServerPlayer thief = player(helper);
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		owner.snapTo(thief.getX() - 3, thief.getY(), thief.getZ(), 90, 0);
		BoundingBox zone = TestProtection.protect(helper.absolutePos(new BlockPos(5, -3, -3)), helper.absolutePos(new BlockPos(14, 10, 9)), owner.getUUID());
		ServerLevel level = helper.getLevel();
		LiftedBlockEntity lifted = LiftedBlockEntity.create(level, helper.absolutePos(new BlockPos(3, 2, 3)), Blocks.GOLD_BLOCK.defaultBlockState(), null, owner);
		level.addFreshEntity(lifted);
		press(thief);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(GravityGlove.heldBy(thief) == lifted, "the block should have changed hands");
			for (int index = 0; index < 3; index++) {
				GravityGlove.act(thief, new GloveActionPayload(GloveActionPayload.Action.REACH, 3));
			}
		});
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(lifted.getX() > helper.absolutePos(new BlockPos(6, 0, 0)).getX(), "the block should hang above the protected place");
			thief.releaseUsingItem();
		});
		helper.runAfterDelay(120, () -> {
			TestProtection.open(zone);
			helper.assertTrue(lifted.isRemoved(), "the block should have landed");
			helper.assertValueEqual(0, blocks(helper, Blocks.GOLD_BLOCK, 5, 14), "gold blocks in the protected place");
			helper.assertValueEqual(1, blocks(helper, Blocks.GOLD_BLOCK, -3, 4) + total(helper, Items.GOLD_BLOCK), "gold blocks anywhere else");
			level.getServer().getPlayerList().remove(owner);
			leave(helper, thief);
			helper.succeed();
		});
	}

	// ---- Time and void

	/** Only the flight counts: a block carried around for a minute must still fly once thrown. */
	@GameTest(maxTicks = 1400)
	public void aBlockHeldForLongStillFlies(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.DEEPSLATE);
		press(player);
		Entity[] held = new Entity[1];
		double[] start = new double[1];
		helper.runAfterDelay(1210, () -> {
			held[0] = GravityGlove.heldBy(player);
			helper.assertTrue(held[0] instanceof LiftedBlockEntity, "the block should still be held");
			player.setXRot(-90);
			start[0] = held[0].getY();
			GravityGlove.act(player, new GloveActionPayload(GloveActionPayload.Action.THROW, 0));
		});
		helper.runAfterDelay(1216, () -> {
			helper.assertFalse(held[0].isRemoved(), "the block should be in the air, not set in it");
			helper.assertTrue(held[0].getY() > start[0] + 2, "the block only rose by " + (held[0].getY() - start[0]));
		});
		helper.runAfterDelay(1380, () -> {
			helper.assertTrue(held[0].isRemoved(), "the block should have landed");
			leave(helper, player);
			helper.succeed();
		});
	}

	private static LiftedBlockEntity fullBarrel(GameTestHelper helper, ServerPlayer player, Item item, int count, BlockPos from) {
		ServerLevel level = helper.getLevel();
		chest(helper, item, count);
		BlockPos chest = helper.absolutePos(TARGET);
		CompoundTag content = level.getBlockEntity(chest).saveWithoutMetadata(level.registryAccess());
		((Container) level.getBlockEntity(chest)).clearContent();
		helper.setBlock(TARGET, Blocks.AIR);
		LiftedBlockEntity lifted = LiftedBlockEntity.create(level, from, Blocks.BARREL.defaultBlockState(), content, player);
		lifted.setHeld(false);
		level.addFreshEntity(lifted);
		return lifted;
	}

	@GameTest(maxTicks = 60)
	public void theVoidGivesBlocksBack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		LiftedBlockEntity lifted = fullBarrel(helper, player, Items.PRISMARINE_SHARD, 23, helper.absolutePos(TARGET));
		lifted.snapTo(lifted.getX(), helper.getLevel().getMinY() - 70, lifted.getZ());
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(lifted.isRemoved(), "the void should have been reached");
			helper.assertValueEqual(23, total(helper, Items.PRISMARINE_SHARD), "shards after the fall");
			helper.assertValueEqual(1, blocks(helper, Blocks.BARREL, -3, 12), "barrels after the fall");
			leave(helper, player);
			helper.succeed();
		});
	}

	/** Lifted far away, where nobody is any more: the place must be loaded for the block to come home. */
	@GameTest(maxTicks = 60)
	public void theVoidGivesBlocksBackToSleepingPlaces(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos home = helper.absolutePos(TARGET).offset(3000, 20, 3000);
		helper.assertFalse(level.isLoaded(home), "nobody should be there");
		LiftedBlockEntity lifted = fullBarrel(helper, player, Items.PRISMARINE_CRYSTALS, 19, home);
		BlockPos chest = helper.absolutePos(TARGET);
		lifted.snapTo(chest.getX() + 0.5, level.getMinY() - 70, chest.getZ() + 0.5);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(lifted.isRemoved(), "the void should have been reached");
			helper.assertTrue(level.getBlockEntity(home) instanceof Container barrel && barrel.countItem(Items.PRISMARINE_CRYSTALS) == 19, "the barrel should be back home with its content");
			((Container) level.getBlockEntity(home)).clearContent();
			level.setBlock(home, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void aKilledBlockIsSetDown(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		LiftedBlockEntity lifted = fullBarrel(helper, player, Items.NAUTILUS_SHELL, 17, helper.absolutePos(TARGET));
		lifted.kill(helper.getLevel());
		helper.assertTrue(lifted.isRemoved(), "the command should have worked");
		helper.assertValueEqual(17, total(helper, Items.NAUTILUS_SHELL), "shells after the command");
		// Nothing may come out a second time.
		lifted.kill(helper.getLevel());
		lifted.settle(helper.getLevel());
		helper.assertValueEqual(17, total(helper, Items.NAUTILUS_SHELL), "shells after a second command");
		leave(helper, player);
		helper.succeed();
	}

	// ---- What must not be taken

	private static ItemEntity floating(GameTestHelper helper, ServerPlayer player, Item item, int delay) {
		var entity = new ItemEntity(helper.getLevel(), player.getX() + 3, player.getEyeY() - 0.1, player.getZ(), new ItemStack(item), 0, 0, 0);
		entity.setNoGravity(true);
		entity.setPickUpDelay(delay);
		helper.getLevel().addFreshEntity(entity);
		return entity;
	}

	/** Shops and maps show items that nobody can pick up: the glove must not free them. */
	@GameTest(maxTicks = 60)
	public void itemsOnDisplayStayThere(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ItemEntity shown = floating(helper, player, Items.DIAMOND, 32767);
		press(player);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) == null, "an item on display cannot be caught");
			helper.assertValueEqual(GravityGlove.Refusal.UNMOVABLE, GravityGlove.refuse(player, shown), "answer for an item on display");
			player.releaseUsingItem();
			shown.discard();
		});
		// Just dropped by someone: still a toy.
		helper.runAfterDelay(12, () -> {
			floating(helper, player, Items.EGG, 40);
			press(player);
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) instanceof ItemEntity, "a dropped item should be caught");
			GravityGlove.heldBy(player).discard();
			leave(helper, player);
			helper.succeed();
		});
	}

	/** Without any room, a block gives back what silk touch would: itself, but never what cannot be collected. */
	@GameTest
	public void brokenBlocksFollowTheRulesOfTheGame(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos center = helper.absolutePos(new BlockPos(4, 80, 4));
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		ServerPlayer player = player(helper);
		for (var state : List.of(Blocks.CAKE.defaultBlockState().setValue(net.minecraft.world.level.block.CakeBlock.BITES, 5), Blocks.SUSPICIOUS_SAND.defaultBlockState(), Blocks.GLASS.defaultBlockState(),
				Blocks.DIAMOND_ORE.defaultBlockState())) {
			LiftedBlockEntity lifted = LiftedBlockEntity.create(level, center, state, null, player);
			level.addFreshEntity(lifted);
			lifted.settle(level);
		}
		List<ItemEntity> fallen = level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(4));
		List<Item> items = fallen.stream().map(entity -> entity.getItem().getItem()).toList();
		fallen.forEach(Entity::discard);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		leave(helper, player);
		helper.assertFalse(items.contains(Items.CAKE), "an eaten cake is not a new one");
		helper.assertFalse(items.contains(Items.SUSPICIOUS_SAND), "suspicious sand cannot be collected");
		helper.assertTrue(items.contains(Items.GLASS) && items.contains(Items.DIAMOND_ORE), "whole blocks come back whole, not " + items);
		helper.succeed();
	}

	// ---- The heart of a multiblock

	/** A core carries everything its chamber holds. Lifted and put down, it must keep it all. */
	@GameTest(maxTicks = 160)
	public void aPlasmaCoreKeepsItsContent(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, ModBlocks.PLASMA_CORE);
		PlasmaChamberBlockEntity core = helper.getBlockEntity(TARGET, PlasmaChamberBlockEntity.class);
		core.energy().setAmount(77_000);
		core.setItem(2, new ItemStack(Items.RAW_COPPER, 21));
		core.setLever(3);
		core.tanks().getFirst().produce(net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant.of(fr.vyral.protostar.registry.ModFluids.HYDROGEN), 81_000);
		press(player);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(GravityGlove.heldBy(player) instanceof LiftedBlockEntity, "the core should be in the air");
			helper.assertBlockPresent(Blocks.AIR, TARGET);
			player.stopUsingItem();
		});
		helper.runAfterDelay(120, () -> {
			PlasmaChamberBlockEntity again = null;
			for (BlockPos pos : BlockPos.betweenClosed(-3, -2, -3, 11, 10, 11)) {
				if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof PlasmaChamberBlockEntity found) {
					again = found;
				}
			}
			helper.assertTrue(again != null, "the core should be a block again");
			helper.assertValueEqual(77_000L, again.energy().amount(), "energy");
			helper.assertValueEqual(21, again.countItem(Items.RAW_COPPER), "raw copper");
			helper.assertValueEqual(3, again.lever(), "lever");
			helper.assertValueEqual(81_000L, again.tanks().getFirst().amount, "hydrogen");
			leave(helper, player);
			helper.succeed();
		});
	}
}
