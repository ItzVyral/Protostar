package fr.vyral.protostar.test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Protected places for the tests, checked by the game wherever it checks the protection of the spawn. */
public final class TestProtection {
	private static final Map<BoundingBox, Set<UUID>> ZONES = new ConcurrentHashMap<>();

	private TestProtection() {
	}

	/** Only these players may touch what is between the two corners. */
	public static BoundingBox protect(BlockPos from, BlockPos to, UUID... allowed) {
		BoundingBox zone = BoundingBox.fromCorners(from, to);
		ZONES.put(zone, Set.of(allowed));
		return zone;
	}

	public static void open(BoundingBox zone) {
		ZONES.remove(zone);
	}

	public static boolean forbids(BlockPos pos, UUID player) {
		return ZONES.entrySet().stream().anyMatch(zone -> zone.getKey().isInside(pos) && !zone.getValue().contains(player));
	}
}
