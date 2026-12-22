package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModTags;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** The plasma lance: what it melts, what it leaves alone, and the price of insisting. */
public class LanceGameTest {
	private static final BlockPos TARGET = new BlockPos(5, 2, 3);
	/** Blocks that must hold in spite of the lance, as in a claim, and how often the claim was asked. */
	private static final java.util.Set<BlockPos> GUARDED = java.util.concurrent.ConcurrentHashMap.newKeySet();
	private static final java.util.Map<BlockPos, Integer> REFUSALS = new java.util.concurrent.ConcurrentHashMap<>();

	static {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !GUARDED.contains(pos));
		PlayerBlockBreakEvents.CANCELED.register((level, player, pos, state, blockEntity) -> REFUSALS.merge(pos.immutable(), 1, Integer::sum));
	}

	/** A player in survival with a charged lance, looking east along the row of the target. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		for (int x = 0; x < 7; x++) {
			for (int z = 1; z < 6; z++) {
				helper.setBlock(x, 0, z, Blocks.BEDROCK);
			}
		}
		BlockPos feet = helper.absolutePos(new BlockPos(1, 1, 3));
		player.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, -90, 0);
		player.setYHeadRot(-90);
		player.setNoGravity(true);
		player.setItemInHand(InteractionHand.MAIN_HAND, PlasmaLanceItem.charged());
		// Nothing behind the target may answer in its place.
		helper.setBlock(7, 2, 3, Blocks.BEDROCK);
		return player;
	}

	private static void press(ServerPlayer player) {
		player.startUsingItem(InteractionHand.MAIN_HAND);
	}

	private static void leave(GameTestHelper helper, ServerPlayer player) {
		PlasmaLance.end(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
	}

	private static int onGround(GameTestHelper helper, Item item) {
		int sum = 0;
		for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(4, 2, 3))).inflate(6))) {
			sum += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
		}
		return sum;
	}

	@GameTest(maxTicks = 80)
	public void stoneVanishes(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.STONE);
		press(player);
		helper.runAfterDelay(5, () -> helper.assertBlockPresent(Blocks.STONE, TARGET));
		helper.runAfterDelay(20, () -> {
			helper.assertBlockPresent(Blocks.AIR, TARGET);
			player.stopUsingItem();
		});
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual(onGround(helper, Items.COBBLESTONE) + onGround(helper, Items.STONE), 0, "stones on the ground");
			long used = PlasmaLanceItem.CAPACITY - PlasmaLanceItem.getStored(player.getMainHandItem());
			helper.assertTrue(used >= 18 * PlasmaLance.USE && used <= 24 * PlasmaLance.USE, "energy used: " + used);
			helper.assertTrue(PlasmaLanceItem.state(player.getMainHandItem()).heat() > 0.05F, "the lance should be warm");
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void oreDropsOneIngotAndNoMore(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.IRON_ORE);
		press(player);
		helper.runAfterDelay(35, () -> {
			helper.assertBlockPresent(Blocks.AIR, TARGET);
			helper.assertValueEqual(onGround(helper, Items.IRON_INGOT), 1, "ingots");
			helper.assertValueEqual(onGround(helper, Items.RAW_IRON), 0, "raw iron");
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void leavesTheRestAlone(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Block[] safe = {Blocks.BARREL, Blocks.OAK_PLANKS, Blocks.STONE_BRICKS, ModBlocks.MACHINE_CASING, Blocks.BEDROCK};
		press(player);
		for (int index = 0; index < safe.length; index++) {
			int turn = index;
			helper.runAfterDelay(index * 18 + 1, () -> helper.setBlock(TARGET, safe[turn]));
			helper.runAfterDelay(index * 18 + 17, () -> helper.assertBlockPresent(safe[turn], TARGET));
		}
		helper.runAfterDelay(100, () -> {
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void otherModsCanForbidIt(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.STONE);
		GUARDED.add(helper.absolutePos(TARGET));
		press(player);
		helper.runAfterDelay(50, () -> {
			helper.assertBlockPresent(Blocks.STONE, TARGET);
			GUARDED.remove(helper.absolutePos(TARGET));
			player.stopUsingItem();
			player.setGameMode(GameType.ADVENTURE);
		});
		helper.runAfterDelay(52, () -> press(player));
		helper.runAfterDelay(75, () -> {
			helper.assertBlockPresent(Blocks.STONE, TARGET);
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void cooksWhatItKills(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Cow cow = helper.spawnWithNoFreeWill(EntityTypes.COW, new BlockPos(5, 1, 3));
		player.setXRot(10);
		press(player);
		helper.succeedWhen(() -> {
			helper.assertFalse(cow.isAlive(), "the cow should be dead");
			helper.assertTrue(onGround(helper, Items.COOKED_BEEF) > 0, "the meat should be cooked");
			helper.assertValueEqual(onGround(helper, Items.BEEF), 0, "raw beef");
			leave(helper, player);
		});
	}

	@GameTest(maxTicks = 80)
	public void sparesPetsAndLightsCreepers(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Wolf wolf = helper.spawnWithNoFreeWill(EntityTypes.WOLF, new BlockPos(5, 1, 3));
		wolf.tame(player);
		float health = wolf.getHealth();
		player.setXRot(12);
		press(player);
		helper.runAfterDelay(30, () -> {
			helper.assertValueEqual(wolf.getHealth(), health, "health of the wolf");
			wolf.discard();
			Creeper creeper = helper.spawnWithNoFreeWill(EntityTypes.CREEPER, new BlockPos(5, 1, 3));
			player.setXRot(0);
			helper.runAfterDelay(12, () -> {
				helper.assertTrue(creeper.isIgnited() || !creeper.isAlive(), "the creeper should be lit");
				creeper.discard();
				leave(helper, player);
				helper.succeed();
			});
		});
	}

	@GameTest(maxTicks = 45)
	public void smeltsWhatLiesOnTheGround(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.STONE_BRICKS);
		BlockPos spot = helper.absolutePos(new BlockPos(4, 2, 3));
		ItemEntity ore = new ItemEntity(helper.getLevel(), spot.getX() + 0.8, spot.getY() + 0.4, spot.getZ() + 0.5, new ItemStack(Items.RAW_COPPER, 10), 0, 0, 0);
		ore.setNoGravity(true);
		ore.setPickUpDelay(2_000);
		helper.getLevel().addFreshEntity(ore);
		// A display, right beside it.
		ItemEntity shown = new ItemEntity(helper.getLevel(), spot.getX() + 0.8, spot.getY() + 0.4, spot.getZ() + 0.5, new ItemStack(Items.RAW_GOLD, 3), 0, 0, 0);
		shown.setNoGravity(true);
		shown.setNeverPickUp();
		helper.getLevel().addFreshEntity(shown);
		press(player);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(onGround(helper, Items.RAW_COPPER) + onGround(helper, Items.COPPER_INGOT) + player.getInventory().countItem(Items.RAW_COPPER)
					+ player.getInventory().countItem(Items.COPPER_INGOT), 10, "copper, at every moment");
			helper.assertValueEqual(shown.getItem().getCount(), 3, "gold on show");
			helper.assertTrue(shown.getItem().is(Items.RAW_GOLD), "what is on show must stay raw");
			helper.assertTrue(onGround(helper, Items.COPPER_INGOT) + player.getInventory().countItem(Items.COPPER_INGOT) == 10, "the whole pile should be cooked: what is still raw must not hop out of the beam");
			leave(helper, player);
		});
	}

	@GameTest(maxTicks = 300)
	public void locksWhenItOverheats(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		// Nobody is behind this player: their pockets do not live by themselves.
		helper.onEachTick(() -> {
			player.tickCount++;
			player.getInventory().tick();
		});
		press(player);
		helper.runAfterDelay(135, () -> helper.assertTrue(PlasmaLance.heat(player) > 0.9F, "heat " + PlasmaLance.heat(player)));
		helper.runAfterDelay(145, () -> {
			helper.assertTrue(PlasmaLanceItem.state(player.getMainHandItem()).locked(), "the lance should be locked");
			helper.assertFalse(player.isUsingItem(), "the hand should have let go");
			player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
			helper.assertFalse(player.isUsingItem(), "a locked lance does not fire");
		});
		helper.runAfterDelay(225, () -> {
			helper.assertFalse(PlasmaLanceItem.state(player.getMainHandItem()).locked(), "the lance should be ready again, " + PlasmaLanceItem.state(player.getMainHandItem()));
			player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
			helper.assertTrue(player.isUsingItem(), "it should fire again");
			leave(helper, player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void stopsWithoutEnergyOrWithoutHand(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.getMainHandItem().set(team.reborn.energy.api.EnergyStorage.ENERGY_COMPONENT, PlasmaLance.USE * 5L);
		press(player);
		ItemStack lance = player.getMainHandItem();
		helper.runAfterDelay(15, () -> {
			helper.assertFalse(player.isUsingItem(), "no more energy");
			helper.assertValueEqual(PlasmaLanceItem.getStored(lance), 0L, "energy left");
			player.setItemInHand(InteractionHand.MAIN_HAND, PlasmaLanceItem.charged());
			press(player);
		});
		helper.runAfterDelay(25, () -> {
			ItemStack second = player.getMainHandItem();
			helper.assertTrue(PlasmaLance.heat(player) > 0, "it should fire");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			helper.runAfterDelay(3, () -> {
				helper.assertValueEqual(PlasmaLance.heat(player), 0F, "heat once the hand is empty");
				helper.assertTrue(PlasmaLanceItem.getStored(second) < PlasmaLanceItem.CAPACITY, "the last ticks must be paid");
				helper.assertTrue(second.has(ModComponents.LANCE), "the heat stays with the lance");
				helper.assertTrue(new ItemStack(ModItems.PLASMA_LANCE).get(ModComponents.LANCE) == null, "a new lance is cold");
				leave(helper, player);
				helper.succeed();
			});
		});
	}

	/** Tapping the button very fast must not cook faster than holding it. */
	@GameTest(maxTicks = 60)
	public void tappingIsNoFasterThanHolding(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.STONE_BRICKS);
		BlockPos spot = helper.absolutePos(new BlockPos(4, 2, 3));
		ItemEntity ore = new ItemEntity(helper.getLevel(), spot.getX() + 0.8, spot.getY() + 0.4, spot.getZ() + 0.5, new ItemStack(Items.RAW_IRON, 64), 0, 0, 0);
		ore.setNoGravity(true);
		ore.setPickUpDelay(2_000);
		helper.getLevel().addFreshEntity(ore);
		for (int tick = 0; tick < 20; tick++) {
			helper.runAfterDelay(tick + 1, tick % 2 == 0 ? () -> press(player) : player::stopUsingItem);
		}
		helper.runAfterDelay(25, () -> {
			int cooked = onGround(helper, Items.IRON_INGOT) + player.getInventory().countItem(Items.IRON_INGOT);
			helper.assertTrue(cooked > 0 && cooked <= 12, "ingots cooked by tapping for a second: " + cooked);
			leave(helper, player);
			helper.succeed();
		});
	}

	/** Water does not stay in the Nether, wherever it comes from. */
	@GameTest(maxTicks = 100)
	public void iceMeltsLikeInTheGame(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.assertFalse(Blocks.PACKED_ICE.defaultBlockState().is(ModTags.LANCE_MELTS) || Blocks.BLUE_ICE.defaultBlockState().is(ModTags.LANCE_MELTS), "packed and blue ice would vanish for nothing");
		BlockPos here = helper.absolutePos(TARGET);
		helper.setBlock(TARGET, Blocks.ICE);
		PlasmaLance.melt(helper.getLevel(), player, here, Blocks.ICE.defaultBlockState(), false);
		helper.assertBlockPresent(Blocks.WATER, TARGET);
		helper.setBlock(TARGET, Blocks.AIR);
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		helper.assertTrue(nether != null, "the tests need a Nether");
		// Asked, not done: a piece of the Nether would take seconds to come into being.
		helper.assertTrue(PlasmaLance.meltedIce(nether, new BlockPos(8, 100, 8)).isAir(), "ice in the Nether should leave nothing");
		leave(helper, player);
		helper.succeed();
	}

	/** What a claim protects must not explode either. */
	@GameTest(maxTicks = 60)
	public void protectedExplosivesStayQuiet(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		helper.setBlock(TARGET, Blocks.TNT);
		GUARDED.add(helper.absolutePos(TARGET));
		press(player);
		helper.runAfterDelay(20, () -> {
			helper.assertBlockPresent(Blocks.TNT, TARGET);
			helper.assertValueEqual(1, REFUSALS.getOrDefault(helper.absolutePos(TARGET), 0), "times the claim was asked for one press");
			GUARDED.remove(helper.absolutePos(TARGET));
			leave(helper, player);
			helper.setBlock(TARGET, Blocks.AIR);
			helper.succeed();
		});
	}
}
