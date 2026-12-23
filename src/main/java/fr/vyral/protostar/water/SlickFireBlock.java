package fr.vyral.protostar.water;

import fr.vyral.protostar.plasma.PlasmaAccident;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The flames over a burning lake: tall and white at the front of the wave, then lower and lower. They go out by themselves, and light nothing else. */
public final class SlickFireBlock extends Block {
	/** 0 at the front, 1 behind it, 2 when it dies. */
	public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 2);
	private static final int[] STAGE_TICKS = {12, 30, 20};
	static final int LIFETIME = STAGE_TICKS[0] + STAGE_TICKS[1] + STAGE_TICKS[2];
	private static final float DAMAGE = 3;
	private static final float SECONDS_ON_FIRE = 3;

	public SlickFireBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(AGE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AGE);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		level.scheduleTick(pos, this, STAGE_TICKS[state.getValue(AGE)]);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		int age = state.getValue(AGE);
		if (age == STAGE_TICKS.length - 1) {
			level.removeBlock(pos, false);
		} else {
			level.setBlock(pos, state.setValue(AGE, age + 1), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			level.scheduleTick(pos, this, STAGE_TICKS[age + 1]);
		}
	}

	/** It burns whoever is on the water, but an accident never takes the last heart of a player. */
	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof LivingEntity victim) || victim.fireImmune()) {
			return;
		}
		if (victim instanceof Player) {
			fr.vyral.protostar.star.Survivors.protect(serverLevel, victim, 100);
		}
		victim.igniteForSeconds(SECONDS_ON_FIRE);
		float damage = victim instanceof Player ? Math.min(DAMAGE, victim.getHealth() - 1) : DAMAGE;
		if (damage > 0) {
			victim.hurtServer(serverLevel, PlasmaAccident.damage(serverLevel, null), damage);
		}
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(30) == 0) {
			level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1 + random.nextFloat(), 0.5F + random.nextFloat() * 0.5F, false);
		}
		if (random.nextInt(6) == 0) {
			level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 1 + random.nextDouble() * 0.5, pos.getZ() + random.nextDouble(), 0, 0.03, 0);
		}
	}
}
