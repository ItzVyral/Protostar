package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.RollerMillBlockEntity;
import fr.vyral.protostar.rail.Parcel;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailBlockEntity;
import fr.vyral.protostar.rail.RailSide;
import fr.vyral.protostar.rail.SorterBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** Items on the rails are really there: whatever is broken, full, saved or rebuilt, their number never changes. */
public class RailGameTest {
	private static final int SIZE = 8;

	private static void rails(GameTestHelper helper, int... places) {
		for (int index = 0; index < places.length; index += 3) {
			helper.setBlock(places[index], places[index + 1], places[index + 2], ModBlocks.MAGNETIC_RAIL);
		}
	}

	private static Container chest(GameTestHelper helper, int x, int y, int z) {
		helper.setBlock(x, y, z, Blocks.BARREL);
		return container(helper, x, y, z);
	}

	private static Container container(GameTestHelper helper, int x, int y, int z) {
		return (Container) helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(x, y, z)));
	}

	private static RailBlockEntity rail(GameTestHelper helper, int x, int y, int z) {
		return helper.getBlockEntity(new BlockPos(x, y, z), RailBlockEntity.class);
	}

	private static void takeFrom(GameTestHelper helper, int x, int y, int z, Direction side) {
		RailSide now = RailBlock.tune(helper.getLevel(), helper.absolutePos(new BlockPos(x, y, z)), side);
		helper.assertValueEqual(RailSide.TAKE, now, "side after one turn of the wrench");
	}

	/** Everything of one kind in the test area: in the containers, on the rails, and on the ground. */
	private static int total(GameTestHelper helper, Item item) {
		int sum = 0;
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, SIZE, SIZE, SIZE)) {
			BlockEntity blockEntity = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
			if (blockEntity instanceof Container container) {
				sum += container.countItem(item);
			} else if (blockEntity instanceof RailBlockEntity rail) {
				sum += onRail(rail, item);
			}
		}
		for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(4, 4, 4))).inflate(12))) {
			sum += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
		}
		return sum;
	}

	private static int onRail(RailBlockEntity rail, Item item) {
		return rail.parcels().stream().map(Parcel::stack).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static int onRails(GameTestHelper helper, Item item) {
		int sum = 0;
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, SIZE, SIZE, SIZE)) {
			if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof RailBlockEntity rail) {
				sum += onRail(rail, item);
			}
		}
		return sum;
	}

	// ---- Travelling

	/** Along the ground, up a wall, around two corners and down again. */
	@GameTest(maxTicks = 400)
	public void parcelsClimbAndTurn(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 2, 2, 0, 2, 3, 0, 2, 3, 1, 2, 3, 2, 3, 3, 2, 3, 2, 2);
		Container to = chest(helper, 3, 1, 2);
		from.setItem(0, new ItemStack(Items.RAW_IRON, 50));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		boolean[] seen = new boolean[1];
		helper.onEachTick(() -> {
			helper.assertValueEqual(50, total(helper, Items.RAW_IRON), "raw iron, at every moment");
			seen[0] |= onRail(rail(helper, 2, 3, 1), Items.RAW_IRON) > 0;
		});
		helper.succeedWhen(() -> {
			helper.assertValueEqual(50, to.countItem(Items.RAW_IRON), "raw iron delivered");
			helper.assertTrue(seen[0], "the parcels should be seen on the way");
		});
	}

	@GameTest(maxTicks = 300)
	public void nothingLeavesForAFullChest(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0, 4, 1, 0);
		Container to = chest(helper, 5, 1, 0);
		for (int slot = 0; slot < to.getContainerSize(); slot++) {
			to.setItem(slot, new ItemStack(Items.DIRT, 64));
		}
		// Room for ten, and not one more.
		to.setItem(3, new ItemStack(Items.RAW_GOLD, 54));
		from.setItem(0, new ItemStack(Items.RAW_GOLD, 64));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(118, total(helper, Items.RAW_GOLD), "raw gold, at every moment"));
		helper.runAfterDelay(200, () -> {
			helper.assertValueEqual(64, to.countItem(Items.RAW_GOLD), "raw gold delivered");
			helper.assertValueEqual(0, onRails(helper, Items.RAW_GOLD), "raw gold left on the rails");
			helper.assertValueEqual(54, from.countItem(Items.RAW_GOLD), "raw gold that stayed home");
			helper.succeed();
		});
	}

	/** The chest is filled by hand while a parcel is on its way: the parcel waits, then goes on. */
	@GameTest(maxTicks = 400)
	public void aParcelWaitsForRoom(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0, 4, 1, 0, 5, 1, 0);
		Container to = chest(helper, 6, 1, 0);
		from.setItem(0, new ItemStack(Items.RAW_GOLD, 8));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(8, total(helper, Items.RAW_GOLD), "raw gold, at every moment"));
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual(8, onRails(helper, Items.RAW_GOLD), "raw gold on its way");
			for (int slot = 0; slot < to.getContainerSize(); slot++) {
				to.setItem(slot, new ItemStack(Items.DIRT, 64));
			}
		});
		helper.runAfterDelay(120, () -> {
			helper.assertValueEqual(8, onRails(helper, Items.RAW_GOLD), "raw gold waiting on the rails");
			helper.assertValueEqual(0, from.countItem(Items.RAW_GOLD), "raw gold back at the start");
			to.setItem(7, ItemStack.EMPTY);
		});
		helper.runAfterDelay(121, () -> helper.succeedWhen(() -> helper.assertValueEqual(8, to.countItem(Items.RAW_GOLD), "raw gold delivered in the end")));
	}

	@GameTest(maxTicks = 100)
	public void aBrokenRailDropsItsParcels(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0, 4, 1, 0, 5, 1, 0);
		chest(helper, 6, 1, 0);
		from.setItem(0, new ItemStack(Items.RAW_COPPER, 64));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.onEachTick(() -> {
			if (helper.getTick() < 40) {
				helper.assertValueEqual(64, total(helper, Items.RAW_COPPER), "raw copper, at every moment");
			}
		});
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(onRails(helper, Items.RAW_COPPER) > 0, "the rails should be busy");
			for (int x = 1; x <= 5; x++) {
				helper.getLevel().destroyBlock(helper.absolutePos(new BlockPos(x, 1, 0)), true);
			}
			helper.assertValueEqual(64, total(helper, Items.RAW_COPPER), "raw copper once everything is broken");
		});
		helper.runAfterDelay(40, helper::succeed);
	}

	/** What a chunk does when it leaves and comes back: each rail is written down, forgotten, and read again. */
	@GameTest(maxTicks = 300)
	public void parcelsSurviveSavingAndLoading(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0, 4, 1, 0, 5, 1, 0);
		Container to = chest(helper, 6, 1, 0);
		from.setItem(0, new ItemStack(Items.RAW_IRON, 40));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(40, total(helper, Items.RAW_IRON), "raw iron, at every moment"));
		helper.runAfterDelay(25, () -> {
			var level = helper.getLevel();
			int before = onRails(helper, Items.RAW_IRON);
			helper.assertTrue(before > 0, "the rails should be busy");
			for (int x = 1; x <= 5; x++) {
				BlockPos pos = helper.absolutePos(new BlockPos(x, 1, 0));
				CompoundTag saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
				level.removeBlockEntity(pos);
				level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
			}
			helper.assertValueEqual(before, onRails(helper, Items.RAW_IRON), "raw iron on the rails after loading");
		});
		helper.runAfterDelay(26, () -> helper.succeedWhen(() -> helper.assertValueEqual(40, to.countItem(Items.RAW_IRON), "raw iron delivered")));
	}

	/** The world is loaded without the rails knowing yet where they lead. */
	@GameTest(maxTicks = 200)
	public void aLonelyParcelNeverVanishes(GameTestHelper helper) {
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0);
		var level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 0));
		RailBlockEntity rail = rail(helper, 2, 1, 0);
		Container from = chest(helper, 0, 1, 0);
		Container to = chest(helper, 4, 1, 0);
		from.setItem(0, new ItemStack(Items.RAW_IRON, 8));
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(8, total(helper, Items.RAW_IRON), "raw iron, at every moment"));
		helper.runAfterDelay(9, () -> {
			helper.assertValueEqual(8, onRail(rail, Items.RAW_IRON), "raw iron on the middle rail");
			// Nowhere to go, and nowhere to come back to.
			helper.setBlock(3, 1, 0, Blocks.AIR);
			helper.setBlock(1, 1, 0, Blocks.AIR);
		});
		helper.runAfterDelay(100, () -> {
			helper.assertValueEqual(8, onRail((RailBlockEntity) level.getBlockEntity(pos), Items.RAW_IRON), "raw iron waiting on the middle rail");
			rails(helper, 3, 1, 0);
		});
		helper.runAfterDelay(101, () -> helper.succeedWhen(() -> helper.assertValueEqual(8, to.countItem(Items.RAW_IRON), "raw iron delivered by the new way")));
	}

	// ---- Junctions and settings

	@GameTest(maxTicks = 400)
	public void aJunctionSharesBetweenChests(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 3);
		rails(helper, 1, 1, 3, 2, 1, 3, 3, 1, 3, 3, 1, 2, 3, 1, 4, 4, 1, 3, 3, 2, 3);
		Container[] targets = {chest(helper, 3, 1, 1), chest(helper, 3, 1, 5), chest(helper, 5, 1, 3), chest(helper, 3, 3, 3)};
		from.setItem(0, new ItemStack(Items.RAW_IRON, 64));
		takeFrom(helper, 1, 1, 3, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(64, total(helper, Items.RAW_IRON), "raw iron, at every moment"));
		helper.succeedWhen(() -> {
			for (Container target : targets) {
				helper.assertValueEqual(16, target.countItem(Items.RAW_IRON), "raw iron in each chest");
			}
		});
	}

	@GameTest(maxTicks = 200)
	public void aClosedSideSeparatesTwoLines(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0);
		Container to = chest(helper, 4, 1, 0);
		from.setItem(0, new ItemStack(Items.RAW_IRON, 16));
		BlockPos middle = helper.absolutePos(new BlockPos(2, 1, 0));
		helper.assertValueEqual(RailSide.NONE, RailBlock.tune(helper.getLevel(), middle, Direction.EAST), "link after the wrench");
		helper.assertValueEqual(RailSide.NONE, rail(helper, 3, 1, 0).side(Direction.WEST), "the other end of the link");
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		helper.runAfterDelay(60, () -> {
			helper.assertValueEqual(16, from.countItem(Items.RAW_IRON), "raw iron that cannot leave");
			helper.assertValueEqual(RailSide.LINK, RailBlock.tune(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 0)), Direction.WEST), "link opened from the other end");
		});
		helper.runAfterDelay(61, () -> helper.succeedWhen(() -> helper.assertValueEqual(16, to.countItem(Items.RAW_IRON), "raw iron delivered")));
	}

	@GameTest(maxTicks = 200)
	public void aBigChestNeverSendsToItself(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
		helper.setBlock(2, 1, 1, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
		rails(helper, 1, 1, 2, 2, 1, 2);
		container(helper, 1, 1, 1).setItem(0, new ItemStack(Items.RAW_IRON, 32));
		takeFrom(helper, 1, 1, 2, Direction.NORTH);
		helper.onEachTick(() -> helper.assertValueEqual(0, onRails(helper, Items.RAW_IRON), "raw iron going round in circles"));
		helper.runAfterDelay(80, helper::succeed);
	}

	@GameTest(maxTicks = 300)
	public void hoppersPushIntoRails(GameTestHelper helper) {
		helper.setBlock(1, 2, 1, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		rails(helper, 1, 1, 1, 2, 1, 1, 3, 1, 1);
		Container to = chest(helper, 4, 1, 1);
		container(helper, 1, 2, 1).setItem(0, new ItemStack(Items.RAW_IRON, 20));
		helper.onEachTick(() -> helper.assertValueEqual(20, total(helper, Items.RAW_IRON), "raw iron, at every moment"));
		helper.succeedWhen(() -> helper.assertValueEqual(20, to.countItem(Items.RAW_IRON), "raw iron delivered"));
	}

	// ---- Machines and sorters

	/** Ore goes in through an open side, and the dust leaves through the output side: a whole line without a single hopper. */
	@GameTest(maxTicks = 900)
	public void aMillWorksInALine(GameTestHelper helper) {
		Container ores = chest(helper, 0, 1, 1);
		rails(helper, 1, 1, 1, 2, 1, 1);
		helper.setBlock(new BlockPos(3, 1, 1), ModBlocks.ROLLER_MILL.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(3, 1, 1), RollerMillBlockEntity.class);
		mill.energy().setAmount(mill.energy().capacity());
		RelativeSide east = RelativeSide.of(Direction.NORTH, Direction.EAST);
		mill.setFaces(mill.faces().with(east, FaceMode.OUTPUT));
		rails(helper, 4, 1, 1, 5, 1, 1);
		Container dust = chest(helper, 6, 1, 1);
		helper.assertValueEqual(RailSide.DELIVER, rail(helper, 2, 1, 1).side(Direction.EAST), "rail beside an open side");
		helper.assertValueEqual(RailSide.TAKE, rail(helper, 4, 1, 1).side(Direction.WEST), "rail beside an output side");
		ores.setItem(0, new ItemStack(Items.RAW_IRON, 4));
		takeFrom(helper, 1, 1, 1, Direction.WEST);
		helper.onEachTick(() -> helper.assertValueEqual(8, total(helper, Items.RAW_IRON) * 2 + total(helper, ModItems.IRON_DUST), "iron, at every moment"));
		helper.succeedWhen(() -> helper.assertValueEqual(8, dust.countItem(ModItems.IRON_DUST), "dust in the last chest"));
	}

	private static SorterBlockEntity sorter(GameTestHelper helper, int x, int y, int z) {
		helper.setBlock(x, y, z, ModBlocks.RESONANCE_SORTER);
		return helper.getBlockEntity(new BlockPos(x, y, z), SorterBlockEntity.class);
	}

	/** Without any setting, each chest attracts what it already holds, and the plain chest at the end gets the rest. */
	@GameTest(maxTicks = 700)
	public void likeAttractsLike(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 3);
		rails(helper, 1, 1, 3);
		sorter(helper, 2, 1, 3);
		rails(helper, 3, 1, 3, 4, 1, 3);
		Container iron = chest(helper, 2, 1, 2);
		Container gold = chest(helper, 2, 1, 4);
		Container empty = chest(helper, 2, 2, 3);
		Container rest = chest(helper, 5, 1, 3);
		iron.setItem(0, new ItemStack(Items.RAW_IRON));
		gold.setItem(0, new ItemStack(Items.RAW_GOLD));
		from.setItem(0, new ItemStack(Items.RAW_IRON, 30));
		from.setItem(1, new ItemStack(Items.DIRT, 30));
		from.setItem(2, new ItemStack(Items.RAW_GOLD, 30));
		takeFrom(helper, 1, 1, 3, Direction.WEST);
		helper.onEachTick(() -> {
			helper.assertValueEqual(31, total(helper, Items.RAW_IRON), "raw iron, at every moment");
			helper.assertTrue(empty.isEmpty(), "an empty chest attracts nothing");
		});
		helper.succeedWhen(() -> {
			helper.assertValueEqual(31, iron.countItem(Items.RAW_IRON), "raw iron with its own kind");
			helper.assertValueEqual(31, gold.countItem(Items.RAW_GOLD), "raw gold with its own kind");
			helper.assertValueEqual(30, rest.countItem(Items.DIRT), "dirt at the end of the line");
		});
	}

	@GameTest(maxTicks = 500)
	public void oneExampleSpeaksForItsFamily(GameTestHelper helper) {
		Container from = chest(helper, 0, 1, 3);
		rails(helper, 1, 1, 3);
		SorterBlockEntity sorter = sorter(helper, 2, 1, 3);
		sorter.setSample(1, new ItemStack(Items.IRON_INGOT, 12));
		helper.assertValueEqual(1, sorter.samples().get(1).getCount(), "an example is only an image");
		Container ingots = chest(helper, 2, 1, 2);
		from.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
		from.setItem(1, new ItemStack(Items.GOLD_INGOT, 10));
		from.setItem(2, new ItemStack(Items.DIRT, 10));
		takeFrom(helper, 1, 1, 3, Direction.WEST);
		helper.runAfterDelay(150, () -> {
			helper.assertValueEqual(10, ingots.countItem(Items.IRON_INGOT), "iron ingots");
			helper.assertValueEqual(0, ingots.countItem(Items.GOLD_INGOT), "gold ingots before families");
			sorter.setFamilies(true);
		});
		helper.runAfterDelay(300, () -> {
			helper.assertValueEqual(10, ingots.countItem(Items.GOLD_INGOT), "gold ingots, of the same family");
			helper.assertValueEqual(10, from.countItem(Items.DIRT), "dirt that stayed home");
			helper.succeed();
		});
	}

	// ---- Chaos

	/** Rails break, come back, are saved and loaded, chests fill up and empty: the count must hold on every tick. */
	@GameTest(maxTicks = 700)
	public void nothingIsLostInTheChaos(GameTestHelper helper) {
		RandomSource random = RandomSource.create(20261222);
		Container[] chests = {chest(helper, 0, 1, 0), chest(helper, 6, 1, 0), chest(helper, 0, 1, 6), chest(helper, 6, 1, 6), chest(helper, 3, 4, 3)};
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 6; z++) {
				if (x == 3 || z == 3) {
					rails(helper, x, 1, z);
				}
			}
		}
		rails(helper, 0, 1, 1, 0, 1, 2, 6, 1, 1, 6, 1, 2, 0, 1, 4, 0, 1, 5, 6, 1, 4, 6, 1, 5, 3, 2, 3, 3, 3, 3);
		chests[0].setItem(0, new ItemStack(Items.DIAMOND, 64));
		chests[0].setItem(1, new ItemStack(Items.DIAMOND, 64));
		chests[3].setItem(0, new ItemStack(Items.DIAMOND, 64));
		chests[3].setItem(1, new ItemStack(Items.DIAMOND, 64));
		takeFrom(helper, 0, 1, 1, Direction.NORTH);
		takeFrom(helper, 6, 1, 5, Direction.SOUTH);
		int[] most = new int[1];
		helper.onEachTick(() -> {
			if (helper.getTick() >= 650) {
				// The game removes the items of a finished test.
				return;
			}
			var level = helper.getLevel();
			BlockPos local = new BlockPos(random.nextInt(7), 1, random.nextInt(7));
			BlockPos pos = helper.absolutePos(local);
			boolean rail = level.getBlockState(pos).is(ModBlocks.MAGNETIC_RAIL);
			switch (random.nextInt(8)) {
				case 0 -> {
					if (rail) {
						level.destroyBlock(pos, false);
					}
				}
				case 1, 2 -> {
					if (level.getBlockState(pos).isAir()) {
						helper.setBlock(local, ModBlocks.MAGNETIC_RAIL);
					}
				}
				case 3 -> {
					if (rail) {
						CompoundTag saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
						level.removeBlockEntity(pos);
						level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
					}
				}
				case 4 -> {
					// A player empties a chest into another one, as far as it fits.
					Container source = chests[random.nextInt(chests.length)];
					Container target = chests[random.nextInt(chests.length)];
					int slot = random.nextInt(source.getContainerSize());
					if (target.getItem(slot).isEmpty()) {
						target.setItem(slot, source.removeItemNoUpdate(slot));
					}
				}
				case 5 -> {
					if (rail) {
						RailBlock.tune(level, pos, Direction.from3DDataValue(random.nextInt(6)));
					}
				}
				default -> {
				}
			}
			most[0] = Math.max(most[0], onRails(helper, Items.DIAMOND));
			helper.assertValueEqual(256, total(helper, Items.DIAMOND), "diamonds, whatever happens");
		});
		helper.runAfterDelay(650, () -> {
			helper.assertTrue(most[0] >= 24, "the rails should have been busy, at most " + most[0] + " items were seen");
			helper.succeed();
		});
	}

	/** A rail outside a protected place must not change the machine inside. */
	@GameTest
	public void theWrenchRespectsProtectedNeighbours(GameTestHelper helper) {
		var level = helper.getLevel();
		rails(helper, 1, 1, 1);
		helper.setBlock(new BlockPos(2, 1, 1), ModBlocks.ROLLER_MILL.defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
		RollerMillBlockEntity mill = helper.getBlockEntity(new BlockPos(2, 1, 1), RollerMillBlockEntity.class);
		Container chest = chest(helper, 0, 1, 1);
		var player = helper.makeMockServerPlayerInLevel();
		player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.TUNING_WRENCH));
		var zone = TestProtection.protect(helper.absolutePos(new BlockPos(2, 0, 0)), helper.absolutePos(new BlockPos(6, 4, 4)));
		var before = mill.faces();
		BlockPos rail = helper.absolutePos(new BlockPos(1, 1, 1));
		Runnable click = () -> player.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(rail).add(0.45, 0, 0), Direction.EAST, rail, false)));
		click.run();
		var guarded = mill.faces();
		TestProtection.open(zone);
		click.run();
		var tuned = mill.faces();
		level.getServer().getPlayerList().remove(player);
		helper.assertTrue(before.equals(guarded), "the protected mill should not have changed");
		helper.assertFalse(before.equals(tuned), "the same click works once the place is open");
		helper.assertTrue(chest.isEmpty(), "nothing else happened");
		helper.succeed();
	}

	/** Boxes full of books can weigh megabytes: the players around only receive what they see, and nothing is lost on the way. */
	@GameTest(maxTicks = 200)
	public void heavyParcelsStayLightForThePlayers(GameTestHelper helper) {
		var page = net.minecraft.server.network.Filterable.<net.minecraft.network.chat.Component>passThrough(net.minecraft.network.chat.Component.literal("x".repeat(2000)));
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT, new net.minecraft.world.item.component.WrittenBookContent(net.minecraft.server.network.Filterable.passThrough("Tome"), "Vyral", 0,
				java.util.Collections.nCopies(50, page), true));
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.Collections.nCopies(27, book)));
		Container from = chest(helper, 0, 1, 0);
		rails(helper, 1, 1, 0, 2, 1, 0, 3, 1, 0, 4, 1, 0);
		Container to = chest(helper, 5, 1, 0);
		SorterBlockEntity sorter = sorter(helper, 0, 1, 4);
		sorter.setSample(0, box);
		sorter.setSample(1, book);
		from.setItem(0, box.copy());
		takeFrom(helper, 1, 1, 0, Direction.WEST);
		var registries = helper.getLevel().registryAccess();
		helper.assertTrue(sorter.getUpdateTag(registries).sizeInBytes() < 2_000, "size of the examples: " + sorter.getUpdateTag(registries).sizeInBytes());
		int[] seen = new int[1];
		helper.onEachTick(() -> {
			for (int x = 1; x <= 4; x++) {
				RailBlockEntity rail = rail(helper, x, 1, 0);
				if (!rail.parcels().isEmpty()) {
					int size = rail.getUpdateTag(registries).sizeInBytes();
					helper.assertTrue(size < 2_000, "size of a parcel for the players: " + size);
					seen[0]++;
				}
			}
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(seen[0] > 0, "the box should be seen on the way");
			helper.assertTrue(ItemStack.matches(box, to.getItem(0)), "the box should arrive with all its books");
		});
	}
}
