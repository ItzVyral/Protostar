package fr.vyral.protostar.water;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.Crater;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongBidirectionalIterator;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * The spoiled waters of a level. Wide water hides a little hydrogen for good, all the time. What is too much turns its sources into
 * contaminated water, one bucket for one block: that is why nobody can ever take more hydrogen out of it than what went in.
 */
public final class Slicks extends SavedData {
	/** What one grille can spoil. */
	public static final int MOST_BLOCKS = 600;
	/** The hydrogen in one block of contaminated water. */
	public static final long PER_BLOCK = FluidConstants.BUCKET;
	/** What a block of clean water can hide, and what it gets rid of at each tick. */
	private static final long HIDDEN_PER_BLOCK = FluidConstants.BUCKET * 3 / 100;
	private static final double SWALLOWED_PER_BLOCK = 0.2;
	/** Three days of the game. */
	public static final int LIFETIME = 72_000;
	private static final int CLEANING_INTERVAL = 10;
	private static final int SURVEY_INTERVAL = 200;
	/** When there was nothing left to spoil, looking again at each tick would be a waste. */
	private static final int HURRIED_SURVEY = 40;

	private static final Codec<Slicks> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.optionalFieldOf("version", 1).forGetter(slicks -> 1),
			Slick.CODEC.listOf().optionalFieldOf("slicks", List.of()).forGetter(slicks -> List.copyOf(slicks.byGrille.values())),
			LakeFire.CODEC.listOf().optionalFieldOf("fires", List.of()).forGetter(slicks -> List.copyOf(slicks.fires))
	).apply(fields, (version, slicks, fires) -> new Slicks(slicks, fires)));
	private static final SavedDataType<Slicks> TYPE = new SavedDataType<>(Protostar.id("slicks"), Slicks::new, CODEC, null);

	private final Map<BlockPos, Slick> byGrille = new LinkedHashMap<>();
	private final Long2ObjectOpenHashMap<Slick> owners = new Long2ObjectOpenHashMap<>();
	private final List<LakeFire> fires = new ArrayList<>();

	public Slicks() {
	}

	private Slicks(List<Slick> slicks, List<LakeFire> fires) {
		for (Slick slick : slicks) {
			byGrille.put(slick.grille, slick);
			slick.blocks.forEach(block -> owners.put(block, slick));
		}
		this.fires.addAll(fires);
	}

	public static Slicks of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** For what asks very often: null for as long as nobody has spoiled anything there. */
	public static @Nullable Slicks any(ServerLevel level) {
		Slicks slicks = level.getDataStorage().get(TYPE);
		return slicks == null || slicks.owners.isEmpty() ? null : slicks;
	}

	public static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Slicks slicks = level.getDataStorage().get(TYPE);
			if (slicks != null) {
				slicks.tick(level);
			}
			Sparks.warn(level);
		});
	}

	// ---- What a grille does

	/** What a grille can say of its water. */
	public record State(boolean wet, long hidden, long mostHidden, int blocks, boolean saturated) {
		/** The part of the water that is still ready to hide something, between 0 and 1. */
		public float room() {
			return mostHidden == 0 ? 0 : Math.clamp(1 - (float) hidden / mostHidden, 0F, 1F);
		}
	}

	Slick slick(ServerLevel level, BlockPos grille) {
		return byGrille.computeIfAbsent(grille.immutable(), key -> new Slick(key, level.getGameTime()));
	}

	/** Looks around the grille from time to time only, and lets the water swallow what it hides. */
	private WaterSurvey refresh(ServerLevel level, Slick slick) {
		long now = level.getGameTime();
		long age = now - slick.surveyed;
		if (slick.survey == null || age >= SURVEY_INTERVAL || age < 0 || slick.survey.next().isEmpty() && age >= HURRIED_SURVEY) {
			slick.survey = WaterSurvey.of(level, slick.grille, MOST_BLOCKS);
			slick.surveyed = now;
		}
		long elapsed = Math.max(0, now - slick.updated);
		if (elapsed > 0) {
			slick.dissolved = Math.max(0, slick.dissolved - (long) (elapsed * SWALLOWED_PER_BLOCK * slick.survey.share()));
			slick.updated = now;
		}
		return slick.survey;
	}

	public State look(ServerLevel level, BlockPos grille) {
		if (!WaterSurvey.isWet(level, grille)) {
			return new State(false, 0, 0, 0, false);
		}
		Slick slick = slick(level, grille);
		WaterSurvey survey = refresh(level, slick);
		return new State(true, slick.dissolved, survey.share() * HIDDEN_PER_BLOCK, slick.blocks.size(), slick.pending >= PER_BLOCK && isFull(slick, survey));
	}

	private static boolean isFull(Slick slick, WaterSurvey survey) {
		return slick.blocks.size() >= MOST_BLOCKS || survey.next().isEmpty();
	}

	/** Takes some hydrogen, hides what can be hidden, and spoils the water with the rest. Returns what the water has accepted. */
	public long release(ServerLevel level, BlockPos grille, long hydrogen) {
		if (!WaterSurvey.isWet(level, grille)) {
			return 0;
		}
		if (!ProtostarConfig.get().waterPollution()) {
			return hydrogen;
		}
		Slick slick = slick(level, grille);
		WaterSurvey survey = refresh(level, slick);
		long hidden = Math.clamp(survey.share() * HIDDEN_PER_BLOCK - slick.dissolved, 0, hydrogen);
		slick.dissolved += hidden;
		long left = hydrogen - hidden;
		if (left > 0) {
			long taken = Math.min(left, Math.max(0, PER_BLOCK - slick.pending));
			slick.pending += taken;
			left -= taken;
			slick.spoiled = level.getGameTime();
			if (slick.pending >= PER_BLOCK && spoilNext(level, slick, survey)) {
				slick.pending -= PER_BLOCK;
			}
		}
		setDirty();
		return hydrogen - left;
	}

	private boolean spoilNext(ServerLevel level, Slick slick, WaterSurvey survey) {
		while (slick.blocks.size() < MOST_BLOCKS && !survey.next().isEmpty()) {
			long next = survey.next().removeLong(survey.next().size() - 1);
			BlockPos pos = BlockPos.of(next);
			if (!Cluster.isPresent(level, pos) || !WaterSurvey.isClean(level.getBlockState(pos)) || !Crater.mayChange(level, pos)) {
				continue;
			}
			Slick before = owners.put(next, slick);
			if (before != null) {
				before.blocks.remove(next);
			}
			slick.blocks.add(next);
			level.setBlock(pos, ModBlocks.CONTAMINATED_WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			return true;
		}
		return false;
	}

	// ---- What the rest of the game asks

	public boolean knows(BlockPos pos) {
		return owners.containsKey(pos.asLong());
	}

	/** This block is no longer spoiled, whatever the reason. */
	void forget(BlockPos pos) {
		Slick slick = owners.remove(pos.asLong());
		if (slick != null) {
			slick.blocks.remove(pos.asLong());
			setDirty();
		}
	}

	/** The closest spoiled block, or null when there is none in reach. */
	public @Nullable BlockPos closest(BlockPos pos, int reach, int height) {
		BlockPos best = null;
		if (owners.size() > (2L * reach + 1) * (2L * reach + 1) * (2L * height + 1)) {
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-reach, -height, -reach), pos.offset(reach, height, reach))) {
				if (owners.containsKey(near.asLong()) && (best == null || near.distSqr(pos) < best.distSqr(pos))) {
					best = near.immutable();
				}
			}
			return best;
		}
		for (long block : owners.keySet()) {
			if (Math.abs(BlockPos.getX(block) - pos.getX()) <= reach && Math.abs(BlockPos.getZ(block) - pos.getZ()) <= reach && Math.abs(BlockPos.getY(block) - pos.getY()) <= height) {
				BlockPos near = BlockPos.of(block);
				if (best == null || near.distSqr(pos) < best.distSqr(pos)) {
					best = near;
				}
			}
		}
		return best;
	}

	// ---- Time

	void burn(LakeFire fire) {
		fires.add(fire);
		setDirty();
	}

	boolean isBurning(long cell) {
		return fires.stream().anyMatch(fire -> fire.holds(cell));
	}

	/** Stops the fire that holds this block, and leaves the water as it is. */
	void putOut(long cell) {
		fires.removeIf(fire -> fire.holds(cell));
	}

	public boolean isBurning() {
		return !fires.isEmpty();
	}

	/** How many blocks are spoiled in this level. */
	public int size() {
		return owners.size();
	}

	private void tick(ServerLevel level) {
		if (!fires.isEmpty()) {
			// A fire may light another lake: the list can grow meanwhile.
			for (LakeFire fire : List.copyOf(fires)) {
				if (fire.tick(level)) {
					fires.remove(fire);
				}
			}
			setDirty();
		}
		long now = level.getGameTime();
		if (now % CLEANING_INTERVAL != 0 || byGrille.isEmpty()) {
			return;
		}
		for (Iterator<Slick> iterator = byGrille.values().iterator(); iterator.hasNext(); ) {
			Slick slick = iterator.next();
			if (!slick.blocks.isEmpty()) {
				if (now - slick.spoiled >= LIFETIME) {
					cleanLast(level, slick);
				}
			} else if (now - slick.updated >= LIFETIME) {
				// Its grille has not looked at its water for days: it is gone.
				iterator.remove();
				setDirty();
			}
		}
	}

	/** From the outside in: the last block to be spoiled is the first to be clean again. Those that sleep will wait. */
	private void cleanLast(ServerLevel level, Slick slick) {
		LongBidirectionalIterator blocks = slick.blocks.iterator(slick.blocks.lastLong());
		while (blocks.hasPrevious()) {
			BlockPos pos = BlockPos.of(blocks.previousLong());
			if (Cluster.isPresent(level, pos)) {
				forget(pos);
				clean(level, pos);
				return;
			}
		}
	}

	static void clean(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER)) {
			level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
		}
	}
}
