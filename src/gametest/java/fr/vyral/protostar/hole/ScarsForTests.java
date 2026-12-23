package fr.vyral.protostar.hole;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** A scar without the hole that should have left it, for the pictures. */
public final class ScarsForTests {
	private ScarsForTests() {
	}

	public static void cut(ServerLevel level, BlockPos foot) {
		Scars.cut(level, UUID.randomUUID(), foot);
	}
}
