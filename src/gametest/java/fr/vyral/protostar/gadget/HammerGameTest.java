package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StellarBridge;
import fr.vyral.protostar.test.TestProtection;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The orbital hammer: what it breaks, and above all what it never touches. */
public class HammerGameTest {
	/** A hill of stone east of a golden star, out of its ring, and somebody with a hammer beside it. */
	private static final class Range {
		private final StellarBridge star;
		private final ServerLevel level;
		private final ServerPlayer player;
		private final ItemStack hammer = OrbitalHammerItem.charged();
		/** The block that is aimed at: the top of the hill. */
		private final BlockPos top;

		private Range(GameTestHelper helper, StarStage stage) {
			star = new StellarBridge(helper, stage);
			level = star.level();
			top = star.pos().offset(36, 0, 0);
			// The world of the tests is kept: what an explosion threw here in another run would look like a village.
			for (BlockPos pos : BlockPos.betweenClosed(top.offset(-14, -10, -14), top.offset(14, 14, 14))) {
				if (!level.getBlockState(pos).isAir()) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
			fill(Blocks.STONE.defaultBlockState());
			player = helper.makeMockServerPlayerInLevel();
			player.setGameMode(GameType.SURVIVAL);
			player.setNoGravity(true);
			player.snapTo(top.getX() + 0.5, top.getY() + 1, top.getZ() - 9.5);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, hammer);
		}

		private void fill(BlockState state) {
			for (BlockPos pos : BlockPos.betweenClosed(top.offset(-10, -6, -10), top.offset(10, 0, 10))) {
				level.setBlock(pos, state, Block.UPDATE_CLIENTS);
			}
		}

		private String call() {
			hammer.set(ModComponents.STAR_LINK, star.link());
			return OrbitalHammer.call(player, hammer, Vec3.atCenterOf(top).add(0, 0.5, 0));
		}

		private int missing() {
			int missing = 0;
			for (BlockPos pos : BlockPos.betweenClosed(top.offset(-10, -6, -10), top.offset(10, 0, 10))) {
				missing += level.getBlockState(pos).isAir() ? 1 : 0;
			}
			return missing;
		}

		private void close() {
			fill(Blocks.AIR.defaultBlockState());
			if (level.getServer().getPlayerList().getPlayer(player.getUUID()) != null) {
				level.getServer().getPlayerList().remove(player);
			}
			star.close();
		}
	}

	private static void calls(GameTestHelper helper, Range range) {
		String refusal = range.call();
		helper.assertTrue(refusal == null, "the light should come, and not say " + refusal);
	}

	@GameTest(maxTicks = 120)
	public void itDigsAHillAndSparesWhatBelongsToPeople(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.YELLOW_DWARF);
		// One column of the hole belongs to somebody else.
		BlockPos kept = range.top.offset(2, 0, 0);
		var zone = TestProtection.protect(kept.below(6), kept.above(3));
		Zombie zombie = EntityTypes.ZOMBIE.create(range.level, EntitySpawnReason.EVENT);
		zombie.setNoAi(true);
		zombie.snapTo(range.top.getX() + 1.5, range.top.getY() + 1, range.top.getZ() + 0.5);
		range.level.addFreshEntity(zombie);
		Wolf wolf = EntityTypes.WOLF.create(range.level, EntitySpawnReason.EVENT);
		wolf.setNoAi(true);
		wolf.tame(range.player);
		wolf.snapTo(range.top.getX() - 0.5, range.top.getY() + 1, range.top.getZ() + 0.5);
		range.level.addFreshEntity(wolf);
		Creeper creeper = EntityTypes.CREEPER.create(range.level, EntitySpawnReason.EVENT);
		creeper.setNoAi(true);
		creeper.snapTo(range.top.getX() + 7, range.top.getY() + 1, range.top.getZ() + 0.5);
		range.level.addFreshEntity(creeper);
		helper.runAfterDelay(5, () -> {
			calls(helper, range);
			helper.assertValueEqual(OrbitalHammerItem.CAPACITY - OrbitalHammer.USE, OrbitalHammerItem.getStored(range.hammer), "energy");
			helper.assertValueEqual("cooling", OrbitalHammer.call(range.player, range.hammer, Vec3.atCenterOf(range.top)), "a second call at once");
		});
		helper.runAfterDelay(5 + OrbitalHammer.FALL - 5, () -> helper.assertValueEqual(0, range.missing(), "blocks gone before the light falls"));
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(range.missing() > 25, "a hole should be there, missing " + range.missing());
			helper.assertTrue(range.level.getBlockState(kept).is(Blocks.STONE), "a protected column must stay");
			helper.assertFalse(zombie.isAlive(), "the zombie should be gone");
			helper.assertValueEqual(wolf.getMaxHealth(), wolf.getHealth(), "health of the wolf");
			helper.assertTrue(creeper.isAlive() && creeper.isPowered(), "the creeper beside should be charged");
			helper.assertTrue(range.star.anchor.star().stability() < 0.95, "the star should be tired");
			TestProtection.open(zone);
			wolf.discard();
			creeper.discard();
			range.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void itNeverDigsWhereSomebodyLives(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.BLUE_GIANT);
		BlockPos chest = range.top.offset(4, 1, 2);
		range.level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		ItemFrame frame = new ItemFrame(range.level, range.top.offset(-1, 1, 1), Direction.UP);
		frame.setItem(new ItemStack(Items.DIAMOND));
		range.level.addFreshEntity(frame);
		helper.runAfterDelay(5, () -> calls(helper, range));
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(0, range.missing(), "blocks gone");
			helper.assertTrue(range.level.getBlockState(chest).is(Blocks.CHEST), "the chest must stand");
			helper.assertTrue(frame.isAlive() && frame.getItem().is(Items.DIAMOND), "the frame must keep its diamond");
			frame.discard();
			range.level.removeBlock(chest, false);
			range.close();
			helper.succeed();
		});
	}

	/** Escape, another window or the other hand: the light only comes when the button really goes up. */
	@GameTest(maxTicks = 140)
	public void givingUpCallsNothing(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.YELLOW_DWARF);
		range.player.snapTo(range.top.getX() + 0.5, range.top.getY() + 4, range.top.getZ() - 6.5, 0, 45);
		range.player.setYHeadRot(0);
		helper.runAfterDelay(5, () -> {
			range.hammer.set(ModComponents.STAR_LINK, range.star.link());
			range.player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		});
		helper.runAfterDelay(40, range.player::cancelUsingItem);
		helper.runAfterDelay(45, () -> {
			helper.assertValueEqual(OrbitalHammerItem.CAPACITY, OrbitalHammerItem.getStored(range.hammer), "energy after giving up");
			helper.assertFalse(range.player.getCooldowns().isOnCooldown(range.hammer), "nothing was called");
			range.player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		});
		helper.runAfterDelay(80, range.player::releaseUsingItem);
		helper.runAfterDelay(83, () -> {
			helper.assertValueEqual(OrbitalHammerItem.CAPACITY - OrbitalHammer.USE, OrbitalHammerItem.getStored(range.hammer), "energy after letting go");
			range.close();
			helper.succeed();
		});
	}

	/** Thrown up by its own light, its owner lands in the hole and lives. Another fall is a fall like any other. */
	@GameTest(maxTicks = 120)
	public void whoeverJumpsWithItSurvives(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.BLUE_GIANT);
		range.player.snapTo(range.top.getX() + 0.5, range.top.getY() + 1, range.top.getZ() + 0.5);
		helper.runAfterDelay(5, () -> calls(helper, range));
		helper.runAfterDelay(5 + OrbitalHammer.FALL + 5, () -> {
			helper.assertTrue(range.player.getDeltaMovement().y > 0.5, "it should have thrown its owner up");
			range.player.setPos(range.top.getX() + 0.5, range.top.getY() - OrbitalHammer.Style.GIANT.depth(), range.top.getZ() + 0.5);
			range.player.causeFallDamage(28, 1, range.level.damageSources().fall());
			helper.assertValueEqual(20F, range.player.getHealth(), "health after the landing");
			range.player.resetCurrentImpulseContext();
			range.player.causeFallDamage(10, 1, range.level.damageSources().fall());
			helper.assertTrue(range.player.getHealth() < 20, "another fall must hurt");
			range.close();
			helper.succeed();
		});
	}

	/** What a star owes counts at once, even before it is felt. */
	@GameTest(maxTicks = 40)
	public void twoHammersDoNotCountTheSameCalmTwice(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.YELLOW_DWARF);
		ServerPlayer second = helper.makeMockServerPlayerInLevel();
		second.setGameMode(GameType.SURVIVAL);
		second.setNoGravity(true);
		second.snapTo(range.player.getX() + 1, range.player.getY(), range.player.getZ());
		ItemStack other = OrbitalHammerItem.charged();
		range.star.anchor.star().set(80, 9_000, 0.7);
		helper.runAfterDelay(10, () -> {
			calls(helper, range);
			other.set(ModComponents.STAR_LINK, range.star.link());
			helper.assertValueEqual("tired", OrbitalHammer.call(second, other, Vec3.atCenterOf(range.top).add(0, 0.5, 0)), "a second hammer in the same tick");
			range.level.getServer().getPlayerList().remove(second);
			range.close();
			helper.succeed();
		});
	}

	/** Walls and roads of cobblestone, polished stones, bricks: all of it was put there by somebody. */
	@GameTest(maxTicks = 120)
	public void itKnowsWhatIsBuilt(GameTestHelper helper) {
		java.util.List<String> forgotten = new java.util.ArrayList<>();
		for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
			var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
			if (id.getNamespace().equals("minecraft") && id.getPath().matches("(polished|chiseled|cut|stripped)_.*|.*(bricks|tiles|concrete|concrete_powder)|.*cobble.*|(smooth_stone|quartz_block|quartz_pillar|purpur_block|dirt_path|hay_block|lever|repeater)")) {
				if (!block.defaultBlockState().is(fr.vyral.protostar.registry.ModTags.BUILT) && !block.defaultBlockState().hasBlockEntity()) {
					forgotten.add(id.getPath());
				}
			}
		}
		helper.assertTrue(forgotten.isEmpty(), "somebody built with " + forgotten);
		Range range = new Range(helper, StarStage.YELLOW_DWARF);
		for (int z = -10; z <= 10; z++) {
			range.level.setBlock(range.top.offset(4, 0, z), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		helper.runAfterDelay(5, () -> calls(helper, range));
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(0, range.missing(), "blocks gone beside a road");
			range.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120)
	public void withoutItsOwnerItIsOnlyLight(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.PULSAR);
		helper.runAfterDelay(5, () -> {
			calls(helper, range);
			range.level.getServer().getPlayerList().remove(range.player);
		});
		helper.runAfterDelay(100, () -> {
			helper.assertValueEqual(0, range.missing(), "blocks gone");
			range.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 40)
	public void itRefusesARingAProtectedPlaceAndANervousStar(GameTestHelper helper) {
		Range range = new Range(helper, StarStage.YELLOW_DWARF);
		helper.runAfterDelay(5, () -> {
			range.hammer.set(ModComponents.STAR_LINK, range.star.link());
			helper.assertValueEqual("ring", OrbitalHammer.call(range.player, range.hammer, Vec3.atCenterOf(range.star.pos().offset(12, 0, 0))), "in the ring");
			helper.assertValueEqual("sky", OrbitalHammer.call(range.player, range.hammer, null), "in the sky");
			var zone = TestProtection.protect(range.top.offset(-1, -1, -1), range.top.offset(1, 1, 1));
			helper.assertValueEqual("protected", range.call(), "a protected place");
			TestProtection.open(zone);
			var core = TestProtection.protect(range.star.pos(), range.star.pos());
			helper.assertValueEqual("not_yours", range.call(), "the star of somebody else");
			TestProtection.open(core);
			range.star.anchor.star().set(80, 9_000, 0.55);
		});
		helper.runAfterDelay(25, () -> {
			helper.assertValueEqual("tired", range.call(), "a nervous star");
			helper.assertValueEqual(OrbitalHammerItem.CAPACITY, OrbitalHammerItem.getStored(range.hammer), "nothing was paid");
			range.close();
			helper.succeed();
		});
	}
}
