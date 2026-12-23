package fr.vyral.protostar.dome;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Which anchors carry a dome, in every level and on both sides: an invisible block finds there which walkway it belongs to. */
public final class Domes {
	private static final Map<Level, List<BlockPos>> ANCHORS = new ConcurrentHashMap<>();

	private Domes() {
	}

	/** Also called by the client, for its own level. */
	public static void know(Level level, List<BlockPos> anchors) {
		if (anchors.isEmpty()) {
			ANCHORS.remove(level);
		} else {
			ANCHORS.put(level, List.copyOf(anchors));
		}
	}

	/** The client leaves its worlds without a word: only the one it is in still counts. */
	public static void keepOnly(@Nullable Level current) {
		ANCHORS.keySet().removeIf(level -> level.isClientSide() && level != current);
	}

	public static List<BlockPos> in(Level level) {
		return ANCHORS.getOrDefault(level, List.of());
	}

	/** The anchor that a walkway belongs to, or null when nobody knows. */
	public static @Nullable BlockPos anchorOf(BlockGetter getter, BlockPos walkway) {
		if (!(getter instanceof Level level)) {
			return null;
		}
		for (BlockPos anchor : in(level)) {
			if (Math.abs(walkway.getX() - anchor.getX()) < 60 && Math.abs(walkway.getZ() - anchor.getZ()) < 60 && DomeWalk.isPlace(walkway.subtract(anchor))) {
				return anchor;
			}
		}
		return null;
	}
}
