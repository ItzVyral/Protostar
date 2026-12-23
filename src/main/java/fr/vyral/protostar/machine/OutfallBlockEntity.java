package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.water.Slicks;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lets go in the water of what the tanks can no longer hold. Its pipes only serve it beyond a chosen level, see
 * {@link fr.vyral.protostar.pipe.PipeNetwork}. The hydrogen spoils the water, see {@link Slicks}; the other gases bubble away.
 */
public final class OutfallBlockEntity extends MachineBlockEntity {
	/** The level of the tanks above which it opens, by steps of ten out of a hundred. */
	public static final int STEPS = 10;
	private static final int USUAL_STEP = 9;
	public static final int LESS_BUTTON = 0;
	public static final int MORE_BUTTON = 1;

	public static final int DIAL_LEVEL = 0;
	/** What the water still hides, out of a thousand, or -1 without water. */
	public static final int DIAL_ROOM = 1;
	public static final int DIAL_BLOCKS = 2;
	/** Thousandths of a bucket released each second. */
	public static final int DIAL_FLOW = 3;

	private static final int LOOK_INTERVAL = 10;
	private static final float STRONG_FLOW = FluidConstants.BUCKET / 20F;

	private int step = USUAL_STEP;
	private Slicks.State water = new Slicks.State(false, 0, 0, 0, false);
	private boolean looked;
	private float flow;
	private boolean spoiling;
	private int clock;

	public OutfallBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.OUTFALL, MachineKind.OUTFALL, pos, state);
	}

	/** Between 0 and 1. */
	public float threshold() {
		return (float) step / STEPS;
	}

	public void setStep(int wanted) {
		step = Math.clamp(wanted, 0, STEPS);
		setChanged();
	}

	@Override
	protected void work(ServerLevel level) {
		clock++;
		if (!looked || clock % LOOK_INTERVAL == 0) {
			looked = true;
			water = Slicks.of(level).look(level, worldPosition);
		}
		MachineTank tank = tanks.getFirst();
		long released = 0;
		if (water.wet() && tank.amount > 0) {
			boolean dirty = tank.variant.isOf(ModFluids.HYDROGEN) || tank.variant.isOf(ModFluids.CONTAMINATED_WATER);
			long before = tank.amount;
			released = tank.consume(dirty ? Slicks.of(level).release(level, worldPosition, before) : before);
			if (dirty) {
				spoiling = released > 0 && Slicks.of(level).look(level, worldPosition).room() <= 0.001F;
			}
			if (released > 0) {
				celebrate(level, "first_release");
			}
		}
		flow += (released - flow) * 0.08F;
		if (flow > 20 && clock % 26 == 0 && !modifiers.silent()) {
			level.playSound(null, worldPosition, ModSounds.OUTFALL_BUBBLES, SoundSource.BLOCKS, 0.4F + 0.6F * intensity(), 0.8F + level.getRandom().nextFloat() * 0.3F);
		}
		if (!water.wet()) {
			report(MachineStatus.NO_WATER_AROUND, 0);
		} else if (water.saturated() && tank.amount > 0) {
			report(MachineStatus.WATER_SATURATED, water.blocks());
		} else if (flow > 20) {
			report(spoiling ? MachineStatus.SPOILING_WATER : MachineStatus.RELEASING, spoiling ? water.blocks() : 0);
		} else {
			report(MachineStatus.WAITING_OVERFLOW, step * 100 / STEPS);
		}
	}

	/** A grille in the open air must not empty the factory. */
	@Override
	protected boolean takesFluids() {
		return water.wet();
	}

	@Override
	public boolean pressButton(ServerPlayer player, int button) {
		if (button != LESS_BUTTON && button != MORE_BUTTON) {
			return false;
		}
		setStep(step + (button == MORE_BUTTON ? 1 : -1));
		return true;
	}

	@Override
	protected int[] dials() {
		return new int[] {step * 100 / STEPS, water.wet() ? Math.round(water.room() * 1000) : -1, water.blocks(), Math.round(flow * 20 * 1000 / FluidConstants.BUCKET)};
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return Math.min(1, flow / STRONG_FLOW);
	}

	/** Whether it is the hydrogen that comes out, for the colour of the bubbles. */
	@Override
	protected float detail() {
		return spoiling ? 1 : 0;
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return 0;
	}

	/** Kept as a distance from the usual level: a grille without any memory opens at that one. */
	@Override
	protected float[] saveWork() {
		return new float[] {USUAL_STEP - step};
	}

	@Override
	protected void loadWork(float[] work) {
		step = Math.clamp(USUAL_STEP - Math.round(work[0]), 0, STEPS);
	}

	public static boolean carries(FluidVariant fluid) {
		return fluid.isOf(ModFluids.HYDROGEN) || fluid.isOf(ModFluids.OXYGEN) || fluid.isOf(ModFluids.HELIUM) || fluid.isOf(ModFluids.CONTAMINATED_WATER);
	}
}
