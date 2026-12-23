package fr.vyral.protostar.star;

import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.gadget.StellarSuit;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModEntities;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A drop of living fire that a star has lost. It floats down slowly, burns those who touch it, turns red as it cools, then
 * crumbles. An empty ampoule keeps it for good.
 */
public final class StarDropEntity extends Entity {
	/** When it will be cold, in the time of the game: the clients see by themselves how much is left. */
	private static final EntityDataAccessor<Long> COLD_AT = SynchedEntityData.defineId(StarDropEntity.class, EntityDataSerializers.LONG);
	private static final EntityDataAccessor<Boolean> HANDLED = SynchedEntityData.defineId(StarDropEntity.class, EntityDataSerializers.BOOLEAN);
	/** How long it stays hot, in ticks. */
	public static final int LIFE = 900;
	private static final float BURN = 2;
	private static final float BURST = 6;
	private static final float BURST_FIRE = 4;

	/** Only used by the client: where it has just been, for its tail. */
	public static final int TAIL = 12;
	private final Vec3[] tail = new Vec3[TAIL];

	/** The anchor of the giant that threw it, which is happy to see it picked up. */
	private @Nullable BlockPos giant;

	public StarDropEntity(EntityType<? extends StarDropEntity> type, Level level) {
		super(type, level);
	}

	/** Lets a drop go. Returns null when the world does not want it. */
	public static StarDropEntity launch(ServerLevel level, Vec3 from, Vec3 speed) {
		StarDropEntity drop = new StarDropEntity(ModEntities.STAR_DROP, level);
		drop.snapTo(from.x, from.y, from.z);
		drop.setDeltaMovement(speed);
		drop.reheat();
		return level.addFreshEntity(drop) ? drop : null;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(COLD_AT, 0L);
		builder.define(HANDLED, false);
	}

	/** White hot again: it was just born, or a plasma warmed it up. */
	public void reheat() {
		entityData.set(COLD_AT, level().getGameTime() + LIFE);
	}

	/** From 1 when it has just left its star, to 0 when it crumbles. */
	public float warmth(float partialTick) {
		return Math.clamp((entityData.get(COLD_AT) - level().getGameTime() - partialTick) / LIFE, 0F, 1F);
	}

	/** Somebody has carried it: its star may have it back. Before, it would eat it at birth. */
	public boolean wasHandled() {
		return entityData.get(HANDLED);
	}

	public void setHandled() {
		entityData.set(HANDLED, true);
	}

	// ---- Movement

	@Override
	protected double getDefaultGravity() {
		return Eruption.GRAVITY;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 2);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			interpolationHandler.interpolate();
			System.arraycopy(tail, 0, tail, 1, TAIL - 1);
			tail[0] = position();
			return;
		}
		if (warmth(0) <= 0) {
			crumble(level);
			return;
		}
		boolean held = GravityGlove.isHeld(this);
		if (held && !wasHandled()) {
			setHandled();
		}
		applyGravity();
		if (isInWater()) {
			// It boils the water so fast that it dances on top of it.
			setDeltaMovement(getDeltaMovement().multiply(0.9, 0.8, 0.9).add(0, 0.05, 0));
			if (tickCount % 5 == 0) {
				level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.4, getZ(), 2, 0.15, 0.05, 0.15, 0.02);
			}
		}
		Vec3 before = getDeltaMovement();
		move(MoverType.SELF, before);
		if (!held) {
			Vec3 after = getDeltaMovement();
			double bounce = verticalCollisionBelow && before.y < -0.12 ? before.y * -0.35 : onGround() ? 0 : after.y * Eruption.DRAG;
			double friction = onGround() ? 0.7 : Eruption.DRAG;
			setDeltaMovement(after.x * friction, bounce, after.z * friction);
		}
		touch(level);
	}

	private void crumble(ServerLevel level) {
		level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.25, getZ(), 6, 0.12, 0.12, 0.12, 0.01);
		level.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.25, getZ(), 12, 0.2, 0.2, 0.2, 0);
		sound(level, ModSounds.STAR_DROP_COLD, 0.6F, 1);
		discard();
	}

	// ---- Who touches it

	/** Hot enough to hurt, never enough to kill by mistake: only monsters may die of it. */
	private void touch(ServerLevel level) {
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.05), LivingEntity::isAlive)) {
			if (victim.isSpectator() || victim instanceof OwnableEntity pet && pet.getOwnerReference() != null || victim instanceof Player player && (GravityGlove.heldBy(player) == this || StellarSuit.wearsAny(player))) {
				continue;
			}
			float damage = victim instanceof Enemy ? BURN : Math.min(BURN, victim.getHealth() - 1);
			if (damage > 0) {
				victim.hurtServer(level, PlasmaAccident.damage(level, null), damage);
			}
		}
	}

	/** Hurts and sets on fire, or neither: whoever may not be hurt does not burn. The fire comes first, so that a cow is already cooked. */
	public static void scorch(ServerLevel level, LivingEntity victim, DamageSource source, float damage, float seconds) {
		int before = victim.getRemainingFireTicks();
		victim.igniteForSeconds(seconds);
		if (!victim.hurtServer(level, source, damage)) {
			victim.setRemainingFireTicks(before);
		}
	}

	/** Thrown at somebody, it splashes. */
	public void burst(ServerLevel level, LivingEntity victim, DamageSource source) {
		if (isRemoved()) {
			return;
		}
		scorch(level, victim, source, BURST, BURST_FIRE);
		level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.25, getZ(), 12, 0.2, 0.2, 0.2, 0);
		level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.25, getZ(), 30, 0.2, 0.2, 0.2, 0.12);
		sound(level, ModSounds.STAR_FLARE, 0.8F, 1.5F);
		discard();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** A little wider than what is drawn: it moves, and an ampoule is small. */
	@Override
	public float getPickRadius() {
		return 0.2F;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(ModItems.EMPTY_AMPOULE)) {
			return super.interact(player, hand, location);
		}
		if (player instanceof ServerPlayer serverPlayer) {
			bottle(serverPlayer, stack);
		}
		return InteractionResult.SUCCESS;
	}

	/** One drop, one ampoule: whoever comes second finds nothing. */
	public boolean bottle(ServerPlayer player, ItemStack empty) {
		if (isRemoved() || empty.isEmpty()) {
			return false;
		}
		discard();
		empty.consume(1, player);
		player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.STAR_AMPOULE), Prediction.SERVER_ONLY);
		caught(player.level());
		ModCriteria.MACHINE_EVENT.trigger(player, "drop_bottled");
		return true;
	}

	public void setGiant(BlockPos anchor) {
		giant = anchor.immutable();
	}

	/** The light and the noise of a drop that goes into its bottle. */
	public void caught(ServerLevel level) {
		if (giant != null && Cluster.isPresent(level, giant) && level.getBlockEntity(giant) instanceof StarAnchorBlockEntity anchor) {
			anchor.harvested();
			anchor.honour(level, "drop_harvested");
		}
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.25, getZ(), 14, 0.15, 0.15, 0.15, 0.15);
		sound(level, ModSounds.STAR_DROP_CAUGHT, 0.9F, 1);
	}

	private void sound(ServerLevel level, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, pitch * (0.95F + random.nextFloat() * 0.1F));
	}

	/** The last places it went through, the newest first. May hold nulls when it has just appeared. */
	public Vec3[] tail() {
		return tail;
	}

	// ---- What a drop of fire does not fear

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean displayFireAnimation() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected Entity.MovementEmission getMovementEmission() {
		return Entity.MovementEmission.NONE;
	}

	// ---- Saving. What is left of its heat, and not when it ends: the world may sleep in between.

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("heat", (int) Math.clamp(entityData.get(COLD_AT) - level().getGameTime(), 0, LIFE));
		output.putBoolean("handled", wasHandled());
		output.storeNullable("giant", BlockPos.CODEC, giant);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(COLD_AT, level().getGameTime() + Math.clamp(input.getIntOr("heat", LIFE), 0, LIFE));
		entityData.set(HANDLED, input.getBooleanOr("handled", false));
		giant = input.read("giant", BlockPos.CODEC).orElse(null);
	}
}
