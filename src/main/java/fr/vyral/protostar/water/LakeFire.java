package fr.vyral.protostar.water;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;

/**
 * A wave of flames that runs over a spoiled water, from the spark to the other bank. It breaks nothing, and leaves clean water behind
 * it. It is saved: a lake that was burning when the world was closed goes on burning.
 */
final class LakeFire {
	static final Codec<LakeFire> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.LONG_STREAM.fieldOf("cells").forGetter(fire -> LongStream.of(fire.cells.toLongArray())),
			Codec.INT_STREAM.fieldOf("steps").forGetter(fire -> IntStream.of(fire.steps.toIntArray())),
			Codec.INT.fieldOf("age").forGetter(fire -> fire.age)
	).apply(fields, (cells, steps, age) -> new LakeFire(new LongArrayList(cells.toArray()), new IntArrayList(steps.toArray()), age)));

	/** How long the front takes to cross one block. */
	static final int TICKS_PER_STEP = 3;
	/** How long the water burns once the front has passed. */
	static final int BURNING_TICKS = SlickFireBlock.LIFETIME;
	private static final int MOST_CELLS = 8_000;
	private static final int ROAR_INTERVAL = 9;

	/** In the order in which they catch fire. */
	private final LongArrayList cells;
	/** How far each of them is from the spark. */
	private final IntArrayList steps;
	private final LongOpenHashSet left;
	private int age;
	private int lit;
	private int cleaned;

	private LakeFire(LongArrayList cells, IntArrayList steps, int age) {
		this.cells = cells;
		this.steps = steps;
		this.left = new LongOpenHashSet(cells);
		this.age = age;
		while (lit < steps.size() && steps.getInt(lit) * TICKS_PER_STEP < age) {
			lit++;
		}
	}

	/** Everything that touches the spark, even by a corner, whichever grille did it. */
	static LakeFire from(ServerLevel level, BlockPos spark, Slicks slicks) {
		LongArrayList cells = new LongArrayList();
		IntArrayList steps = new IntArrayList();
		LongOpenHashSet seen = new LongOpenHashSet();
		cells.add(spark.asLong());
		steps.add(0);
		seen.add(spark.asLong());
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int index = 0; index < cells.size() && cells.size() < MOST_CELLS; index++) {
			long from = cells.getLong(index);
			for (int x = -1; x <= 1; x++) {
				for (int y = -1; y <= 1; y++) {
					for (int z = -1; z <= 1; z++) {
						long next = BlockPos.offset(from, x, y, z);
						if (seen.add(next) && Cluster.isPresent(level, pos.set(next)) && level.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER) && !slicks.isBurning(next)) {
							cells.add(next);
							steps.add(steps.getInt(index) + 1);
						}
					}
				}
			}
		}
		return new LakeFire(cells, steps, 0);
	}

	boolean holds(long cell) {
		return left.contains(cell);
	}

	/** Returns whether everything is over. */
	boolean tick(ServerLevel level) {
		if (age == 0) {
			level.playSound(null, BlockPos.of(cells.getLong(0)), ModSounds.LAKE_IGNITES, SoundSource.BLOCKS, 4, 1);
		}
		int first = lit;
		while (lit < cells.size() && steps.getInt(lit) * TICKS_PER_STEP <= age) {
			light(level, BlockPos.of(cells.getLong(lit++)));
		}
		if (lit > first && age % ROAR_INTERVAL == 0) {
			level.playSound(null, BlockPos.of(cells.getLong(first)), ModSounds.LAKE_ROARS, SoundSource.BLOCKS, 3, 0.8F + level.getRandom().nextFloat() * 0.3F);
		}
		while (cleaned < lit && steps.getInt(cleaned) * TICKS_PER_STEP + BURNING_TICKS <= age) {
			long cell = cells.getLong(cleaned++);
			left.remove(cell);
			BlockPos pos = BlockPos.of(cell);
			// What sleeps does not burn: it stays as it is, and waits for another spark.
			if (Cluster.isPresent(level, pos)) {
				Slicks.clean(level, pos);
			}
		}
		age++;
		return cleaned == cells.size();
	}

	private static void light(ServerLevel level, BlockPos pos) {
		BlockPos above = pos.above();
		if (!Cluster.isPresent(level, pos) || !level.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER) || !level.getBlockState(above).isAir()) {
			return;
		}
		level.setBlock(above, ModBlocks.LAKE_FIRE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		if (level.getRandom().nextInt(4) == 0) {
			level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 1, 0.3, 0.1, 0.3, 0);
		}
		if (level.getRandom().nextInt(5) == 0) {
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 2.5, pos.getZ() + 0.5, 0, 0, 1, 0, 0.09);
		}
	}
}
