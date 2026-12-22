package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;

/** Cases that players will meet sooner or later: things on the walls, players who leave, parts placed in a strange order. */
public class ChamberReviewGameTest {
	private static final BlockPos CORE = new BlockPos(3, 2, 3);
	/** How many arenas need each chunk: two of them may stand one above the other. */
	private static final Map<ChunkPos, Integer> AWAKE = new HashMap<>();

	/** A stone floor in the sky, far from the other tests, in chunks that stay awake. */
	record Arena(ServerLevel level, BlockPos core) {
		static Arena open(GameTestHelper helper, int height) {
			Arena arena = new Arena(helper.getLevel(), helper.absolutePos(CORE).above(height));
			arena.awake(true);
			for (BlockPos pos : BlockPos.betweenClosed(arena.core.offset(-12, -2, -12), arena.core.offset(12, -2, 12))) {
				arena.level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			return arena;
		}

		/**
		 * A test only moves the entities of its own chunk: whatever flies further would hang in the air. This asks for more in
		 * its own name. Chunks that are "forced" belong to the tests next door, which would never start without them.
		 */
		private void awake(boolean awake) {
			ChunkPos chunk = ChunkPos.containing(core);
			int users = AWAKE.merge(chunk, awake ? 1 : -1, Integer::sum);
			if (awake && users == 1) {
				level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 3);
			} else if (!awake && users == 0) {
				level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 3);
			}
		}

		void close() {
			for (BlockPos pos : BlockPos.betweenClosed(core.offset(-14, -4, -14), core.offset(14, 6, 14))) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			awake(false);
		}

		PlasmaChamberBlockEntity chamber(float kelvin, float strain) {
			PlasmaChamberBlockEntity chamber = ChamberKit.build(level, core, ModBlocks.RADIATOR);
			ChamberKit.fill(chamber);
			chamber.setLever(4);
			chamber.setKelvin(kelvin);
			chamber.setStrain(strain);
			return chamber;
		}

		ServerPlayer witness(GameTestHelper helper) {
			ServerPlayer player = helper.makeMockServerPlayerInLevel();
			player.setGameMode(GameType.SURVIVAL);
			player.snapTo(core.getX() + 0.5, core.getY() - 1, core.getZ() - 4.5);
			return player;
		}
	}

	/** D1: the shock wave moves things. It must not tear down what hangs on the walls, nor break anything. */
	@GameTest(maxTicks = 120)
	public void theWaveLeavesTheWallsAlone(GameTestHelper helper) {
		Arena arena = Arena.open(helper, 60);
		ServerLevel level = arena.level;
		arena.chamber(11_900, 0.99F);
		ServerPlayer player = arena.witness(helper);
		level.setBlock(arena.core.offset(5, 0, 0), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		ItemFrame frame = new ItemFrame(level, arena.core.offset(4, 0, 0), Direction.WEST);
		frame.setItem(new ItemStack(Items.DIAMOND));
		level.addFreshEntity(frame);
		ArmorStand stand = EntityTypes.ARMOR_STAND.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		stand.snapTo(arena.core.getX() - 3.5, arena.core.getY() - 1, arena.core.getZ() + 0.5);
		level.addFreshEntity(stand);
		MinecartChest cart = EntityTypes.CHEST_MINECART.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		cart.snapTo(arena.core.getX() + 0.5, arena.core.getY() - 1, arena.core.getZ() + 4.5);
		cart.setItem(3, new ItemStack(Items.DIAMOND, 7));
		level.addFreshEntity(cart);
		PlasmaChamberBlockEntity chamber = (PlasmaChamberBlockEntity) level.getBlockEntity(arena.core);
		helper.runAfterDelay(80, () -> {
			helper.assertFalse(chamber.isWhole(), "the accident should have happened");
			helper.assertTrue(frame.isAlive() && frame.getItem().is(Items.DIAMOND), "the item frame should still hang with its diamond");
			helper.assertTrue(stand.isAlive(), "the armor stand should still stand");
			helper.assertTrue(cart.isAlive() && cart.countItem(Items.DIAMOND) == 7, "the cart should keep its load");
			frame.discard();
			stand.discard();
			cart.discard();
			level.getServer().getPlayerList().remove(player);
			arena.close();
			helper.succeed();
		});
	}

	/** D2: whoever was there may leave in the middle of the alarm. Nobody is left to answer it. */
	@GameTest(maxTicks = 80)
	public void purgesWhenTheLastWitnessLeaves(GameTestHelper helper) {
		Arena arena = Arena.open(helper, 220);
		PlasmaChamberBlockEntity chamber = arena.chamber(11_900, 0.6F);
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(chamber.isWhole(), "nothing should be broken");
			helper.assertValueEqual(0F, chamber.strain(), "strain");
			helper.assertValueEqual(0, chamber.lever(), "lever");
			arena.close();
			helper.succeed();
		});
	}

	/** D2: whoever comes back gets the whole minute again, even if the game was left three seconds before the end. */
	@GameTest(maxTicks = 40)
	public void comingBackGivesTheWholeMinute(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PlasmaChamberBlockEntity chamber = ChamberKit.build(level, helper.absolutePos(CORE), ModBlocks.RADIATOR);
		helper.runAfterDelay(3, () -> {
			chamber.setKelvin(11_500);
			chamber.setStrain(0.95F);
			chamber.setLever(4);
			var saved = chamber.saveWithFullMetadata(level.registryAccess());
			PlasmaChamberBlockEntity read = (PlasmaChamberBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(chamber.getBlockPos(), chamber.getBlockState(), saved, level.registryAccess());
			helper.assertValueEqual(0F, read.strain(), "strain once read again");
			helper.assertValueEqual(11_500F, read.kelvin(), "temperature once read again");
			helper.assertValueEqual(4, read.lever(), "lever once read again");
			helper.succeed();
		});
	}

	private static BlockPos eastPort(BlockPos core) {
		return core.offset(2, -1, 0);
	}

	/** D4: a first core put down in the wrong place, close enough for its plan to cover the port of the right one. */
	@GameTest(maxTicks = 60)
	public void aMisplacedCoreDoesNotKeepThePort(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos right = helper.absolutePos(CORE);
		level.setBlock(right.offset(3, 0, 0), ModBlocks.PLASMA_CORE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(right, ModBlocks.PLASMA_CORE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(eastPort(right), ModBlocks.CHAMBER_PORT.defaultBlockState().setValue(ChamberPortBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
		// A cable asks at once, and remembers.
		BlockPos cable = eastPort(right).east();
		level.setBlock(cable, ModBlocks.ENERGY_CABLE.defaultBlockState(), Block.UPDATE_ALL);
		helper.runAfterDelay(5, () -> ChamberKit.build(level, right, ModBlocks.RADIATOR));
		helper.runAfterDelay(15, () -> {
			PlasmaChamberBlockEntity chamber = (PlasmaChamberBlockEntity) level.getBlockEntity(right);
			helper.assertTrue(chamber.isWhole(), "the right chamber should be whole");
			EnergyStorage port = EnergyStorage.SIDED.find(level, eastPort(right), Direction.EAST);
			helper.assertTrue(port != null && port.supportsInsertion(), "its eastern port should take energy");
			helper.assertTrue(level.getBlockState(cable).getValue(net.minecraft.world.level.block.PipeBlock.WEST), "the cable should be plugged in");
			helper.succeed();
		});
	}

	/** D5: the last part is a port, and it looks the wrong way when it is placed. */
	@GameTest(maxTicks = 80)
	public void aPortPlacedLastIsPluggedIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos core = helper.absolutePos(CORE);
		PlasmaChamberBlockEntity chamber = ChamberKit.build(level, core, ModBlocks.RADIATOR);
		BlockPos port = eastPort(core);
		level.setBlock(port, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(port.east(), ModBlocks.ENERGY_CABLE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(port.east().south(), ModBlocks.BATTERY.defaultBlockState(), Block.UPDATE_ALL);
		((MachineBlockEntity) level.getBlockEntity(port.east().south())).energy().setAmount(100_000);
		helper.runAfterDelay(5, () -> level.setBlock(port, ModBlocks.CHAMBER_PORT.defaultBlockState().setValue(ChamberPortBlock.FACING, Direction.NORTH), Block.UPDATE_ALL));
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(chamber.isWhole(), "the chamber should be whole");
			helper.assertValueEqual(Direction.EAST, level.getBlockState(port).getValue(ChamberPortBlock.FACING), "side of the port");
			helper.assertTrue(chamber.energy().amount() > 0, "energy should come in through the port placed last");
			helper.succeed();
		});
	}

	/** D7: a port vanishes without a word, for instance through another mod, just before the last part is placed. */
	@GameTest(maxTicks = 60)
	public void aPortThatVanishedInSilenceIsNoticed(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos core = helper.absolutePos(CORE);
		PlasmaChamberBlockEntity chamber = ChamberKit.build(level, core, ModBlocks.RADIATOR);
		BlockPos wall = core.offset(1, -1, -2);
		helper.runAfterDelay(5, () -> {
			level.setBlock(wall, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(eastPort(core), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			try {
				level.setBlock(wall, ModBlocks.MACHINE_CASING.defaultBlockState(), Block.UPDATE_ALL);
			} catch (IllegalArgumentException exception) {
				helper.fail("placing the last part should not fail: " + exception.getMessage());
			}
			helper.assertFalse(chamber.isWhole(), "a chamber without its port is not whole");
			level.setBlock(eastPort(core), ModBlocks.CHAMBER_PORT.defaultBlockState(), Block.UPDATE_ALL);
			helper.assertTrue(chamber.isWhole(), "whole once the port is back");
			helper.succeed();
		});
	}
}
