package fr.vyral.protostar.star;

import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/** A golden star over its ring, for the tests of the gadgets that need one. */
public final class StellarBridge {
	private final StarArena arena;
	public final StarAnchorBlockEntity anchor;

	public StellarBridge(GameTestHelper helper, StarStage stage) {
		arena = StarArena.open(helper, true);
		anchor = arena.ring();
		anchor.fillUp();
		StarState star = anchor.bear(arena.level());
		star.set(80, 11_000, 1);
		star.become(stage);
	}

	public ServerLevel level() {
		return arena.level();
	}

	public BlockPos pos() {
		return arena.anchor();
	}

	public StarLink link() {
		return StarLink.to(level(), StarIndex.of(level()).at(pos()));
	}

	public void close() {
		arena.close();
	}
}
