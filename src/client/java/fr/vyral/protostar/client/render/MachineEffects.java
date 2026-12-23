package fr.vyral.protostar.client.render;

import fr.vyral.protostar.client.sound.MachineSounds;
import fr.vyral.protostar.client.water.GasBlast;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.Signal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Sounds and particles of the machines, called once per tick for each of them. */
public final class MachineEffects {
	private MachineEffects() {
	}

	public static void tick(MachineBlockEntity machine) {
		MachineSounds.tick(machine);
		if (machine.kind() == MachineKind.PLASMA_CHAMBER) {
			PlasmaEffects.tick(machine);
		}
		if (machine.kind() == MachineKind.ELECTROLYZER) {
			GasBlast.watch(machine);
		}
		Level level = machine.getLevel();
		if (level == null || !ProtostarConfig.get().animations() || machine.getBlockState().getValue(MachineBlock.SIGNAL) != Signal.ON) {
			return;
		}
		RandomSource random = level.getRandom();
		float intensity = machine.shownIntensity(1);
		Direction facing = machine.getBlockState().getValue(MachineBlock.FACING);
		switch (machine.kind()) {
			case FIREBOX_GENERATOR -> {
				if (random.nextFloat() < 0.08F + 0.22F * intensity) {
					at(level, machine.getBlockPos(), facing, 12.5, 16.5, 11.5, ParticleTypes.SMOKE, 0.03 + 0.03 * intensity);
				}
				if (random.nextFloat() < 0.01F && !machine.visual().silent()) {
					BlockPos pos = machine.getBlockPos();
					level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS,
							(0.3F + 0.4F * intensity) * ProtostarConfig.get().machineVolume(), 0.7F + random.nextFloat() * 0.4F, false);
				}
			}
			case ROLLER_MILL -> {
				ItemStack crushed = machine.visual().items().isEmpty() ? ItemStack.EMPTY : machine.visual().items().getFirst();
				if (!crushed.isEmpty() && random.nextFloat() < 0.55F * intensity) {
					at(level, machine.getBlockPos(), facing, 5 + random.nextDouble() * 6, 14, 8, new ItemParticleOption(ParticleTypes.ITEM, crushed.getItem()), 0.06);
				}
			}
			case COIL_FURNACE -> {
				if (random.nextFloat() < 0.05F * intensity) {
					at(level, machine.getBlockPos(), facing, 4 + random.nextDouble() * 8, 16.2, 5 + random.nextDouble() * 6, ParticleTypes.SMOKE, 0.02);
				}
			}
			case BATTERY -> {
			}
		}
	}

	/** Places a particle in the pixels of a machine facing north, turned like the machine. */
	private static void at(Level level, BlockPos pos, Direction facing, double x, double y, double z, net.minecraft.core.particles.ParticleOptions particle, double rise) {
		double dx = x / 16 - 0.5;
		double dz = z / 16 - 0.5;
		double angle = Math.toRadians(facing.toYRot() - 180);
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		RandomSource random = level.getRandom();
		level.addParticle(particle, pos.getX() + 0.5 + dx * cos - dz * sin, pos.getY() + y / 16, pos.getZ() + 0.5 + dx * sin + dz * cos,
				(random.nextDouble() - 0.5) * 0.03, rise, (random.nextDouble() - 0.5) * 0.03);
	}
}
