package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModFluids;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * Lowers a hose until it touches a liquid, then drinks one bucket after the other.
 * Water that renews itself is never used up. Anything else is taken block by block, the farthest first: a spoiled water too,
 * and that cleans the lake.
 */
public final class HosePumpBlockEntity extends PoweredMachineBlockEntity {
	public static final int MAX_DEPTH = 32;
	private static final int ENERGY_USE = 20;
	private static final int LOWERING_TICKS = 8;
	/** Ticks for one bucket at full speed. */
	private static final int BUCKET_TICKS = 40;
	/** A search never looks at more blocks than this, however big the lake is. */
	private static final int SEARCH_LIMIT = 256;

	private float depth;
	private float progress;

	public HosePumpBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.HOSE_PUMP, MachineKind.HOSE_PUMP, pos, state, 60, 60);
	}

	@Override
	protected void work(ServerLevel level) {
		int reached = (int) depth;
		BlockPos tip = worldPosition.below(reached + 1);
		FluidState liquid = level.getFluidState(tip);
		if (reached > 0 && !hoseIsFree(level, reached)) {
			depth = 0;
			progress = 0;
			return;
		}
		if (liquid.isEmpty()) {
			progress = 0;
			if (reached >= MAX_DEPTH || tip.getY() < level.getMinY() || !passable(level, tip)) {
				coast();
				report(MachineStatus.NOTHING_TO_PUMP, 0);
				return;
			}
			drive(ENERGY_USE);
			depth = Math.min(MAX_DEPTH, depth + pace() / LOWERING_TICKS);
			if (momentum < 0.05F) {
				reportDriving();
			} else {
				report(MachineStatus.LOWERING, (int) depth);
			}
			return;
		}
		depth = reached;
		FluidVariant fluid = FluidVariant.of(still(liquid));
		MachineTank tank = tanks.getFirst();
		if (!tank.isResourceBlank() && !tank.variant.equals(fluid) || tank.room() < FluidConstants.BUCKET) {
			coast();
			report(MachineStatus.OUTPUT_FULL, 0);
			return;
		}
		drive(ENERGY_USE);
		progress += pace() / BUCKET_TICKS;
		if (progress >= 1) {
			progress = 0;
			BlockPos source = findSource(level, tip, liquid);
			if (source == null) {
				report(MachineStatus.NOTHING_TO_PUMP, 0);
				return;
			}
			if (!renewsItself(level, source, liquid)) {
				level.setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
			tank.produce(fluid, FluidConstants.BUCKET);
			celebrate(level, "first_pumped");
		}
		if (fluid.isOf(ModFluids.CONTAMINATED_WATER) && momentum > 0.05F) {
			report(MachineStatus.PUMPING_SPOILED, 0);
		} else {
			reportDriving();
		}
	}

	private boolean hoseIsFree(ServerLevel level, int length) {
		for (int below = 1; below <= length; below++) {
			if (!passable(level, worldPosition.below(below))) {
				return false;
			}
		}
		return true;
	}

	private static boolean passable(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && (state.getFluidState().isEmpty() || state.getBlock() instanceof LiquidBlock);
	}

	/** Flowing water and still water are the same liquid. */
	private static Fluid still(FluidState state) {
		return state.getType() instanceof FlowingFluid flowing ? flowing.getSource().getType() : state.getType();
	}

	/** The usual rule of the game: water with two sources beside it comes back by itself. */
	private static boolean renewsItself(ServerLevel level, BlockPos pos, FluidState liquid) {
		if (!liquid.is(Fluids.WATER)) {
			return false;
		}
		int sources = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			FluidState beside = level.getFluidState(pos.relative(side));
			if (beside.isSource() && beside.is(net.minecraft.tags.FluidTags.WATER)) {
				sources++;
			}
		}
		return sources >= 2;
	}

	/** The farthest source of the pool, so that a lake empties from its shores and the hose never dries first. */
	private static @Nullable BlockPos findSource(ServerLevel level, BlockPos tip, FluidState liquid) {
		if (liquid.isSource() && renewsItself(level, tip, liquid)) {
			return tip;
		}
		// A spoiled water is looked for through the clean one: its patches do not always touch each other.
		boolean spoiled = liquid.is(ModFluids.CONTAMINATED_WATER);
		Queue<BlockPos> queue = new ArrayDeque<>();
		Set<BlockPos> seen = new HashSet<>();
		queue.add(tip);
		seen.add(tip);
		BlockPos farthest = null;
		while (!queue.isEmpty() && seen.size() < SEARCH_LIMIT) {
			BlockPos pos = queue.remove();
			if (level.getFluidState(pos).isSource() && still(level.getFluidState(pos)) == still(liquid) && level.getBlockState(pos).getBlock() instanceof LiquidBlock) {
				farthest = pos;
			}
			for (Direction side : Direction.values()) {
				BlockPos next = pos.relative(side);
				if (side != Direction.UP && level.isLoaded(next) && (still(level.getFluidState(next)) == still(liquid) || spoiled && level.getFluidState(next).is(Fluids.WATER)) && seen.add(next)) {
					queue.add(next);
				}
			}
		}
		return farthest;
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	/** The length of the hose, for the animation. */
	@Override
	protected float detail() {
		return depth;
	}

	@Override
	protected float[] progress() {
		return new float[] {progress};
	}

	@Override
	protected float[] saveWork() {
		return new float[] {momentum, progress, depth};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		progress = work[1];
		depth = Math.clamp(work[2], 0F, (float) MAX_DEPTH);
	}
}
