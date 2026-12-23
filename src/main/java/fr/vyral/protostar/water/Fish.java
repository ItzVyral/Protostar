package fr.vyral.protostar.water;

import fr.vyral.protostar.network.Cluster;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.block.Blocks;

/** What lives in the water leaves it for the clean part. When there is none, it floats close to the surface, and does no more. */
final class Fish {
	private static final int INTERVAL = 40;
	private static final int TRIES = 12;
	private static final int REACH = 14;

	private Fish() {
	}

	static void flee(ServerLevel level, WaterAnimal fish) {
		if ((fish.tickCount + fish.getId()) % INTERVAL != 0) {
			return;
		}
		RandomSource random = fish.getRandom();
		BlockPos here = fish.blockPosition();
		for (int attempt = 0; attempt < TRIES; attempt++) {
			BlockPos there = here.offset(random.nextIntBetweenInclusive(-REACH, REACH), random.nextIntBetweenInclusive(-4, 1), random.nextIntBetweenInclusive(-REACH, REACH));
			if (Cluster.isPresent(level, there) && level.getBlockState(there).is(Blocks.WATER) && fish.getNavigation().moveTo(there.getX() + 0.5, there.getY() + 0.5, there.getZ() + 0.5, 1.6)) {
				return;
			}
		}
		fish.getNavigation().stop();
	}
}
