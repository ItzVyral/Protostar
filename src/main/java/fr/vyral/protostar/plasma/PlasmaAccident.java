package fr.vyral.protostar.plasma;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModDamageTypes;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What happens when the magnets let go: a flash, a push, and a few panes in the sky. Spectacular, and nothing is lost. */
public final class PlasmaAccident {
	private static final double WAVE_RANGE = 7;
	/** Three hearts at most, and never the last one. */
	private static final float WORST_DAMAGE = 6;
	private static final int FLYING_PANES = 4;

	private PlasmaAccident() {
	}

	public static DamageSource damage(ServerLevel level, @Nullable Entity cause) {
		return level.damageSources().source(ModDamageTypes.PLASMA, cause);
	}

	/** The accident itself, around the core. */
	public static void burst(ServerLevel level, BlockPos core) {
		Vec3 center = Vec3.atCenterOf(core);
		level.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.5, center.z, 60, 0.6, 0.3, 0.6, 0.35);
		level.sendParticles(ParticleTypes.LAVA, center.x, center.y + 1.5, center.z, 24, 0.8, 0.2, 0.8, 0);
		ring(level, center);
		level.playSound(null, core, ModSounds.BURST, SoundSource.BLOCKS, 3, 1);
		push(level, center);
		throwPanes(level, core);
	}

	/** Hydrogen and oxygen that were waiting for a spark. Smaller, and all pink: the clients draw the ball of fire. */
	public static void gasBlast(ServerLevel level, Vec3 center) {
		level.sendParticles(ParticleTypes.LAVA, center.x, center.y + 0.5, center.z, 20, 0.5, 0.3, 0.5, 0);
		level.sendParticles(ParticleTypes.CLOUD, center.x, center.y + 0.3, center.z, 30, 0.4, 0.3, 0.4, 0.25);
		level.playSound(null, BlockPos.containing(center), ModSounds.GAS_BLAST, SoundSource.BLOCKS, 4, 1);
		push(level, center);
	}

	/** A ring of smoke that opens at the height of the window. */
	private static void ring(ServerLevel level, Vec3 center) {
		for (int step = 0; step < 48; step++) {
			double angle = Math.PI * 2 * step / 48;
			double x = Math.cos(angle);
			double z = Math.sin(angle);
			level.sendParticles(ParticleTypes.CLOUD, center.x + x * 2.8, center.y, center.z + z * 2.8, 0, x, 0.05, z, 0.55);
		}
	}

	private static void push(ServerLevel level, Vec3 center) {
		for (Entity entity : level.getEntities((Entity) null, new AABB(center, center).inflate(WAVE_RANGE))) {
			double distance = entity.position().distanceTo(center);
			// For the game, whatever pushes a frame or a painting tears it off its wall.
			if (distance > WAVE_RANGE || entity instanceof BlockAttachedEntity || entity.isSpectator() || entity instanceof Player player && player.getAbilities().flying && player.isCreative()) {
				continue;
			}
			double strength = 1 - distance / WAVE_RANGE;
			Vec3 away = entity.position().subtract(center).multiply(1, 0, 1).normalize();
			if (entity instanceof LivingEntity living && ProtostarConfig.get().accidentDamage()) {
				float damage = Math.min(WORST_DAMAGE * (float) strength, living.getHealth() - 1);
				if (damage > 0) {
					living.hurtServer(level, damage(level, null), damage);
				}
			}
			entity.push(away.x * 1.4 * strength, 0.35 + 0.35 * strength, away.z * 1.4 * strength);
			entity.syncVelocity = true;
		}
	}

	/** Some panes of the lid pop off like corks. They fall outside, as blocks. */
	private static void throwPanes(ServerLevel level, BlockPos core) {
		List<BlockPos> panes = new ArrayList<>();
		for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
			if (cell.part() == ChamberBlueprint.GLASS && cell.offset().getY() == ChamberBlueprint.PLAN.top() && level.getBlockState(core.offset(cell.offset())).is(ModBlocks.CHAMBER_GLASS)) {
				panes.add(cell.offset());
			}
		}
		Util.shuffle(panes, level.getRandom());
		for (BlockPos pane : panes.subList(0, Math.min(FLYING_PANES, panes.size()))) {
			Vec3 away = new Vec3(pane.getX(), 0, pane.getZ()).normalize().scale(0.16 + level.getRandom().nextDouble() * 0.06);
			LiftedBlockEntity.launch(level, core.offset(pane), new Vec3(away.x, 1.07 + level.getRandom().nextDouble() * 0.15, away.z));
		}
	}

	/** A tall column of steam above the chamber. */
	public static void plume(ServerLevel level, BlockPos core) {
		Vec3 top = Vec3.atCenterOf(core).add(0, 1.6, 0);
		for (int step = 0; step < 24; step++) {
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, top.x, top.y, top.z, 0, (level.getRandom().nextDouble() - 0.5) * 0.3, 1, (level.getRandom().nextDouble() - 0.5) * 0.3, 0.06 + step * 0.008);
		}
		level.sendParticles(ParticleTypes.CLOUD, top.x, top.y, top.z, 60, 1.3, 0.3, 1.3, 0.12);
	}
}
