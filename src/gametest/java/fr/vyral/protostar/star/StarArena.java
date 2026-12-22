package fr.vyral.protostar.star;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A place of its own for each star, far from the other tests: two stars must never stand close to each other. */
record StarArena(ServerLevel level, BlockPos anchor) {
	private static final AtomicInteger NEXT = new AtomicInteger();
	private static final int RADIUS = 3;

	/** @param awake whether the whole ring is there, or only the chunk of the anchor */
	static StarArena open(GameTestHelper helper, boolean awake) {
		set("starLimit", 64);
		ServerLevel level = helper.getLevel();
		int number = NEXT.getAndIncrement();
		BlockPos anchor = new BlockPos(6_008 + number % 8 * 240, 100, 6_008 + number / 8 * 240);
		ChunkPos chunk = ChunkPos.containing(anchor);
		if (awake) {
			level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, RADIUS);
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					level.getChunk(SectionPos.blockToSectionCoord(anchor.getX()) + x, SectionPos.blockToSectionCoord(anchor.getZ()) + z);
				}
			}
			sweep(level, anchor);
		} else {
			level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, 0);
			level.getChunk(anchor);
		}
		return new StarArena(level, anchor);
	}

	/** The world of the tests is kept from one run to the next: nothing may be left of the last star. */
	private static void sweep(ServerLevel level, BlockPos anchor) {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-24, -4, -24), anchor.offset(24, StarView.HEIGHT + 12, 24))) {
			if (!level.getBlockState(pos).isAir()) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		StarIndex.remove(level, anchor);
	}

	static void set(String setting, Object value) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField(setting);
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), value);
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	/** Every block of the ring, with an ampoule in each head. */
	StarAnchorBlockEntity ring() {
		for (Blueprint.Cell cell : RingBlueprint.PLAN.cells()) {
			BlockState state = cell.part().options().getFirst().defaultBlockState();
			level.setBlock(anchor.offset(cell.offset()), state.trySetValue(PylonHeadBlock.PRIMED, true), Block.UPDATE_ALL);
		}
		return core();
	}

	StarAnchorBlockEntity core() {
		return (StarAnchorBlockEntity) level.getBlockEntity(anchor);
	}

	/** Stone under the ring. */
	void ground() {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-20, -1, -20), anchor.offset(20, -1, 20))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	ServerPlayer witness(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(anchor.getX() + 6.5, anchor.getY(), anchor.getZ() + 6.5);
		return player;
	}

	void leave(ServerPlayer player) {
		level.getServer().getPlayerList().remove(player);
	}

	void close() {
		StarIndex.remove(level, anchor);
		level.setBlock(anchor, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		StarIndex.remove(level, anchor);
		if (level.hasChunkAt(anchor.offset(20, 0, 20))) {
			sweep(level, anchor);
		}
		ChunkPos chunk = ChunkPos.containing(anchor);
		level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, RADIUS);
		level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, chunk, 0);
	}

}
