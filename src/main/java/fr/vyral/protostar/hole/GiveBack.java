package fr.vyral.protostar.hole;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Puts back in a world what a {@link Ledger} keeps. The other way round: where it goes is written first, then it is put there, in
 * the same tick, and the chunk remembers that it came. Whatever finds no place, or cannot be read today, stays in the ledger.
 */
final class GiveBack {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** Of a barrel. */
	static final int CRATE = 27;
	/** The ground comes back without feeling its new neighbours: no charge goes off beside a torch, no sand falls and breaks. */
	private static final int ASLEEP = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;

	private GiveBack() {
	}

	/** A block with what it holds, or both halves of a door. @param at where its first block goes. @return whether it is there */
	static boolean whole(ServerLevel level, Ledger ledger, UUID hole, Ledger.Thing thing, BlockPos at) {
		List<Ledger.Cell> cells;
		try {
			cells = ledger.cells(thing);
		} catch (IOException | RuntimeException wrong) {
			LOGGER.error("The number {} of {} cannot be read: it stays there", thing.id, ledger.file(), wrong);
			thing.strange = true;
			return false;
		}
		BlockPos first = cells.getFirst().pos();
		for (Ledger.Cell cell : cells) {
			if (cell.state() == null) {
				thing.strange = true;
				return false;
			}
			if (!isFree(level, at.offset(cell.pos().subtract(first)))) {
				return false;
			}
		}
		LevelChunk chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
		if (chunk == null || !ledger.fling(thing.id, thing.id, at)) {
			return false;
		}
		// All of it, then the neighbours: half a door alone would fall apart.
		boolean held = true;
		for (Ledger.Cell cell : cells) {
			BlockPos pos = at.offset(cell.pos().subtract(first));
			level.setBlock(pos, cell.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			held &= cell.content() == null || fill(level, pos, cell.content());
		}
		if (!held) {
			// The block has changed since, and has no room for its content any more.
			cells.forEach(cell -> Swallow.remove(level, at.offset(cell.pos().subtract(first)), Block.UPDATE_CLIENTS));
			ledger.back(thing.id, thing.id);
			thing.strange = true;
			return false;
		}
		ChunkMarks.placed(chunk, hole, thing.id, thing.id);
		lift(level, cells.stream().map(cell -> at.offset(cell.pos().subtract(first))).toList());
		for (Ledger.Cell cell : cells) {
			BlockPos pos = at.offset(cell.pos().subtract(first));
			level.updateNeighborsAt(pos, cell.state().getBlock());
		}
		return true;
	}

	private static boolean fill(ServerLevel level, BlockPos pos, CompoundTag content) {
		BlockEntity entity = level.getBlockEntity(pos);
		if (entity == null) {
			return false;
		}
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(entity.problemPath(), LOGGER)) {
			entity.loadWithComponents(TagValueInput.create(reporter, level.registryAccess(), content));
		} catch (RuntimeException wrong) {
			LOGGER.error("The content of {} cannot be put back at {}", entity.getType(), pos, wrong);
			return false;
		}
		entity.setChanged();
		level.sendBlockUpdated(pos, entity.getBlockState(), entity.getBlockState(), Block.UPDATE_CLIENTS);
		return true;
	}

	static boolean isFree(ServerLevel level, BlockPos pos) {
		return level.isInWorldBounds(pos) && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos) && level.getBlockState(pos).canBeReplaced() && level.getBlockEntity(pos) == null;
	}

	/** A row of plain blocks, one for each place, all in the same chunk. The places must be free. @return whether they are there */
	static boolean plain(ServerLevel level, Ledger ledger, UUID hole, long from, List<BlockPos> places, int flags) {
		long to = from + places.size() - 1;
		List<Ledger.Cell> cells;
		try {
			cells = ledger.plain(from, to);
		} catch (IOException | RuntimeException wrong) {
			LOGGER.error("The numbers {} to {} of {} cannot be read: they stay there", from, to, ledger.file(), wrong);
			ledger.setAside(from, to);
			return false;
		}
		boolean known = true;
		for (int index = 0; index < cells.size(); index++) {
			if (cells.get(index).state() == null) {
				ledger.setAside(from + index, from + index);
				known = false;
			}
		}
		LevelChunk chunk = level.getChunkSource().getChunkNow(places.getFirst().getX() >> 4, places.getFirst().getZ() >> 4);
		if (chunk == null || !known || !ledger.fling(from, to, places.getFirst())) {
			return false;
		}
		for (int index = 0; index < places.size(); index++) {
			level.setBlock(places.get(index), rooted(cells.get(index).state()), ASLEEP | flags);
		}
		ChunkMarks.placed(chunk, hole, from, to);
		lift(level, places);
		return true;
	}

	/** Whoever stands where something comes back goes up with it: a mountain must never close on anybody. */
	private static void lift(ServerLevel level, List<BlockPos> places) {
		AABB box = new AABB(places.getFirst());
		for (BlockPos pos : places) {
			box = box.minmax(new AABB(pos));
		}
		for (Entity entity : level.getEntities((Entity) null, box, entity -> !entity.isPassenger() && !entity.isSpectator() && !entity.noPhysics && (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof VehicleEntity))) {
			AABB body = entity.getBoundingBox().deflate(1.0E-3);
			double up = 0;
			while (body.minY + up < level.getMaxY() && !level.noBlockCollision(entity, body.move(0, up, 0))) {
				up = Math.floor(body.minY + up) + 1 - entity.getY();
			}
			if (up > 0) {
				entity.teleportTo(entity.getX(), entity.getY() + up, entity.getZ());
			}
		}
	}

	/** Leaves without their tree would wither, one after the other. */
	private static BlockState rooted(BlockState state) {
		return state.trySetValue(LeavesBlock.PERSISTENT, true);
	}

	/** A creature or a vehicle, with everybody on it. @return the first of them, or null when it could not come */
	static @Nullable Entity entity(ServerLevel level, Ledger ledger, Ledger.Thing thing, Vec3 at, Vec3 speed) {
		Entity entity;
		try {
			CompoundTag whole = ledger.entity(thing);
			whole.store("Pos", Vec3.CODEC, at);
			whole.store("Motion", Vec3.CODEC, speed);
			entity = EntityType.loadEntityRecursive(whole, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true), each -> {
				each.snapTo(at.x, at.y, at.z, each.getYRot(), each.getXRot());
				return each;
			});
		} catch (IOException | RuntimeException wrong) {
			LOGGER.error("The number {} of {} cannot be read: it stays there", thing.id, ledger.file(), wrong);
			return null;
		}
		if (entity == null || !level.isLoaded(BlockPos.containing(at))) {
			return null;
		}
		for (Entity each : entity.getSelfAndPassengers().toList()) {
			if (level.getEntityInAnyDimension(each.getUUID()) != null) {
				// An older self of it is still there, from before a crash. Both live.
				each.setUUID(UUID.randomUUID());
			}
			each.resetFallDistance();
		}
		if (!ledger.fling(thing.id, thing.id, BlockPos.containing(at))) {
			return null;
		}
		if (!level.tryAddFreshEntityWithPassengers(entity) || entity.isRemoved() || level.getEntity(entity.getUUID()) != entity) {
			entity.getSelfAndPassengers().toList().forEach(each -> each.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER));
			ledger.back(thing.id, thing.id);
			return null;
		}
		return entity;
	}

	/** The item that was lying there, or an empty stack when it cannot be read today. */
	static ItemStack item(ServerLevel level, Ledger ledger, Ledger.Thing thing) {
		try {
			CompoundTag whole = ledger.entity(thing);
			Tag item = whole.get("Item");
			if (item == null) {
				return bucket(level, whole);
			}
			return ItemStack.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), item).result().orElse(ItemStack.EMPTY);
		} catch (IOException | RuntimeException wrong) {
			LOGGER.error("The number {} of {} cannot be read: it stays there", thing.id, ledger.file(), wrong);
			return ItemStack.EMPTY;
		}
	}

	/** A fish as a player would have caught it, see {@link Swallow#fitsInABucket}. */
	private static ItemStack bucket(ServerLevel level, CompoundTag whole) {
		if (!(EntityType.loadEntityRecursive(whole, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true), entity -> entity) instanceof Bucketable fish)) {
			return ItemStack.EMPTY;
		}
		ItemStack bucket = fish.getBucketItemStack();
		fish.saveToBucketTag(bucket);
		return bucket;
	}

	/** Loose items, packed in a barrel so that they neither lie around nor vanish. At most {@link #CRATE}. @return how many came, those that cannot be read stay */
	static int crate(ServerLevel level, Ledger ledger, UUID hole, List<Ledger.Thing> items, BlockPos at) {
		List<Ledger.Thing> packed = new ArrayList<>();
		List<ItemStack> stacks = new ArrayList<>();
		for (Ledger.Thing thing : items) {
			ItemStack stack = item(level, ledger, thing);
			if (!stack.isEmpty() && packed.size() < CRATE) {
				packed.add(thing);
				stacks.add(stack);
			}
		}
		LevelChunk chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
		if (packed.isEmpty() || chunk == null || !isFree(level, at)) {
			return 0;
		}
		List<Ledger.Thing> gone = new ArrayList<>();
		for (Ledger.Thing thing : packed) {
			if (!ledger.fling(thing.id, thing.id, at)) {
				break;
			}
			gone.add(thing);
		}
		if (gone.isEmpty()) {
			return 0;
		}
		level.setBlock(at, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
		if (!(level.getBlockEntity(at) instanceof BarrelBlockEntity barrel)) {
			gone.forEach(thing -> ledger.back(thing.id, thing.id));
			return 0;
		}
		barrel.applyComponents(net.minecraft.core.component.DataComponentMap.builder().set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.translatable("container.protostar.wreck")).build(),
				net.minecraft.core.component.DataComponentPatch.EMPTY);
		for (int index = 0; index < gone.size(); index++) {
			barrel.setItem(index, stacks.get(index));
			ChunkMarks.placed(chunk, hole, gone.get(index).id, gone.get(index).id);
		}
		barrel.setChanged();
		lift(level, List.of(at));
		return gone.size();
	}
}
