package fr.vyral.protostar.fluid;

import fr.vyral.protostar.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;

/** Water with hydrogen in it. One swims in it as in any water, but it stays where it was made: it never flows, nor spreads. */
public final class ContaminatedFluid extends FlowingFluid {
	public ContaminatedFluid(Properties properties) {
		super(properties);
	}

	@Override
	public void tick(ServerLevel level, BlockPos pos, BlockState block, FluidState fluid) {
	}

	@Override
	protected boolean canConvertToSource(ServerLevel level) {
		return false;
	}

	@Override
	protected void entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects) {
		effects.apply(InsideBlockEffectType.EXTINGUISH);
	}

	@Override
	protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other, Direction direction) {
		return false;
	}

	@Override
	protected int getSlopeFindDistance(LevelReader level) {
		return 0;
	}

	@Override
	protected int getDropOff(LevelReader level) {
		return 8;
	}

	@Override
	public int getTickDelay(LevelReader level) {
		return 5;
	}

	@Override
	protected BlockState createLegacyBlock(FluidState state) {
		return ModBlocks.CONTAMINATED_WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
	}
}
