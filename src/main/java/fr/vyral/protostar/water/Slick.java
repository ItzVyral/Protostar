package fr.vyral.protostar.water;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** What one grille has done to its water. It outlives the grille: breaking it cleans nothing. */
final class Slick {
	static final Codec<Slick> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			BlockPos.CODEC.fieldOf("grille").forGetter(slick -> slick.grille),
			Codec.LONG_STREAM.fieldOf("blocks").forGetter(slick -> LongStream.of(slick.blocks.toLongArray())),
			Codec.LONG.optionalFieldOf("dissolved", 0L).forGetter(slick -> slick.dissolved),
			Codec.LONG.optionalFieldOf("pending", 0L).forGetter(slick -> slick.pending),
			Codec.LONG.fieldOf("updated").forGetter(slick -> slick.updated),
			Codec.LONG.fieldOf("spoiled").forGetter(slick -> slick.spoiled)
	).apply(fields, Slick::new));

	final BlockPos grille;
	/** From the first one to be spoiled to the last: they become clean the other way round. */
	final LongLinkedOpenHashSet blocks;
	/** Hydrogen that the clean water still hides. It vanishes little by little. */
	long dissolved;
	/** Hydrogen on its way to spoil the next block. */
	long pending;
	/** When the water last swallowed what it hides, in the time of the game. */
	long updated;
	/** When it was last given more than it could hide. */
	long spoiled;
	@Nullable WaterSurvey survey;
	long surveyed;

	private Slick(BlockPos grille, LongStream blocks, long dissolved, long pending, long updated, long spoiled) {
		this.grille = grille;
		this.blocks = new LongLinkedOpenHashSet(blocks.toArray());
		this.dissolved = dissolved;
		this.pending = pending;
		this.updated = updated;
		this.spoiled = spoiled;
	}

	Slick(BlockPos grille, long now) {
		this(grille.immutable(), LongStream.empty(), 0, 0, now, now);
	}
}
