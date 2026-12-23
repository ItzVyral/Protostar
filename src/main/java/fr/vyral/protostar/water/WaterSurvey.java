package fr.vyral.protostar.water;

import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a grille has around it: how much clean water shares its hydrogen, and which blocks would be spoiled, in order.
 *
 * @param clean   sources of clean water that it can reach
 * @param grilles how many share this water, itself included
 * @param next    the sources that would be spoiled, from the last to the first
 */
record WaterSurvey(int clean, int grilles, LongArrayList next) {
	/** A lake wider than this counts as endless. */
	static final int LIMIT = 6_000;
	/** Hydrogen goes up: the surface is spoiled long before the bottom. */
	private static final double DEPTH_WEIGHT = 5;
	private static final Direction[] SIDES = Direction.values();

	static boolean isWet(ServerLevel level, BlockPos grille) {
		for (Direction side : SIDES) {
			if (Cluster.isPresent(level, grille.relative(side)) && level.getFluidState(grille.relative(side)).is(FluidTags.WATER)) {
				return true;
			}
		}
		return false;
	}

	/** A natural source: never the water inside another block. */
	static boolean isClean(BlockState state) {
		return state.is(Blocks.WATER) && state.getValue(LiquidBlock.LEVEL) == 0;
	}

	static WaterSurvey of(ServerLevel level, BlockPos grille, int most) {
		LongArrayList reached = new LongArrayList();
		LongOpenHashSet seen = new LongOpenHashSet();
		LongOpenHashSet grilles = new LongOpenHashSet();
		LongArrayList sources = new LongArrayList();
		seen.add(grille.asLong());
		grilles.add(grille.asLong());
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int surface = Integer.MIN_VALUE;
		reached.add(grille.asLong());
		for (int index = 0; index < reached.size() && reached.size() < LIMIT; index++) {
			long from = reached.getLong(index);
			for (Direction side : SIDES) {
				long next = BlockPos.offset(from, side);
				if (!seen.add(next) || !Cluster.isPresent(level, pos.set(next))) {
					continue;
				}
				BlockState state = level.getBlockState(pos);
				if (state.is(ModBlocks.OUTFALL)) {
					grilles.add(next);
				} else if (state.getFluidState().is(FluidTags.WATER)) {
					reached.add(next);
					surface = Math.max(surface, pos.getY());
					if (isClean(state)) {
						sources.add(next);
					}
				}
			}
		}
		int top = surface;
		LongArrayList order = new LongArrayList(sources);
		order.unstableSort((first, second) -> Double.compare(cost(second, grille, top), cost(first, grille, top)));
		if (order.size() > most) {
			order.removeElements(0, order.size() - most);
		}
		return new WaterSurvey(sources.size(), grilles.size(), order);
	}

	private static double cost(long pos, BlockPos grille, int surface) {
		double x = BlockPos.getX(pos) - grille.getX();
		double z = BlockPos.getZ(pos) - grille.getZ();
		return Math.sqrt(x * x + z * z) + DEPTH_WEIGHT * (surface - BlockPos.getY(pos));
	}

	/** How much of this water is for this grille alone. */
	int share() {
		return clean / grilles;
	}
}
