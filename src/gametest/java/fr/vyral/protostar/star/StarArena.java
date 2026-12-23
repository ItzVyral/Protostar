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
public record StarArena(ServerLevel level, BlockPos anchor) {
	private static final AtomicInteger NEXT = new AtomicInteger();
	private static final int RADIUS = 6;
	/** Wide enough for the biggest crater of the tests. */
	public static final int LAND = 56;
	/** Further than anything can be thrown. */
	public static final int APRON = 100;
	private static final int WIDE_RADIUS = 8;

	/** @param awake whether the whole ring is there, or only the chunk of the anchor */
	public static StarArena open(GameTestHelper helper, boolean awake) {
		set("starLimit", 64);
		ServerLevel level = helper.getLevel();
		int number = NEXT.getAndIncrement();
		BlockPos anchor = new BlockPos(6_008 + number % 8 * 512, 100, 6_008 + number / 8 * 512);
		ChunkPos chunk = ChunkPos.containing(anchor);
		if (awake) {
			level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, chunk, RADIUS);
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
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

	public static void set(String setting, Object value) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField(setting);
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), value);
		} catch (ReflectiveOperationException exception) {
			throw new AssertionError(exception);
		}
	}

	/** Every block of the ring, with an ampoule in each head. */
	public StarAnchorBlockEntity ring() {
		for (Blueprint.Cell cell : RingBlueprint.PLAN.cells()) {
			BlockState state = cell.part().options().getFirst().defaultBlockState();
			level.setBlock(anchor.offset(cell.offset()), state.trySetValue(PylonHeadBlock.PRIMED, true), Block.UPDATE_ALL);
		}
		return core();
	}

	public StarAnchorBlockEntity core() {
		return (StarAnchorBlockEntity) level.getBlockEntity(anchor);
	}

	/** Stone under the ring. */
	public void ground() {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-20, -1, -20), anchor.offset(20, -1, 20))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	/** A floor all around the land, to catch everything that flies away. */
	public void apron() {
		ChunkPos middle = ChunkPos.containing(anchor);
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, middle, WIDE_RADIUS);
		for (int x = -7; x <= 7; x++) {
			for (int z = -7; z <= 7; z++) {
				level.getChunk(SectionPos.blockToSectionCoord(anchor.getX()) + x, SectionPos.blockToSectionCoord(anchor.getZ()) + z);
			}
		}
		edge(Blocks.GLASS.defaultBlockState());
	}

	public void removeApron() {
		edge(Blocks.AIR.defaultBlockState());
		level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(anchor), WIDE_RADIUS);
	}

	/** The floor beyond the land, and nothing on it. */
	private void edge(BlockState floor) {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-APRON, -1, -APRON), anchor.offset(APRON, 8, APRON))) {
			if (Math.max(Math.abs(pos.getX() - anchor.getX()), Math.abs(pos.getZ() - anchor.getZ())) > LAND) {
				BlockState wanted = pos.getY() < anchor.getY() ? floor : Blocks.AIR.defaultBlockState();
				if (level.getBlockState(pos) != wanted) {
					level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				}
			}
		}
	}

	/** A thick piece of land, for the holes. Its top is at the feet of the anchor. */
	public void land(int depth) {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-LAND, -depth, -LAND), anchor.offset(LAND, -1, LAND))) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	public void removeLand(int depth) {
		for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-LAND, -depth, -LAND), anchor.offset(LAND, 6, LAND))) {
			if (!level.getBlockState(pos).isAir()) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
			}
		}
	}

	/** The last picture of a star over this anchor, with its danger or without. */
	public StarView last(StarStage stage, float mass, boolean digs) {
		float reach = digs ? (float) StarFury.of(stage, StarBalance.radius(stage, mass)).reach() : 0;
		return new StarView(anchor, "", stage, mass, 7_000, 0, StarPhase.COLLAPSING, level.getGameTime(), 4_242 + (int) mass, StarView.ALL_PYLONS, 0, false, reach);
	}

	public ServerPlayer witness(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(anchor.getX() + 6.5, anchor.getY(), anchor.getZ() + 6.5);
		return player;
	}

	public void leave(ServerPlayer player) {
		level.getServer().getPlayerList().remove(player);
	}

	public void close() {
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
