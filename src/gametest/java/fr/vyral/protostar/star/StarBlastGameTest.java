package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.test.TestProtection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The end of a star: as violent as it was big, and still fair. */
public class StarBlastGameTest {
	private static void check(GameTestHelper helper, boolean right, String what) {
		helper.assertTrue(right, what);
	}

	// ---- The formula

	@GameTest
	public void aBiggerStarEndsMoreViolently(GameTestHelper helper) {
		size(helper, StarStage.PROTOSTAR, 12, 25, 6.2, 29.5, 83);
		size(helper, StarStage.PROTOSTAR, 40, 43, 10.6, 50, 121);
		size(helper, StarStage.YELLOW_DWARF, 50, 54, 13.3, 64, 144);
		size(helper, StarStage.YELLOW_DWARF, 100, 93, 23, 109, 212);
		size(helper, StarStage.BLUE_GIANT, 100, 160, 39, 187, 313);
		size(helper, StarStage.BLACK_HOLE, 100, 180, 44, 211, 341);
		double before = 0;
		for (int mass = 5; mass <= 100; mass++) {
			StarFury fury = StarFury.of(StarStage.PROTOSTAR, StarBalance.radius(mass));
			check(helper, fury.reach() > before, "each point of mass should count: " + mass);
			before = fury.reach();
		}
		for (int seed : new int[] {0, 417, -1, 123_456_789}) {
			double sum = 0;
			for (int step = 0; step < 720; step++) {
				double edge = StarFury.edge(seed, step * Math.PI / 360);
				check(helper, edge <= 1 && edge >= 0.79, "the edge must stay inside of what is announced: " + edge);
				sum += edge;
			}
			check(helper, sum / 720 > 0.87 && sum / 720 < 0.93, "and be nine tenths of it on average: " + sum / 720);
		}
		StarFury giant = new StarFury(800);
		check(helper, giant.reach() <= 90 && giant.depth() <= 40, "even the stars to come have a limit");
		helper.succeed();
	}

	private static void size(GameTestHelper helper, StarStage stage, double mass, double wide, double deep, double fire, double wave) {
		StarFury fury = StarFury.of(stage, StarBalance.radius(stage, mass));
		check(helper, Math.abs(fury.reach() * 1.8 - wide) < wide * 0.08, mass + ": the crater should be " + wide + " wide, not " + fury.reach() * 1.8);
		check(helper, Math.abs(fury.depth() - deep) < deep * 0.08, mass + ": and " + deep + " deep, not " + fury.depth());
		check(helper, Math.abs(fury.fireball() * 2 - fire) < fire * 0.08, mass + ": the fireball " + fire + ", not " + fury.fireball() * 2);
		check(helper, Math.abs(fury.wave() - wave) < wave * 0.08, mass + ": the wave " + wave + ", not " + fury.wave());
	}

	// ---- The craters

	@GameTest(maxTicks = 400)
	public void theCraterOfANewbornStar(GameTestHelper helper) {
		crater(helper, StarStage.PROTOSTAR, 12);
	}

	@GameTest(maxTicks = 400)
	public void theCraterOfAProtostar(GameTestHelper helper) {
		crater(helper, StarStage.PROTOSTAR, 40);
	}

	@GameTest(maxTicks = 400)
	public void theCraterOfAYoungDwarf(GameTestHelper helper) {
		crater(helper, StarStage.YELLOW_DWARF, 50);
	}

	@GameTest(maxTicks = 400)
	public void theCraterOfTheHeaviestDwarf(GameTestHelper helper) {
		crater(helper, StarStage.YELLOW_DWARF, 100);
	}

	/** Digs one for real, then looks for everything that was there. */
	private static void crater(GameTestHelper helper, StarStage stage, int mass) {
		StarArena arena = StarArena.open(helper, true);
		arena.apron();
		arena.removeLand(30);
		// What an older run may have left there wakes up a little after its chunk.
		helper.runAfterDelay(20, () -> crater(helper, arena, stage, mass));
	}

	private static void crater(GameTestHelper helper, StarArena arena, StarStage stage, int mass) {
		ServerLevel level = arena.level();
		BlockPos anchor = arena.anchor();
		clear(arena);
		StarFury fury = StarFury.of(stage, StarBalance.radius(mass));
		int depth = (int) fury.depth() + 4;
		arena.land(depth);
		StarAnchorBlockEntity core = arena.ring();
		core.fillUp();
		// A chest, a house of planks with a bed and a door, a frame, a cow and somebody's dog.
		BlockPos chestPos = anchor.offset(3, 0, -2);
		level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		((ChestBlockEntity) level.getBlockEntity(chestPos)).setItem(4, new ItemStack(Items.EMERALD, 9));
		level.setBlock(anchor.offset(-3, 0, 2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		ItemFrame frame = new ItemFrame(level, anchor.offset(-4, 0, 2), Direction.WEST);
		frame.setItem(new ItemStack(Items.DIAMOND));
		ItemEntity dropped = new ItemEntity(level, anchor.getX() + 0.5, anchor.getY(), anchor.getZ() - 3.5, new ItemStack(Items.GOLD_INGOT, 5));
		LivingEntity cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
		cow.snapTo(anchor.getX() + 2.5, anchor.getY(), anchor.getZ() + 3.5);
		cow.setHealth(1);
		LivingEntity villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		villager.snapTo(anchor.getX() - 1.5, anchor.getY(), anchor.getZ() - 3.5);
		villager.setHealth(1);
		List<Entity> kept = List.of(frame, dropped, cow, villager);
		kept.forEach(level::addFreshEntity);
		// Somebody lives far above.
		BlockPos skyBuild = anchor.offset(1, arena.last(stage, mass, true).height() + fury.danger() + 4, 1);
		level.setBlock(skyBuild, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
		int parts = count(arena, depth, state -> state.getBlock() instanceof PartBlock);
		int stone = count(arena, depth, state -> state.is(Blocks.STONE));
		Map<BlockPos, BlockState> outside = new HashMap<>();
		int seed = arena.last(stage, mass, true).seed();
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-StarArena.LAND, -depth, -StarArena.LAND), anchor.offset(StarArena.LAND, -1, StarArena.LAND))) {
			if (StarFury.outward(seed, fury.reach(), pos.getX() - anchor.getX(), pos.getZ() - anchor.getZ()) >= 1) {
				outside.put(pos.immutable(), level.getBlockState(pos));
			}
		}
		StarAccident.burst(level, arena.last(stage, mass, true));
		helper.runAfterDelay(330, () -> {
			for (Map.Entry<BlockPos, BlockState> entry : outside.entrySet()) {
				check(helper, level.getBlockState(entry.getKey()) == entry.getValue(), "nothing may change beyond the line: " + entry.getKey().subtract(anchor));
			}
			int deepest = 0;
			int widest = 0;
			for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-StarArena.LAND, -depth, -StarArena.LAND), anchor.offset(StarArena.LAND, -1, StarArena.LAND))) {
				if (level.getBlockState(pos).isAir()) {
					deepest = Math.max(deepest, anchor.getY() - pos.getY());
					widest = Math.max(widest, Math.abs(pos.getX() - anchor.getX()));
				}
			}
			check(helper, deepest >= fury.depth() - 2.5 && deepest <= fury.depth() + 2.5, "the hole should be about " + fury.depth() + " deep, it is " + deepest);
			check(helper, widest >= fury.reach() * 0.65 && widest <= fury.reach(), "and about " + fury.reach() + " from its middle to its edge, it is " + widest);
			check(helper, level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest && chest.countItem(Items.EMERALD) == 9, "the chest should keep everything, on its pillar");
			check(helper, arena.core() == core && core.energy().amount() == 4_000_000, "so should the anchor");
			for (Entity entity : kept) {
				check(helper, entity.isAlive(), entity.getName().getString() + " should still be there");
			}
			check(helper, frame.getItem().is(Items.DIAMOND), "the frame too, with its diamond");
			check(helper, level.getBlockState(skyBuild).is(Blocks.GOLD_BLOCK), "what was built far above the star is out of the zone");
			level.setBlock(skyBuild, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			// Eight heads are lost. Everything else of the ring is somewhere.
			int partsNow = count(arena, depth, state -> state.getBlock() instanceof PartBlock) + flying(arena, state -> state.getBlock() instanceof PartBlock) + items(arena, item -> item instanceof BlockItem block && block.getBlock() instanceof PartBlock);
			check(helper, partsNow == parts - 8, "every torn part should be found again: " + parts + ", then " + partsNow);
			int stoneNow = count(arena, depth, state -> state.is(Blocks.STONE)) + flying(arena, state -> state.is(Blocks.STONE)) + items(arena, item -> item == Items.COBBLESTONE || item == Items.STONE);
			int left = count(arena, depth, state -> state.is(Blocks.STONE));
			// Past what any house is made of, plain rock is ground to dust.
			check(helper, stoneNow == stone || stone - left > Crater.PLAIN_KEPT && stoneNow - left >= Crater.PLAIN_KEPT, "and every stone: " + stone + ", then " + stoneNow);
			clear(arena);
			arena.removeLand(depth);
			arena.removeApron();
			arena.close();
			helper.succeed();
		});
	}

	private static void clear(StarArena arena) {
		around(arena, Entity.class).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
	}

	private static <T extends Entity> List<T> around(StarArena arena, Class<T> type) {
		return arena.level().getEntitiesOfClass(type, new AABB(arena.anchor()).inflate(100, 300, 100));
	}

	private static int flying(StarArena arena, Predicate<BlockState> wanted) {
		return (int) around(arena, LiftedBlockEntity.class).stream().filter(block -> wanted.test(block.state())).count();
	}

	private static int items(StarArena arena, Predicate<Item> wanted) {
		return around(arena, ItemEntity.class).stream().map(ItemEntity::getItem).filter(stack -> wanted.test(stack.getItem())).mapToInt(ItemStack::getCount).sum();
	}

	/** In the land and above it, and on the floor around it, where most of what flew has landed. */
	private static int count(StarArena arena, int depth, Predicate<BlockState> wanted) {
		ServerLevel level = arena.level();
		BlockPos anchor = arena.anchor();
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-StarArena.LAND, -depth, -StarArena.LAND), anchor.offset(StarArena.LAND, 14, StarArena.LAND))) {
			found += wanted.test(level.getBlockState(pos)) ? 1 : 0;
		}
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-StarArena.APRON, 0, -StarArena.APRON), anchor.offset(StarArena.APRON, 8, StarArena.APRON))) {
			boolean around = Math.max(Math.abs(pos.getX() - anchor.getX()), Math.abs(pos.getZ() - anchor.getZ())) > StarArena.LAND;
			found += around && wanted.test(level.getBlockState(pos)) ? 1 : 0;
		}
		return found;
	}

	/** The land of somebody else, and a world that forbids it. */
	@GameTest(maxTicks = 200)
	public void protectedLandIsLeftAlone(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		BlockPos anchor = arena.anchor();
		arena.land(14);
		var zone = TestProtection.protect(anchor.offset(2, -40, -40), anchor.offset(40, 40, 40));
		StarView star = arena.last(StarStage.YELLOW_DWARF, 50, true);
		Crater crater = new Crater(level, anchor, StarFury.of(star), star.seed(), star.height());
		for (int age = 0; age < 200 && crater.tick(age); age++) {
			continue;
		}
		TestProtection.open(zone);
		int here = 0;
		int there = 0;
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-20, -12, -20), anchor.offset(20, -1, 20))) {
			boolean touched = !level.getBlockState(pos).is(Blocks.STONE);
			here += touched && pos.getX() < anchor.getX() + 2 ? 1 : 0;
			there += touched && pos.getX() >= anchor.getX() + 2 ? 1 : 0;
		}
		check(helper, here > 500, "the free half should be dug: " + here);
		check(helper, there == 0, "the protected one should be whole: " + there);
		around(arena, Entity.class).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
		arena.removeLand(14);
		arena.close();
		helper.succeed();
	}

	/** What is still in hand when the world closes is put down first. */
	@GameTest(maxTicks = 200)
	public void aServerThatStopsInTheMiddleLosesNothing(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.apron();
		arena.land(14);
		clear(arena);
		int stone = count(arena, 14, state -> state.is(Blocks.STONE));
		StarView star = arena.last(StarStage.YELLOW_DWARF, 50, true);
		Crater crater = new Crater(level, arena.anchor(), StarFury.of(star), star.seed(), star.height());
		for (int age = 0; age < 30; age++) {
			crater.tick(age);
		}
		crater.finish();
		int left = count(arena, 14, state -> state.is(Blocks.STONE));
		int back = items(arena, item -> item == Items.COBBLESTONE) + flying(arena, state -> state.is(Blocks.STONE));
		check(helper, left < stone - 300, "it should have dug for a while: " + (stone - left));
		check(helper, left + back == stone, "what was in hand should be there: " + stone + ", then " + left + " and " + back);
		clear(arena);
		arena.removeLand(14);
		arena.removeApron();
		arena.close();
		helper.succeed();
	}

	// ---- The living

	@GameTest(maxTicks = 160)
	public void nobodyDiesOfIt(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		arena.ring();
		arena.ground();
		ServerPlayer near = arena.witness(helper);
		near.setHealth(1);
		ServerPlayer high = arena.witness(helper);
		high.snapTo(arena.anchor().getX() + 4, arena.anchor().getY() + 16, arena.anchor().getZ());
		high.setHealth(20);
		// The game protects whoever has just arrived for three seconds.
		helper.runAfterDelay(65, () -> StarAccident.burst(level, arena.last(StarStage.YELLOW_DWARF, 100, true)));
		helper.runAfterDelay(85, () -> {
			check(helper, near.isAlive() && near.getHealth() >= 1, "with a single half heart, one survives: " + near.getHealth());
			check(helper, high.isAlive() && high.getHealth() < 20 && high.getHealth() >= 10, "close to it, it costs up to five hearts: " + high.getHealth());
			check(helper, near.getDeltaMovement().horizontalDistance() > 0.5 || near.getDeltaMovement().y > 0.2, "and it throws: " + near.getDeltaMovement());
			// Down a cliff, then in the lava at the bottom of it.
			float before = high.getHealth();
			high.causeFallDamage(80, 1, level.damageSources().fall());
			check(helper, high.getHealth() == before, "the fall that follows does not hurt");
			near.hurtServer(level, level.damageSources().lava(), 4);
			check(helper, near.isAlive() && near.getHealth() >= 1, "nor does anything around take the last heart");
			near.hurtServer(level, level.damageSources().genericKill(), 1_000);
			check(helper, !near.isAlive(), "but a command still can");
			arena.leave(near);
			arena.leave(high);
			around(arena, Entity.class).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
			arena.close();
			helper.succeed();
		});
	}

	// ---- What it costs

	/** The heaviest star under a hill of earth: no tick may be long, however much there is to dig. */
	@GameTest(maxTicks = 200)
	public void diggingNeverStopsTheServer(GameTestHelper helper) {
		StarArena arena = StarArena.open(helper, true);
		ServerLevel level = arena.level();
		BlockPos anchor = arena.anchor();
		StarFury fury = StarFury.of(StarStage.YELLOW_DWARF, StarBalance.radius(100));
		long best = Long.MAX_VALUE;
		// A pause of the machine is not ours: the best of three rounds.
		for (int round = 0; round < 3; round++) {
			arena.land(28);
			long start = System.nanoTime();
			Crater crater = new Crater(level, anchor, fury, 77, StarView.HEIGHT);
			long prepared = System.nanoTime() - start;
			long longest = prepared;
			long all = 0;
			int ticks = 0;
			boolean busy = true;
			while (busy && ticks < 700) {
				long from = System.nanoTime();
				busy = crater.tick(ticks++);
				long spent = System.nanoTime() - from;
				longest = Math.max(longest, spent);
				all += spent;
			}
			check(helper, !busy, "it should be dug by now");
			Protostar.LOGGER.info("Benchmark: the biggest crater, {} ms to prepare, {} ms in all over {} ticks, {} ms for the longest one", ms(prepared), ms(all), ticks, ms(longest));
			best = Math.min(best, longest);
			clear(arena);
		}
		check(helper, best < 15_000_000, "a tick of digging is too long: " + ms(best) + " ms");
		around(arena, Entity.class).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
		arena.removeLand(28);
		arena.close();
		helper.succeed();
	}

	private static String ms(long nanos) {
		return String.format(Locale.ROOT, "%.2f", nanos / 1.0E6);
	}
}
