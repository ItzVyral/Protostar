package fr.vyral.protostar.machine;

import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.water.Sparks;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Splits water: twice as much hydrogen as oxygen, as in the real world. When nobody wants the oxygen,
 * it opens a valve and lets it go, because hydrogen is what the star needs.
 *
 * <p>A spoiled water gives back the hydrogen that was lost in it, half as much again, but both gases come out mixed: the pressure
 * climbs for as long as it is fed with it. At the top, ten seconds of siren, and it chokes in a great pink flash. Whoever stops it in
 * time loses nothing.
 */
public final class ElectrolyzerBlockEntity extends PoweredMachineBlockEntity {
	public static final int WATER = 0;
	public static final int HYDROGEN = 1;
	public static final int OXYGEN = 2;
	/** Copper ingots that a blast costs. */
	public static final int REPAIR = 2;
	/** For the interface: the pressure, out of a thousand. */
	public static final int DIAL_PRESSURE = 0;
	/** What {@link #detail} is worth when the pressure is at its highest. */
	public static final float FULL_DETAIL = 8;

	private static final int ENERGY_USE = 40;
	/** One gulp every half second at full speed. */
	private static final int GULP_TICKS = 10;
	private static final long GULP = FluidConstants.BUCKET / 20;
	/** A minute at full speed. */
	private static final float PRESSURE_PER_GULP = 1F / 120;
	private static final float RELIEF_PER_TICK = 1F / 400;
	private static final int SIREN_TICKS = 200;
	/** The siren stops when the pressure is back under this. */
	private static final float SAFE = 0.85F;
	private static final int SIREN_INTERVAL = 20;

	private float progress;
	private int venting;
	/** Of the mixed gases, between 0 and 1. */
	private float pressure;
	/** Ticks left before the blast, or 0 when there is no danger. */
	private int siren;
	private boolean choked;

	public ElectrolyzerBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ELECTROLYZER, MachineKind.ELECTROLYZER, pos, state, 100, 100);
	}

	@Override
	protected void work(ServerLevel level) {
		venting = Math.max(0, venting - 1);
		float before = pressure;
		boolean mixed = !choked && split(level);
		if (!mixed) {
			pressure = Math.max(0, pressure - RELIEF_PER_TICK);
		}
		if (pressure != before) {
			markUnsaved();
		}
		watch(level);
	}

	/** Returns whether it is feeding the pressure. */
	private boolean split(ServerLevel level) {
		MachineTank water = tanks.get(WATER);
		boolean spoiled = water.variant.isOf(ModFluids.CONTAMINATED_WATER);
		if (spoiled && level.hasNeighborSignal(worldPosition)) {
			coast();
			report(MachineStatus.PRESSURE_HELD, 0);
			return false;
		}
		if (water.amount < GULP) {
			coast();
			report(MachineStatus.WAITING_WATER, 0);
			return false;
		}
		long hydrogen = spoiled ? GULP * 3 : GULP * 2;
		if (tanks.get(HYDROGEN).room() < hydrogen) {
			coast();
			report(MachineStatus.OUTPUT_FULL, 0);
			return false;
		}
		drive(ENERGY_USE);
		float pace = pace() / GULP_TICKS;
		progress += pace;
		if (progress >= 1) {
			progress = 0;
			water.consume(GULP);
			tanks.get(HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), hydrogen);
			if (!tanks.get(OXYGEN).produce(FluidVariant.of(ModFluids.OXYGEN), GULP)) {
				venting = GULP_TICKS * 3;
			}
			celebrate(level, "first_hydrogen");
		}
		if (!spoiled || pace <= 0) {
			reportDriving();
			return false;
		}
		pressure = Math.min(1, pressure + Math.min(1, pace) * PRESSURE_PER_GULP);
		report(MachineStatus.PRESSURE_RISING, Math.round(pressure * 100));
		return true;
	}

	/** The siren, and what comes after. */
	private void watch(ServerLevel level) {
		if (choked) {
			coast();
			report(MachineStatus.CHOKED, REPAIR);
			if (level.getGameTime() % 12 == 0) {
				level.sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.35, 2, 0.2, 0.05, 0.1, 0.01);
			}
			return;
		}
		if (siren == 0 && pressure >= 1) {
			siren = SIREN_TICKS;
		} else if (siren > 0 && pressure < SAFE) {
			siren = 0;
		}
		if (siren > 0) {
			if (siren % SIREN_INTERVAL == 0) {
				level.playSound(null, worldPosition, ModSounds.PRESSURE_SIREN, SoundSource.BLOCKS, 2, siren % (2 * SIREN_INTERVAL) == 0 ? 1 : 0.8F);
			}
			reportNow(level, MachineStatus.PRESSURE_ALARM, (siren + 19) / 20);
			if (--siren == 0) {
				blow(level);
			}
		}
		// It whistles faster and faster, and spits out steam.
		int interval = Math.round(50 - 40 * pressure);
		if (pressure > 0.35F && level.getGameTime() % interval == 0) {
			level.playSound(null, worldPosition, ModSounds.PRESSURE_WHISTLE, SoundSource.BLOCKS, 0.3F + 0.5F * pressure, 0.6F + pressure);
			level.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.35, 3, 0.25, 0.02, 0.1, 0.03);
		}
	}

	/** Everything it holds stays inside. The pipes jump off, and it must be cleaned before it works again. */
	private void blow(ServerLevel level) {
		pressure = 0;
		choked = true;
		momentum = 0;
		progress = 0;
		setChanged();
		for (Direction side : Direction.values()) {
			BlockPos pipe = worldPosition.relative(side);
			if (level.isLoaded(pipe) && level.getBlockState(pipe).is(ModBlocks.FLUID_PIPE)) {
				level.destroyBlock(pipe, true);
			}
		}
		PlasmaAccident.gasBlast(level, Vec3.atCenterOf(worldPosition));
		Sparks.blast(level, worldPosition);
		reportNow(level, MachineStatus.CHOKED, REPAIR);
	}

	public boolean isChoked() {
		return choked;
	}

	public float pressure() {
		return pressure;
	}

	public void setPressure(float wanted) {
		pressure = Math.clamp(wanted, 0F, 1F);
		setChanged();
	}

	public void repair() {
		choked = false;
		setChanged();
	}

	/** A comparator reads the pressure: with a bit of redstone, the machine can hold itself back. */
	@Override
	public int comparatorSignal() {
		return pressure <= 0 ? 0 : 1 + (int) (pressure * 14);
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	/** The pressure, for the animation. */
	@Override
	protected float detail() {
		return pressure * FULL_DETAIL;
	}

	@Override
	protected int[] dials() {
		return new int[] {Math.round(pressure * 1000)};
	}

	@Override
	protected float[] progress() {
		return new float[] {progress};
	}

	@Override
	protected float[] saveWork() {
		return new float[] {momentum, progress, pressure, siren, choked ? 1 : 0};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		progress = work[1];
		pressure = Math.clamp(work[2], 0F, 1F);
		siren = Math.clamp(Math.round(work[3]), 0, SIREN_TICKS);
		choked = work[4] > 0;
	}
}
