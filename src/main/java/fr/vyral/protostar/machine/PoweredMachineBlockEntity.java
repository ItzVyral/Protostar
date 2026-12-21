package fr.vyral.protostar.machine;

import fr.vyral.protostar.config.ProtostarConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A machine with inertia: a wheel that spins up, coils that heat up. It never stops dead when energy is short,
 * it settles at the pace that the energy allows.
 */
public abstract class PoweredMachineBlockEntity extends MachineBlockEntity {
	private final float rise;
	private final float fall;
	/** Speed or heat, between 0 and 1. */
	protected float momentum;
	private int used;
	private int missing;

	protected PoweredMachineBlockEntity(BlockEntityType<?> type, MachineKind kind, BlockPos pos, BlockState state, int riseTicks, int fallTicks) {
		super(type, kind, pos, state);
		this.rise = 1F / riseTicks;
		this.fall = 1F / fallTicks;
	}

	/** Draws the energy of this tick and moves the momentum towards what this energy can sustain. */
	protected final void drive(int baseUse) {
		int wanted = Math.max(1, Math.round(baseUse * (0.4F + 0.6F * momentum) * modifiers.energyUse() * ProtostarConfig.get().energyCost()));
		used = (int) energy.consume(wanted);
		missing = wanted - used;
		float target = (float) used / wanted;
		momentum = target > momentum ? Math.min(target, momentum + rise) : Math.max(target, momentum - fall);
	}

	protected final void coast() {
		used = 0;
		missing = 0;
		momentum = Math.max(0, momentum - fall);
	}

	protected final float pace() {
		return momentum * modifiers.speed() * ProtostarConfig.get().machineSpeed();
	}

	protected final void reportDriving() {
		if (missing == 0) {
			report(momentum < 0.95F ? MachineStatus.WARMING_UP : MachineStatus.RUNNING, Math.round(momentum * 100));
		} else {
			report(used == 0 && momentum < 0.05F ? MachineStatus.NO_ENERGY : MachineStatus.LOW_ENERGY, missing);
		}
	}

	@Override
	protected float intensity() {
		return Math.clamp(momentum, 0F, 1F);
	}

	@Override
	protected int energyRate() {
		return -used;
	}
}
