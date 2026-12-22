package fr.vyral.protostar.multiblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** The loaded cores of every level, on both sides: how a wall finds the machine it belongs to. */
public final class CoreIndex {
	private static final Map<Level, List<MultiblockCore>> CORES = new ConcurrentHashMap<>();

	private CoreIndex() {
	}

	public static void initialize() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> appeared(blockEntity, level));
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> left(blockEntity, level));
		ServerLevelEvents.UNLOAD.register((server, level) -> CORES.remove(level));
	}

	/** Also called by the client, for its own levels. */
	public static void appeared(BlockEntity blockEntity, Level level) {
		if (blockEntity instanceof MultiblockCore core) {
			List<MultiblockCore> cores = CORES.computeIfAbsent(level, key -> new ArrayList<>());
			if (!cores.contains(core)) {
				cores.add(core);
			}
		}
	}

	public static void left(BlockEntity blockEntity, Level level) {
		if (blockEntity instanceof MultiblockCore core && CORES.containsKey(level)) {
			CORES.get(level).remove(core);
			if (CORES.get(level).isEmpty()) {
				CORES.remove(level);
			}
		}
	}

	/** The client leaves its worlds without a word: only the one it is in still counts. */
	public static void keepOnly(@Nullable Level current) {
		CORES.keySet().removeIf(level -> level.isClientSide() && level != current);
	}

	public static List<MultiblockCore> in(Level level) {
		return CORES.getOrDefault(level, List.of());
	}

	/** The core that a block belongs to. When two plans overlap, the finished one wins, then the closest one. */
	public static @Nullable MultiblockCore at(Level level, BlockPos pos) {
		MultiblockCore best = null;
		for (MultiblockCore core : in(level)) {
			Blueprint.Cell cell = core.blueprint().at(core.getBlockPos(), pos);
			if (cell != null && !cell.part().empty() && (best == null || better(core, best, pos))) {
				best = core;
			}
		}
		return best;
	}

	private static boolean better(MultiblockCore one, MultiblockCore other, BlockPos pos) {
		return one.isWhole() != other.isWhole() ? one.isWhole() : one.getBlockPos().distSqr(pos) < other.getBlockPos().distSqr(pos);
	}

	/** Tells every core around that one of its cells may have changed. */
	static void changed(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
		for (MultiblockCore core : List.copyOf(in(level))) {
			if (core.blueprint().at(core.getBlockPos(), pos) != null) {
				core.partChanged(level, pos);
			}
		}
	}
}
