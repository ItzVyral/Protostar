package fr.vyral.protostar.machine;

import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarView;
import java.util.List;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * Gathers the light of a star in view, and sends it on as a beam: to a machine, to the anchor, or to another lens that
 * turns a corner. Energy without a cable, as long as nothing stands in the way.
 */
public final class StarLensBlockEntity extends MachineBlockEntity {
	public static final double STAR_RANGE = 64;
	public static final double BEAM_RANGE = 32;
	/** A lens passes this much per tick, its own light and that of the others together. */
	public static final int THROUGHPUT = 320;
	/** What is left after each hop. */
	private static final double KEPT = 0.9;
	private static final int LOOK_INTERVAL = 20;
	/** The middle of the glass, above the bottom of the block. */
	private static final double EYE = 0.62;

	private @Nullable BlockPos target;
	private @Nullable BlockPos anchor;
	private double distance;
	private boolean blocked;
	private boolean targetSeen;
	private @Nullable BlockApiCache<EnergyStorage, Direction> entrance;
	private @Nullable Direction entranceSide;
	private int clock;
	private double gathered;
	private double crumbs;
	private double passed;
	private int sent;

	/** Only for the clients: where the light comes from, and where it goes. */
	private Beams shown = Beams.NONE;

	/** @param flow what leaves by the beam, per tick */
	public record Beams(@Nullable BlockPos star, @Nullable BlockPos target, int flow) {
		static final Beams NONE = new Beams(null, null, 0);
	}

	public StarLensBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.STAR_LENS, MachineKind.STAR_LENS, pos, state);
		// So that the lenses placed together do not all look for their star in the same tick.
		clock = Math.floorMod(pos.hashCode(), LOOK_INTERVAL);
	}

	public static Vec3 eye(BlockPos lens) {
		return new Vec3(lens.getX() + 0.5, lens.getY() + EYE, lens.getZ() + 0.5);
	}

	@Override
	protected void work(ServerLevel level) {
		clock++;
		passed = 0;
		sent = 0;
		if (clock % LOOK_INTERVAL == 0 || clock < LOOK_INTERVAL && anchor == null) {
			look(level);
		}
		gathered = 0;
		if (anchor != null && Cluster.isPresent(level, anchor) && level.getBlockEntity(anchor) instanceof StarAnchorBlockEntity star) {
			gathered = star.lightFor(level, worldPosition, distance);
			crumbs += gathered;
			int full = (int) crumbs;
			crumbs -= full;
			passed += energy.produce(full);
		}
		shine(level);
		if (gathered > 0) {
			report(MachineStatus.GATHERING, (int) Math.round(gathered));
		} else if (sent > 0) {
			report(MachineStatus.RUNNING, 0);
		} else {
			report(blocked ? MachineStatus.LINE_BLOCKED : MachineStatus.NO_STAR_IN_SIGHT, 0);
		}
	}

	/** Finds the closest star that nothing hides, and checks that the target is still in view. */
	private void look(ServerLevel level) {
		Vec3 eye = eye(worldPosition);
		BlockPos before = anchor;
		anchor = null;
		blocked = false;
		distance = STAR_RANGE;
		for (StarView star : StarIndex.of(level).stars()) {
			double away = star.centre().distanceTo(eye);
			if (star.asleep() || !star.phase().alight() || away > STAR_RANGE || anchor != null && away >= distance) {
				continue;
			}
			// Up to the surface: the middle of the star is hidden by the star itself.
			Vec3 surface = star.centre().add(eye.subtract(star.centre()).normalize().scale(star.radius()));
			if (clear(level, worldPosition, eye, surface, null)) {
				anchor = star.anchor();
				distance = away;
			} else {
				blocked = true;
			}
		}
		boolean seen = targetSeen;
		targetSeen = target != null && Cluster.isPresent(level, target) && sees(level, worldPosition, target);
		if (targetSeen) {
			findEntrance(level);
		}
		if (seen != targetSeen || !java.util.Objects.equals(before, anchor)) {
			level.getChunkSource().blockChanged(worldPosition);
		}
	}

	/** Whether a beam may go from a lens to a block. */
	public static boolean sees(Level level, BlockPos lens, BlockPos target) {
		return clear(level, lens, eye(lens), Vec3.atCenterOf(target), target);
	}

	/** Glass and leaves let the light through: only what hides the view stops it. */
	private static boolean clear(Level level, BlockPos lens, Vec3 from, Vec3 to, @Nullable BlockPos target) {
		// Starts out of the lens itself, which would be the first obstacle.
		Vec3 start = from.add(to.subtract(from).normalize().scale(Math.min(0.95, from.distanceTo(to))));
		BlockHitResult hit = level.clip(new ClipContext(start, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target) || hit.getBlockPos().equals(lens);
	}

	private void shine(ServerLevel level) {
		if (target == null || !targetSeen || energy.amount() == 0 || !Cluster.isPresent(level, target)) {
			return;
		}
		int available = (int) Math.min(energy.amount(), THROUGHPUT);
		int offered = (int) (available * KEPT);
		if (offered <= 0) {
			return;
		}
		long taken = 0;
		if (level.getBlockEntity(target) instanceof StarLensBlockEntity lens) {
			taken = lens.receive(offered);
		} else {
			EnergyStorage storage = entrance == null || entranceSide == null || !entrance.getPos().equals(target) ? null : entrance.find(entranceSide);
			if (storage != null && storage.supportsInsertion()) {
				try (Transaction transaction = Transaction.openOuter()) {
					taken = storage.insert(offered, transaction);
					transaction.commit();
				}
			}
		}
		if (taken > 0) {
			sent = (int) energy.consume((long) Math.ceil(taken / KEPT));
		}
	}

	/** Remembered from one look to the next: asking every side again each tick would cost more than the beam itself. */
	private void findEntrance(ServerLevel level) {
		if (entrance == null || !entrance.getPos().equals(target)) {
			entrance = BlockApiCache.create(EnergyStorage.SIDED, level, target);
		}
		entranceSide = entrance(level, target, Direction.getApproximateNearest(Vec3.atCenterOf(target).subtract(eye(worldPosition))).getOpposite());
	}

	/** The side that faces the lens first, then any other one that takes energy. */
	private static @Nullable Direction entrance(ServerLevel level, BlockPos target, Direction facing) {
		if (takes(level, target, facing)) {
			return facing;
		}
		for (Direction side : Direction.values()) {
			if (takes(level, target, side)) {
				return side;
			}
		}
		return null;
	}

	private static boolean takes(ServerLevel level, BlockPos target, Direction side) {
		EnergyStorage found = EnergyStorage.SIDED.find(level, target, side);
		return found != null && found.supportsInsertion();
	}

	/** Light from another lens. The limit counts everything that goes through in a tick. */
	private long receive(long offered) {
		long taken = energy.produce(Math.min(offered, (long) Math.max(0, THROUGHPUT - passed)));
		passed += taken;
		return taken;
	}

	// ---- Aiming

	public @Nullable BlockPos target() {
		return target;
	}

	public void aimAt(@Nullable BlockPos pos) {
		target = pos == null ? null : pos.immutable();
		targetSeen = false;
		if (level instanceof ServerLevel serverLevel) {
			look(serverLevel);
			serverLevel.getChunkSource().blockChanged(worldPosition);
		}
		setChanged();
	}

	/** Whether a beam would do something there. */
	public static boolean canFeed(ServerLevel level, BlockPos target) {
		if (level.getBlockState(target).is(ModBlocks.STAR_LENS)) {
			return true;
		}
		return entrance(level, target, Direction.UP) != null;
	}

	public Beams beams() {
		return shown;
	}

	// ---- What is shown and saved

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return Math.min(1, (float) Math.max(gathered, sent) / 160);
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return (int) Math.round(gathered);
	}

	@Override
	protected int[] dials() {
		return new int[] {sent, target == null ? 0 : targetSeen ? 1 : 2, anchor == null ? 0 : (int) Math.round(distance)};
	}

	@Override
	protected List<ItemStack> displayedItems() {
		return List.of();
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("target", BlockPos.CODEC, target);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		target = input.read("target", BlockPos.CODEC).orElse(null);
		shown = new Beams(input.read("star", BlockPos.CODEC).orElse(null), target, input.getIntOr("flow", 0));
	}

	/** The clients draw the beams themselves: they must know both ends. */
	@Override
	protected void writeMore(ValueOutput output) {
		output.storeNullable("star", BlockPos.CODEC, anchor);
		output.storeNullable("target", BlockPos.CODEC, targetSeen ? target : null);
	}

	@Override
	protected void readMore(ValueInput input) {
		shown = new Beams(input.read("star", BlockPos.CODEC).orElse(null), input.read("target", BlockPos.CODEC).orElse(null), 0);
	}
}
