package fr.vyral.protostar.water;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BubbleColumnUpParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A block of water that a grille has filled with hydrogen. {@link Slicks} remembers when it must be clean again. */
public final class ContaminatedWaterBlock extends LiquidBlock {
	/** The bubbles that go up take with them whoever swims there. */
	private static final double LIFT = 0.045;
	private static final double FASTEST_LIFT = 0.35;
	/** Poured from a bucket, or forgotten by its lake: it becomes clean in about three days too, one block at a time. */
	private static final int FORGOTTEN_ODDS = 50;

	public ContaminatedWaterBlock(FlowingFluid fluid, Properties properties) {
		super(fluid, properties);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return true;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (random.nextInt(FORGOTTEN_ODDS) == 0 && !Slicks.of(level).knows(pos)) {
			level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
		if (level instanceof ServerLevel serverLevel && Sparks.touchesFlame(serverLevel, pos)) {
			Sparks.light(serverLevel, pos);
		}
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		super.onPlace(state, level, pos, oldState, movedByPiston);
		if (level instanceof ServerLevel serverLevel && Sparks.touchesFlame(serverLevel, pos)) {
			Sparks.light(serverLevel, pos);
		}
	}

	/** Pumped, taken in a bucket or drunk by a sponge: the lake must forget it. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		Slicks.of(level).forget(pos);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (level instanceof ServerLevel serverLevel && entity.isOnFire()) {
			Sparks.light(serverLevel, pos);
		}
		if (!pos.equals(entity.blockPosition())) {
			return;
		}
		if (entity.canSimulateMovement() && !entity.isShiftKeyDown()) {
			Vec3 movement = entity.getDeltaMovement();
			if (movement.y < FASTEST_LIFT) {
				entity.setDeltaMovement(movement.x, Math.min(FASTEST_LIFT, movement.y + LIFT), movement.z);
			}
		}
		if (level instanceof ServerLevel serverLevel && entity instanceof LivingEntity swimmer) {
			if (swimmer.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && swimmer.getAirSupply() > 0 && isLosingAir(swimmer)) {
				swimmer.setAirSupply(swimmer.getAirSupply() - 1);
			}
			if (swimmer instanceof WaterAnimal fish) {
				Fish.flee(serverLevel, fish);
			}
		}
	}

	private static boolean isLosingAir(LivingEntity swimmer) {
		return swimmer.getAirSupply() < swimmer.getMaxAirSupply() && !swimmer.canBreatheUnderwater() && !net.minecraft.world.effect.MobEffectUtil.hasWaterBreathing(swimmer);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		super.animateTick(state, level, pos, random);
		boolean surface = level.getBlockState(pos.above()).isAir();
		if (random.nextInt(surface ? 5 : 3) == 0) {
			if (surface) {
				level.addParticle(ParticleTypes.BUBBLE_POP, pos.getX() + random.nextDouble(), pos.getY() + 0.92, pos.getZ() + random.nextDouble(), 0, 0.01, 0);
			} else {
				level.addParticle(BubbleColumnUpParticleOptions.HALF_POP, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), 0, 0.06, 0);
			}
		}
		if (surface && random.nextInt(120) == 0) {
			level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.BLOCKS, 0.4F, 0.5F + random.nextFloat() * 0.3F, false);
		}
	}
}
