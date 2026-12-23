package fr.vyral.protostar.hole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.phys.AABB;

/**
 * A place in the air for each test, on the corner of four chunks, and a pretended disk: what a crash gives back is what was
 * saved, chunk by chunk, whatever happened since.
 */
final class HoleArena {
	private static final AtomicInteger NEXT = new AtomicInteger();
	static final int SIDE = 14;
	static final int HIGH = 10;

	final ServerLevel level;
	/** Where four chunks meet. */
	final BlockPos middle;

	/** One chunk, as it was when it was saved. */
	record Saved(Map<BlockPos, Ledger.Cell> blocks, ChunkMarks marks, List<CompoundTag> entities) {
	}

	HoleArena(ServerLevel level) {
		this.level = level;
		int number = NEXT.getAndIncrement();
		middle = new BlockPos(-6_000 - number * 128, 100, 6_000);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(middle), 3);
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
			}
		}
		sweepBelow();
		wipe();
	}

	/** The world of the tests is kept from one run to the next: a meal leaves a bowl of glass under the arena. */
	private void sweepBelow() {
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-SIDE - 1, -12, -SIDE - 1), middle.offset(SIDE + 1, -3, SIDE + 1))) {
			if (!level.getBlockState(pos).isAir()) {
				Swallow.remove(level, pos, Block.UPDATE_CLIENTS);
			}
		}
	}

	/** Whether the creatures of the four chunks are awake: they come later than the blocks. */
	boolean ready() {
		for (int x = -2; x <= 1; x++) {
			for (int z = -2; z <= 1; z++) {
				if (!level.areEntitiesLoaded(new ChunkPos((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z).pack())) {
					return false;
				}
			}
		}
		return true;
	}

	AABB box() {
		return new AABB(middle).inflate(SIDE + 1, HIGH + 2, SIDE + 1);
	}

	Iterable<BlockPos> places() {
		return BlockPos.betweenClosed(middle.offset(-SIDE, -2, -SIDE), middle.offset(SIDE, HIGH, SIDE));
	}

	List<LevelChunk> chunks() {
		List<LevelChunk> chunks = new ArrayList<>();
		for (int x = -1; x <= 0; x++) {
			for (int z = -1; z <= 0; z++) {
				chunks.add(level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z));
			}
		}
		return chunks;
	}

	List<Entity> entities(LevelChunk chunk) {
		return level.getEntities((Entity) null, box(), entity -> !(entity instanceof Player) && !entity.isPassenger() && (chunk == null || entity.chunkPosition().equals(chunk.getPos())));
	}

	void wipe() {
		entities(null).forEach(HoleArena::vanish);
		for (BlockPos pos : places()) {
			if (!level.getBlockState(pos).isAir()) {
				Swallow.remove(level, pos, Block.UPDATE_CLIENTS);
			}
		}
		chunks().forEach(chunk -> chunk.removeAttached(ChunkMarks.TYPE));
		entities(null).forEach(HoleArena::vanish);
	}

	private static void vanish(Entity entity) {
		entity.getSelfAndPassengers().toList().forEach(each -> each.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER));
	}

	Saved save(LevelChunk chunk) {
		Map<BlockPos, Ledger.Cell> blocks = new HashMap<>();
		for (BlockPos pos : places()) {
			if (ChunkPos.containing(pos).equals(chunk.getPos()) && !level.getBlockState(pos).isAir()) {
				BlockEntity entity = level.getBlockEntity(pos);
				blocks.put(pos.immutable(), new Ledger.Cell(pos.immutable(), level.getBlockState(pos), entity == null ? null : Swallow.content(level, entity)));
			}
		}
		return new Saved(blocks, chunk.getAttached(ChunkMarks.TYPE), entities(chunk).stream().map(entity -> Swallow.save(level, entity)).toList());
	}

	List<Saved> saveAll() {
		return chunks().stream().map(this::save).toList();
	}

	/** The computer has stopped: this is what its disk had. */
	void crash(List<Saved> disk) {
		wipe();
		List<LevelChunk> chunks = chunks();
		for (int index = 0; index < disk.size(); index++) {
			Saved saved = disk.get(index);
			for (Ledger.Cell cell : saved.blocks.values()) {
				level.setBlock(cell.pos(), cell.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				if (cell.content() != null) {
					level.getBlockEntity(cell.pos()).loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), cell.content()));
				}
			}
			if (saved.marks != null) {
				chunks.get(index).setAttached(ChunkMarks.TYPE, saved.marks);
			}
			for (CompoundTag tag : saved.entities) {
				level.tryAddFreshEntityWithPassengers(EntityType.loadEntityRecursive(tag, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, true), entity -> entity));
			}
		}
	}

	/** Everything that is there: blocks with what they hold, and creatures with what they carry. Where it is does not matter. */
	List<String> inventory() {
		List<String> found = new ArrayList<>();
		for (BlockPos pos : places()) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) {
				BlockEntity entity = level.getBlockEntity(pos);
				found.add(Swallow.alone(state) + " " + (entity == null ? "" : Recovery.treasure(Swallow.content(level, entity))));
			}
		}
		entities(null).forEach(entity -> found.add("" + Recovery.treasure(Swallow.save(level, entity))));
		found.sort(null);
		return found;
	}

	void close() {
		sweepBelow();
		wipe();
		level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(middle), 3);
	}

	void set(BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	BlockState air() {
		return Blocks.AIR.defaultBlockState();
	}
}
