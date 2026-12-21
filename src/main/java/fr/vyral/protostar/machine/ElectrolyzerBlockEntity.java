package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Splits water: twice as much hydrogen as oxygen, as in the real world. When nobody wants the oxygen,
 * it opens a valve and lets it go, because hydrogen is what the star needs.
 */
public final class ElectrolyzerBlockEntity extends PoweredMachineBlockEntity {
	public static final int WATER = 0;
	public static final int HYDROGEN = 1;
	public static final int OXYGEN = 2;
	private static final int ENERGY_USE = 40;
	/** One gulp every half second at full speed. */
	private static final int GULP_TICKS = 10;
	private static final long GULP = FluidConstants.BUCKET / 20;

	private float progress;
	private int venting;

	public ElectrolyzerBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ELECTROLYZER, MachineKind.ELECTROLYZER, pos, state, 100, 100);
	}

	@Override
	protected void work(ServerLevel level) {
		venting = Math.max(0, venting - 1);
		if (tanks.get(WATER).amount < GULP) {
			coast();
			report(MachineStatus.WAITING_WATER, 0);
			return;
		}
		if (tanks.get(HYDROGEN).room() < GULP * 2) {
			coast();
			report(MachineStatus.OUTPUT_FULL, 0);
			return;
		}
		drive(ENERGY_USE);
		progress += pace() / GULP_TICKS;
		if (progress >= 1) {
			progress = 0;
			tanks.get(WATER).consume(GULP);
			tanks.get(HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), GULP * 2);
			if (!tanks.get(OXYGEN).produce(FluidVariant.of(ModFluids.OXYGEN), GULP)) {
				venting = GULP_TICKS * 3;
			}
			celebrate(level, "first_hydrogen");
		}
		reportDriving();
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	/** Whether the oxygen valve is open, for the animation. */
	@Override
	protected float detail() {
		return venting > 0 ? 1 : 0;
	}

	@Override
	protected float[] progress() {
		return new float[] {progress};
	}

	@Override
	protected float[] saveWork() {
		return new float[] {momentum, progress};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		progress = work[1];
	}
}
