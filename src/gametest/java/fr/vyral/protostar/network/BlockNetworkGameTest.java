package fr.vyral.protostar.network;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The search for machines around a network, without any real machine. */
public class BlockNetworkGameTest {
	private static final int MEMBERS = 12;

	/** Every stone above a member is a machine, once it has been announced. */
	private static final class Probe extends BlockNetwork<BlockPos, Boolean> {
		private final Set<BlockPos> announced = new HashSet<>();
		private Runnable whileSearching = () -> {
		};

		private Probe(ServerLevel level) {
			super(level, false);
		}

		@Override
		protected boolean isMember(BlockState state) {
			return false;
		}

		@Override
		protected BlockPos find(BlockPos pos, BlockState state, Direction side) {
			Runnable event = whileSearching;
			whileSearching = () -> {
			};
			event.run();
			return announced.contains(pos) ? pos.immutable() : null;
		}

		@Override
		protected boolean takes(BlockPos storage) {
			return true;
		}

		@Override
		protected boolean gives(BlockPos storage) {
			return false;
		}

		@Override
		protected Boolean work() {
			return false;
		}

		@Override
		protected BlockState paint(BlockState state, Boolean look) {
			return state;
		}
	}

	/** Looking at a block can load a chunk, whose machines announce themselves in the middle of the search. */
	@GameTest
	public void machinesAnnouncedDuringTheSearchAreNotForgotten(GameTestHelper helper) {
		Probe network = new Probe(helper.getLevel());
		BlockPos[] machines = new BlockPos[MEMBERS];
		for (int index = 0; index < MEMBERS; index++) {
			BlockPos member = new BlockPos(index % 4 * 2, 1 + index / 4 * 2, 0);
			helper.setBlock(member.above(), Blocks.STONE);
			machines[index] = helper.absolutePos(member.above());
			network.add(machines[index].below().asLong(), null);
		}
		network.tick();
		helper.assertValueEqual(0, network.endpoints().size(), "machines before any is announced");

		network.whileSearching = () -> {
			for (BlockPos machine : machines) {
				network.announced.add(machine);
				network.neighbourChanged(machine.below().asLong());
			}
		};
		network.neighbourChanged(machines[0].below().asLong());
		network.tick();
		network.tick();
		helper.assertValueEqual(MEMBERS, network.endpoints().size(), "machines found");
		helper.succeed();
	}
}
