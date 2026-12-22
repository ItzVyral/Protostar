package fr.vyral.protostar.gadget;

import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.StarDropEntity;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

/** Something flying out of a glove: hurts whoever it runs into, and itself against the walls. */
final class ThrownThing {
	private static final int MAX_AGE = 100;
	private static final double SLOW = 0.3;
	private static final double HARD_HIT = 0.6;

	private final Entity thing;
	private final ServerPlayer thrower;
	private final double mass;
	private final Set<Entity> hit = new HashSet<>();
	private Vec3 lastPosition;
	private double lastSpeed;
	private int age;
	private int slowFor;

	ThrownThing(Entity thing, ServerPlayer thrower, double mass) {
		this.thing = thing;
		this.thrower = thrower;
		this.mass = mass;
		this.lastPosition = thing.position();
		this.lastSpeed = thing.getDeltaMovement().length();
	}

	boolean is(Entity entity) {
		return thing == entity;
	}

	/** Returns false once it has landed. */
	boolean tick() {
		if (thing.isRemoved() || ++age > MAX_AGE || !(thing.level() instanceof ServerLevel level)) {
			return false;
		}
		Vec3 path = thing.position().subtract(lastPosition);
		double speed = Math.max(path.length(), 0.01);
		strike(level, path, Math.max(speed, lastSpeed));
		if (thing.isRemoved()) {
			return false;
		}
		if ((thing.horizontalCollision || thing.verticalCollision) && lastSpeed > HARD_HIT) {
			crash(level, lastSpeed);
		}
		lastPosition = thing.position();
		lastSpeed = thing.getDeltaMovement().length();
		slowFor = lastSpeed < SLOW ? slowFor + 1 : 0;
		return slowFor < 4;
	}

	private void strike(ServerLevel level, Vec3 path, double speed) {
		if (speed < SLOW) {
			return;
		}
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, thing.getBoundingBox().expandTowards(path.reverse()).inflate(0.2))) {
			if (victim == thing || victim == thrower || !victim.isAlive() || victim.isSpectator() || !hit.add(victim)) {
				continue;
			}
			DamageSource source = level.damageSources().thrown(thing, thrower);
			if (thing instanceof StarDropEntity drop) {
				drop.burst(level, victim, source);
				ModCriteria.MACHINE_EVENT.trigger(thrower, "drop_thrown");
				return;
			}
			if (victim.hurtServer(level, source, (float) Math.clamp(speed * 8 * mass, 1, 20))) {
				Vec3 push = path.normalize().scale(Math.min(1.4, speed * mass * 0.6));
				victim.push(push.x, 0.25 + Math.max(0, push.y), push.z);
				if (thing instanceof LivingEntity body) {
					body.hurtServer(level, source, (float) Math.clamp(speed * 4, 1, 8));
				}
				thing.setDeltaMovement(thing.getDeltaMovement().scale(0.5));
				thing.needsSync = true;
				crash(level, speed);
				ModCriteria.MACHINE_EVENT.trigger(thrower, "thing_hit");
			}
		}
	}

	private void crash(ServerLevel level, double speed) {
		if (thing instanceof LiftedBlockEntity block) {
			block.crash(level, speed);
		} else {
			level.sendParticles(ParticleTypes.CLOUD, thing.getX(), thing.getY() + thing.getBbHeight() / 2, thing.getZ(), 8, 0.2, 0.2, 0.2, 0.05);
			level.playSound(null, thing.blockPosition(), ModSounds.GLOVE_IMPACT, SoundSource.NEUTRAL, (float) Math.min(1, 0.25 + speed * 0.4 * mass), 1.1F);
		}
		if (thing.horizontalCollision && thing instanceof LivingEntity body) {
			body.hurtServer(level, level.damageSources().flyIntoWall(), (float) Math.clamp(speed * 4, 1, 10));
		}
		// Still a creeper, and now an angry one.
		if (thing instanceof Creeper creeper) {
			creeper.ignite();
		}
		lastSpeed = 0;
	}
}
