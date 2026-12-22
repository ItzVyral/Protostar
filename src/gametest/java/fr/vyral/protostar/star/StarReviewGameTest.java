package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.machine.UpgradeType;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.TestProtection;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What a player could lose to a star by mistake, by dying, or by the hand of somebody else. */
public class StarReviewGameTest {
	private static void check(GameTestHelper helper, boolean right, String what) {
		helper.assertTrue(right, what);
	}

	/** A click made too fast must not cost a module, nor a sword. */
	@GameTest(maxTicks = 40)
	public void aQuickClickOnlyGivesRealFood(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		arena.level().setBlock(arena.anchor(), ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_ALL);
		StarAnchorBlockEntity core = arena.core();
		ServerPlayer player = arena.witness(helper);
		ItemStack named = new ItemStack(Items.DIAMOND);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Souvenir"));
		List<ItemStack> kept = List.of(new ItemStack(Items.WOODEN_SWORD), new ItemStack(Items.DIAMOND_SWORD), named, new ItemStack(Items.DIRT), new ItemStack(ModItems.JETPACK));
		for (int slot = 0; slot < kept.size(); slot++) {
			player.getInventory().setItem(slot, kept.get(slot).copy());
		}
		player.getInventory().setItem(5, new ItemStack(ModItems.MODULES.get(UpgradeType.EFFICIENCY)));
		player.getInventory().setItem(6, new ItemStack(Items.COAL, 5));
		player.getInventory().setItem(7, new ItemStack(Items.OAK_PLANKS, 3));
		MachineMenu menu = new MachineMenu(1, player.getInventory(), core);
		int hotbar = menu.slots.size() - 9;
		for (int slot = 0; slot < 8; slot++) {
			menu.quickMoveStack(player, hotbar + slot);
		}
		check(helper, core.modules().countItem(ModItems.MODULES.get(UpgradeType.EFFICIENCY)) == 1, "the module should go to its own place");
		check(helper, core.countItem(Items.COAL) == 5 && core.countItem(Items.OAK_PLANKS) == 3, "coal and planks should go to the star");
		for (ItemStack stack : kept) {
			check(helper, core.countItem(stack.getItem()) == 0, stack + " should not go by itself");
			check(helper, player.getInventory().countItem(stack.getItem()) >= 1, stack + " should stay with its owner");
		}
		arena.leave(player);
		arena.close();
		helper.succeed();
	}

	/** The flames that follow count too: whatever the health, the star alone never kills. */
	@GameTest
	public void theStarNeverTakesTheLastHeart(GameTestHelper helper) {
		for (float health = 0.5F; health <= 40; health += 0.5F) {
			for (int fire : new int[] {0, 1, 20, 60, 100, 160, 300}) {
				float left = health;
				int burning = fire;
				// It stays near the star for a while, then burns to the end.
				for (int tick = 0; tick < 700; tick++) {
					if (tick < 200) {
						StarEater.Burn burn = StarEater.burn(left, burning);
						burning = Math.max(burning, burn.fireSeconds() * 20);
						left -= tick % 10 == 0 ? burn.damage() : 0;
					}
					if (burning > 0 && burning-- % 20 == 0) {
						left--;
					}
				}
				float without = health - (float) Math.ceil(fire / 20.0);
				check(helper, left >= Math.min(1, without) - 1.0E-4F, "with " + health + " health and " + fire + " ticks of fire, " + left + " would be left");
			}
		}
		check(helper, StarEater.burn(20, 0).damage() == 8 && StarEater.burn(20, 0).fireSeconds() == 5, "in good health, it still hurts");
		helper.succeed();
	}

	@GameTest(maxTicks = 120)
	public void whatADeadPlayerDropsIsNotEaten(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.ground();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(level);
		star.set(20, 4_000, 0.9);
		ServerPlayer player = arena.witness(helper);
		Vec3 middle = StarView.centre(arena.anchor());
		player.getInventory().setItem(0, new ItemStack(Items.NETHERITE_INGOT, 7));
		player.getInventory().setItem(1, new ItemStack(Items.ELYTRA));
		player.snapTo(middle.x, middle.y + StarBalance.radius(20) + 4, middle.z);
		Vec3 grave = player.position();
		// The same place, but thrown by somebody alive: this one is a meal.
		ItemEntity meal = new ItemEntity(level, grave.x, grave.y, grave.z, new ItemStack(Items.EMERALD, 3));
		// The game must have woken the place up first: until then it does not find what falls there.
		helper.runAfterDelay(10, () -> {
			player.snapTo(grave);
			player.die(level.damageSources().genericKill());
			// The star chart, given to every new player, falls with them.
			int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(grave, grave).inflate(4)).size();
			check(helper, dropped >= 2, "the inventory should have been dropped: " + dropped);
		});
		helper.runAfterDelay(12, () -> level.addFreshEntity(meal));
		helper.runAfterDelay(90, () -> {
			List<ItemEntity> left = level.getEntitiesOfClass(ItemEntity.class, new AABB(middle, middle).inflate(40, 45, 40));
			int ingots = left.stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.NETHERITE_INGOT)).mapToInt(ItemStack::getCount).sum();
			check(helper, ingots == 7 && left.stream().anyMatch(item -> item.getItem().is(Items.ELYTRA)), "everything should have survived: " + left.stream().map(ItemEntity::getItem).toList());
			check(helper, meal.isRemoved(), "what somebody throws from there is eaten");
			left.forEach(Entity::discard);
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 80)
	public void whatBelongsToAPlayerComesBack(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		core.bear(level).set(20, 4_000, 0.9);
		Vec3 middle = StarView.centre(arena.anchor());
		ItemStack jetpack = new ItemStack(ModItems.JETPACK);
		jetpack.set(ModComponents.JETPACK, JetpackState.EMPTY.withFuel(1_000));
		check(helper, StarEater.holdsSomething(jetpack) && !StarEater.holdsSomething(new ItemStack(ModItems.JETPACK)), "a jetpack with fuel holds something, an empty one does not");
		check(helper, StarEater.holdsSomething(new ItemStack(Items.FILLED_MAP)) && StarEater.holdsSomething(new ItemStack(Items.WRITTEN_BOOK)), "maps and books are unique");
		check(helper, !StarEater.holdsSomething(new ItemStack(Items.SHULKER_SHELL)) && !StarEater.holdsSomething(new ItemStack(Items.COMPASS)), "shells and plain compasses are food");
		List<Entity> kept = new ArrayList<>();
		ItemEntity pack = new ItemEntity(level, middle.x + 5, middle.y, middle.z, jetpack);
		kept.add(pack);
		var horse = EntityTypes.HORSE.create(level, EntitySpawnReason.COMMAND);
		horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		horse.snapTo(middle.x, middle.y, middle.z + 5);
		kept.add(horse);
		var donkey = EntityTypes.DONKEY.create(level, EntitySpawnReason.COMMAND);
		donkey.setChest(true);
		donkey.snapTo(middle.x, middle.y, middle.z - 5);
		kept.add(donkey);
		var ghast = EntityTypes.HAPPY_GHAST.create(level, EntitySpawnReason.COMMAND);
		ghast.snapTo(middle.x - 7, middle.y - 2, middle.z);
		kept.add(ghast);
		kept.forEach(level::addFreshEntity);
		var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
		cow.snapTo(middle.x + 4, middle.y, middle.z + 3);
		level.addFreshEntity(cow);
		helper.runAfterDelay(50, () -> {
			for (Entity entity : kept) {
				check(helper, entity.isAlive(), entity.getName().getString() + " should come back");
			}
			check(helper, cow.isRemoved(), "a cow that belongs to nobody is a meal");
			kept.forEach(Entity::discard);
			arena.close();
			helper.succeed();
		});
	}

	@GameTest
	public void noBossTakesTheAnchorAway(GameTestHelper helper) {
		check(helper, ModBlocks.STAR_ANCHOR.defaultBlockState().is(BlockTags.WITHER_IMMUNE), "a wither must not break an anchor");
		check(helper, ModBlocks.STAR_ANCHOR.defaultBlockState().is(BlockTags.DRAGON_IMMUNE), "nor the dragon");
		helper.succeed();
	}

	/** Without a witness, the alarm waits: it gives nothing, and says nothing to the others either. */
	@GameTest(maxTicks = 120)
	public void aWaitingAlarmGivesNothingAndSaysNothing(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		StarState star = core.bear(level);
		star.set(50, 7_000, 0);
		core.setSqueeze(4);
		StarView[] seen = new StarView[1];
		helper.runAfterDelay(15, () -> {
			check(helper, star.phase() == StarPhase.ALARM && core.status() == MachineStatus.STAR_ALARM, "the alarm should ring: " + star.phase());
			check(helper, core.lightFor(level, arena.anchor().above(2), 20) == 0, "and the lenses get nothing");
			seen[0] = StarIndex.of(level).at(arena.anchor());
			check(helper, seen[0].asleep(), "the others see it waiting");
		});
		helper.runAfterDelay(60, () -> {
			StarView now = StarIndex.of(level).at(arena.anchor());
			check(helper, now.since() == seen[0].since(), "nothing new should be sent while it waits: " + seen[0].since() + ", " + now.since());
			ServerPlayer player = arena.witness(helper);
			helper.runAfterDelay(10, () -> {
				StarView awake = StarIndex.of(level).at(arena.anchor());
				check(helper, !awake.asleep() && star.age() > 0 && star.age() < 20, "with a witness, the whole countdown starts: " + star.age());
				check(helper, core.lightFor(level, arena.anchor().above(2), 20) > 0, "and the light comes back");
				arena.leave(player);
				arena.close();
				helper.succeed();
			});
		});
	}

	/** Even with real craters, what the players put there stays. */
	@GameTest(maxTicks = 120)
	public void realDamageSparesFramesCartsAndPets(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.ring().fillUp();
		// A floor that holds: nobody should fall out of the test.
		for (BlockPos pos : BlockPos.betweenClosed(arena.anchor().offset(-23, -1, -23), arena.anchor().offset(23, -1, 23))) {
			level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		ServerPlayer owner = arena.witness(helper);
		owner.snapTo(arena.anchor().getX() + 60, arena.anchor().getY(), arena.anchor().getZ());
		level.setBlock(arena.anchor().offset(5, 0, 2), ModBlocks.STAR_ANCHOR.defaultBlockState(), Block.UPDATE_ALL);
		ItemFrame frame = new ItemFrame(level, arena.anchor().offset(4, 0, 2), Direction.WEST);
		frame.setItem(new ItemStack(Items.DIAMOND));
		MinecartChest cart = EntityTypes.CHEST_MINECART.create(level, EntitySpawnReason.COMMAND);
		cart.snapTo(arena.anchor().getX() - 3.5, arena.anchor().getY(), arena.anchor().getZ() + 0.5);
		cart.setItem(3, new ItemStack(Items.DIAMOND, 7));
		ItemEntity dropped = new ItemEntity(level, arena.anchor().getX() + 0.5, arena.anchor().getY(), arena.anchor().getZ() - 3.5, new ItemStack(Items.EMERALD, 5));
		var wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.COMMAND);
		wolf.snapTo(arena.anchor().getX() + 0.5, arena.anchor().getY(), arena.anchor().getZ() + 4.5);
		wolf.tame(owner);
		List<Entity> kept = List.of(frame, cart, dropped, wolf);
		kept.forEach(level::addFreshEntity);
		float health = wolf.getHealth();
		StarArena.set("starTerrainDamage", true);
		StarAccident.burst(level, arena.anchor());
		StarArena.set("starTerrainDamage", false);
		helper.runAfterDelay(80, () -> {
			for (Entity entity : kept) {
				check(helper, entity.isAlive(), entity.getName().getString() + " should still be there");
			}
			check(helper, frame.getItem().is(Items.DIAMOND) && cart.countItem(Items.DIAMOND) == 7, "with all they hold");
			kept.forEach(Entity::discard);
			level.setBlock(arena.anchor().offset(5, 0, 2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			arena.leave(owner);
			arena.close();
			helper.succeed();
		});
	}

	/** A pylon may stand outside of a protected place, and its anchor inside. */
	@GameTest(maxTicks = 40)
	public void aPylonIsNoBackDoor(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		StarAnchorBlockEntity core = arena.ring();
		ServerPlayer player = arena.witness(helper);
		BlockPos foot = arena.anchor().offset(Pylons.FEET.getFirst());
		helper.runAfterDelay(4, () -> {
			player.snapTo(foot.getX() + 0.5, foot.getY(), foot.getZ() - 1.5);
			var hit = new BlockHitResult(Vec3.atCenterOf(foot), Direction.NORTH, foot, false);
			var zone = TestProtection.protect(arena.anchor(), arena.anchor());
			player.gameMode.useItemOn(player, arena.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
			check(helper, player.containerMenu == player.inventoryMenu, "the anchor of somebody else should not open");
			var faces = core.faces();
			ItemStack wrench = new ItemStack(ModItems.TUNING_WRENCH);
			player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
			player.gameMode.useItemOn(player, arena.level(), wrench, InteractionHand.MAIN_HAND, hit);
			check(helper, core.faces().equals(faces), "nor be tuned");
			TestProtection.open(zone);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.gameMode.useItemOn(player, arena.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
			check(helper, player.containerMenu instanceof MachineMenu, "with the right to touch it, it opens");
			player.closeContainer();
			arena.leave(player);
			arena.close();
			helper.succeed();
		});
	}

	/** A heap of items at rest beside a star must cost next to nothing. */
	@GameTest(maxTicks = 60)
	public void itemsAtRestAreCheap(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		core.bear(level).set(50, 7_600, 0.9);
		BlockPos shelf = arena.anchor().above(StarView.HEIGHT - 8);
		List<ItemEntity> items = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(shelf.offset(-4, 0, -4), shelf.offset(4, 0, 4))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		}
		for (int index = 0; index < 200; index++) {
			ItemStack stack = new ItemStack(Items.PAPER);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal("Page " + index));
			ItemEntity item = new ItemEntity(level, shelf.getX() - 3 + index % 14 * 0.5, shelf.getY() + 1, shelf.getZ() - 3 + index / 14 * 0.45, stack, 0, 0, 0);
			item.setOnGround(true);
			level.addFreshEntity(item);
			items.add(item);
		}
		helper.runAfterDelay(5, () -> {
			int resting = (int) items.stream().filter(item -> item.isAlive() && item.onGround()).count();
			double best = Double.MAX_VALUE;
			for (int round = 0; round < 5; round++) {
				long start = System.nanoTime();
				for (int tick = 0; tick < 100; tick++) {
					StarEater.tick(level, core, StarPhase.BURNING);
				}
				best = Math.min(best, (System.nanoTime() - start) / 1.0E6 / 100);
			}
			Protostar.LOGGER.info("{} items at rest beside a star: {} ms per tick", resting, String.format("%.4f", best));
			items.forEach(Entity::discard);
			arena.close();
			check(helper, resting > 150, "the items should have stayed: " + resting);
			check(helper, best < 0.15, "200 items at rest should cost less than 0.15 ms per tick: " + best);
			helper.succeed();
		});
	}
}
