package fr.vyral.protostar.star;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;

/** Where the eight pylons stand around their anchor. */
public final class Pylons {
	public static final int COUNT = 8;
	/** From the foot to the head, both included. */
	public static final int HEIGHT = 9;
	/** Around the anchor in the order of the clock, starting in the north: the order in which they light up. */
	public static final List<Vec3i> FEET = List.of(new Vec3i(0, 0, -16), new Vec3i(11, 0, -11), new Vec3i(16, 0, 0), new Vec3i(11, 0, 11),
			new Vec3i(0, 0, 16), new Vec3i(-11, 0, 11), new Vec3i(-16, 0, 0), new Vec3i(-11, 0, -11));

	private Pylons() {
	}

	public static BlockPos head(BlockPos anchor, int pylon) {
		return anchor.offset(FEET.get(pylon)).above(HEIGHT - 1);
	}

	/** The point of a head where its light comes out. */
	public static Vec3 tip(BlockPos anchor, int pylon) {
		return Vec3.atCenterOf(head(anchor, pylon)).add(0, 0.55, 0);
	}
}
