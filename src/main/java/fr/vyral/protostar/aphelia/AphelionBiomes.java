package fr.vyral.protostar.aphelia;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

/** The three countries of Aphélie: they follow the land, and not the climate. */
public final class AphelionBiomes extends BiomeSource {
	public static final MapCodec<AphelionBiomes> CODEC = RecordCodecBuilder.mapCodec(fields -> fields.group(
			Biome.CODEC.fieldOf("wound").forGetter(biomes -> biomes.wound),
			Biome.CODEC.fieldOf("continents").forGetter(biomes -> biomes.continents),
			Biome.CODEC.fieldOf("sea").forGetter(biomes -> biomes.sea)).apply(fields, fields.stable(AphelionBiomes::new)));
	private static final double AROUND = 40;

	private final Holder<Biome> wound;
	private final Holder<Biome> continents;
	private final Holder<Biome> sea;
	private volatile AphelionShape shape = new AphelionShape(0);

	public AphelionBiomes(Holder<Biome> wound, Holder<Biome> continents, Holder<Biome> sea) {
		this.wound = wound;
		this.continents = continents;
		this.sea = sea;
	}

	void follow(AphelionShape land) {
		shape = land;
	}

	@Override
	protected MapCodec<? extends BiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return Stream.of(wound, continents, sea);
	}

	@Override
	public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
		return (quartX, quartY, quartZ) -> {
			int x = QuartPos.toBlock(quartX);
			int z = QuartPos.toBlock(quartZ);
			return Math.hypot(x, z) < AphelionShape.WOUND + AROUND ? wound : shape.sea(x, z) > 0 ? sea : continents;
		};
	}
}
