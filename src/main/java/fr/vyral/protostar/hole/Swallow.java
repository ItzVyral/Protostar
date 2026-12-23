package fr.vyral.protostar.hole;

import com.mojang.logging.LogUtils;
import fr.vyral.protostar.gate.GateCoreBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Takes things from the world and gives them to a {@link Ledger}: written first, taken then, in the same tick. Whatever the ledger
 * refuses stays where it is. The chunk remembers it in the same breath, see {@link ChunkMarks}.
 */
final class Swallow {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Nothing falls out of what goes, and nothing around it moves: the rest of the ground goes too. */
	static final int QUIETLY = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

	private Swallow() {
	}

	/** What leaves as steam and never comes back: water, lava, bubbles, fire. */
	static boolean isSteam(BlockState state) {
		return state.getBlock() instanceof LiquidBlock || state.getBlock() instanceof BaseFireBlock || state.is(Blocks.BUBBLE_COLUMN);
	}

	/** Whether a block is only itself. The others go one by one, with what they hold and with their other half. */
	static boolean isPlain(BlockState state) {
		return !state.hasBlockEntity() && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !(state.getBlock() instanceof AbstractBedBlock) && !(state.getBlock() instanceof PistonHeadBlock)
				&& !state.getValueOrElse(BlockStateProperties.EXTENDED, false);
	}

	/** Plain blocks of one chunk, in a single record. @param flags who is told of it. @return whether they are gone */
	static boolean plain(ServerLevel level, Ledger ledger, UUID hole, LevelChunk chunk, List<BlockPos> places, int flags) {
		List<Ledger.Cell> cells = new ArrayList<>(places.size());
		for (BlockPos pos : places) {
			cells.add(new Ledger.Cell(pos, chunk.getBlockState(pos), null));
		}
		long first = ledger.eatPlain(chunk.getPos(), cells);
		if (first < 0) {
			return false;
		}
		ChunkMarks.eaten(chunk, hole, first + cells.size() - 1);
		for (BlockPos pos : places) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY | flags);
		}
		return true;
	}

	/** One block with all that it holds, and its other half if it has one. @return whether it is gone */
	static boolean whole(ServerLevel level, Ledger ledger, UUID hole, BlockPos pos, int flags) {
		BlockPos base = pistonOf(level, pos);
		pos = base == null ? pos : base;
		BlockPos arm = armOf(level, pos);
		List<Ledger.Cell> cells = new ArrayList<>();
		try {
			cells.add(cell(level, pos));
			BlockPos partner = partner(level, pos);
			if (partner != null) {
				cells.add(cell(level, partner));
			}
		} catch (RuntimeException wrong) {
			LOGGER.error("The block {} at {} cannot say what it holds: it stays there", level.getBlockState(pos), pos, wrong);
			return false;
		}
		for (Ledger.Cell cell : cells) {
			if (level.getChunkSource().getChunkNow(cell.pos().getX() >> 4, cell.pos().getZ() >> 4) == null) {
				return false;
			}
		}
		long id = ledger.eatBlocks(cells);
		if (id < 0) {
			return false;
		}
		for (Ledger.Cell cell : cells) {
			ChunkMarks.eaten(level.getChunkAt(cell.pos()), hole, id);
			if (level.getBlockEntity(cell.pos()) instanceof GateCoreBlockEntity gate) {
				gate.lifted();
			}
			remove(level, cell.pos(), flags);
		}
		if (arm != null) {
			remove(level, arm, flags);
		}
		return true;
	}

	/** Its content now belongs to the ledger: the block must vanish without dropping it. */
	static void remove(ServerLevel level, BlockPos pos, int flags) {
		level.removeBlockEntity(pos);
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY | flags);
	}

	/** As it will be somewhere else, alone and dry. */
	static Ledger.Cell cell(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		BlockEntity entity = level.getBlockEntity(pos);
		return new Ledger.Cell(pos.immutable(), alone(state), entity == null ? null : content(level, entity));
	}

	static BlockState alone(BlockState state) {
		return state.trySetValue(BlockStateProperties.WATERLOGGED, false).trySetValue(BlockStateProperties.CHEST_TYPE, ChestType.SINGLE).trySetValue(BlockStateProperties.EXTENDED, false);
	}

	/** With the name of its type: an older world could not be brought up to date without it. */
	static CompoundTag content(ServerLevel level, BlockEntity entity) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(entity.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, level.registryAccess());
			entity.saveWithId(output);
			return output.buildResult();
		}
	}

	/** The other half of a door, a bed or a tall flower. */
	private static @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		BlockPos other = null;
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
			other = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
		} else if (state.getBlock() instanceof AbstractBedBlock) {
			other = pos.relative(AbstractBedBlock.getConnectedDirection(state));
		}
		return other != null && level.getBlockState(other).is(state.getBlock()) ? other : null;
	}

	/** The arm of a piston is only a part of it: it goes without a word, and comes back inside its piston. */
	private static @Nullable BlockPos armOf(ServerLevel level, BlockPos piston) {
		BlockState state = level.getBlockState(piston);
		BlockPos arm = state.getValueOrElse(BlockStateProperties.EXTENDED, false) && state.hasProperty(BlockStateProperties.FACING) ? piston.relative(state.getValue(BlockStateProperties.FACING)) : null;
		return arm != null && level.getBlockState(arm).getBlock() instanceof PistonHeadBlock ? arm : null;
	}

	private static @Nullable BlockPos pistonOf(ServerLevel level, BlockPos arm) {
		BlockState state = level.getBlockState(arm);
		BlockPos piston = state.getBlock() instanceof PistonHeadBlock ? arm.relative(state.getValue(BlockStateProperties.FACING).getOpposite()) : null;
		return piston != null && arm.equals(armOf(level, piston)) ? piston : null;
	}

	/** A creature, an item or a vehicle, with everybody on it. Never a player: they only have to get off. @return whether it is gone */
	static boolean entity(ServerLevel level, Ledger ledger, UUID hole, Entity entity) {
		Entity root = entity.getRootVehicle();
		if (root instanceof Player || root.isRemoved()) {
			return false;
		}
		root.getSelfAndPassengers().filter(Player.class::isInstance).toList().forEach(Entity::stopRiding);
		CompoundTag whole = save(level, root);
		if (whole == null || ledger.eatEntity(root.getUUID(), root.blockPosition(), whole, root instanceof ItemEntity || fitsInABucket(root)) < 0) {
			return false;
		}
		// The gentlest way out: whatever is discarded drops what it holds, and here it still holds it.
		root.getSelfAndPassengers().toList().forEach(rider -> rider.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER));
		return true;
	}

	/** There is no water in Aphélie: what cannot live long without it travels like an item, in its bucket. */
	static boolean fitsInABucket(Entity entity) {
		return (entity instanceof AbstractFish || entity instanceof Axolotl) && !entity.isVehicle();
	}

	/** Without a wall, a picture or a frame is only an item, and so is what it shows: whatever the rules of this world say of drops. @return whether it is gone */
	static boolean hanging(ServerLevel level, Ledger ledger, BlockAttachedEntity hanging) {
		ItemStack shown = ItemStack.EMPTY;
		if (hanging instanceof ItemFrame frame) {
			shown = frame.getItem().copy();
			frame.setItem(ItemStack.EMPTY, false);
		}
		ItemStack itself = hanging instanceof LeashFenceKnotEntity ? null : hanging.getPickResult();
		if (itself == null || itself.isEmpty()) {
			hanging.dropItem(level, null);
			hanging.discard();
			return true;
		}
		itself.set(DataComponents.CUSTOM_NAME, hanging.getCustomName());
		long first = shown.isEmpty() ? 0 : loose(level, ledger, hanging, shown);
		if (first < 0 || loose(level, ledger, hanging, itself) < 0) {
			if (first > 0) {
				ledger.cancel(first, first);
			}
			if (hanging instanceof ItemFrame frame) {
				frame.setItem(shown, false);
			}
			return false;
		}
		MapId map = shown.get(DataComponents.MAP_ID);
		if (map != null && MapItem.getSavedData(map, level) instanceof MapItemSavedData drawn) {
			drawn.removedFromFrame(hanging.getPos(), hanging.getId());
		}
		hanging.discard();
		return true;
	}

	/** An item that never lay there: it goes straight to the ledger. @return its number, or -1 */
	private static long loose(ServerLevel level, Ledger ledger, Entity from, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, from.getX(), from.getY(), from.getZ(), stack);
		CompoundTag whole = save(level, item);
		return whole == null ? -1 : ledger.eatEntity(item.getUUID(), item.blockPosition(), whole, true);
	}

	/** @return null for what the game itself never saves, and for what it cannot */
	static @Nullable CompoundTag save(ServerLevel level, Entity entity) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(entity.problemPath(), LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, level.registryAccess());
			return entity.save(output) ? output.buildResult() : null;
		} catch (RuntimeException wrong) {
			LOGGER.error("The entity {} cannot be saved: it stays there", entity, wrong);
			return null;
		}
	}
}
