package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.Protostar;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Aphélie, a world of its own: what is left of one that a black hole ate. Its shape is in {@link AphelionShape}, its rules in the data files. */
public final class Aphelion {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Protostar.id("aphelion"));
	/** On the ground, under the white holes. */
	public static final BlockPos MIDDLE = new BlockPos(0, AphelionShape.FLOOR, 0);

	private Aphelion() {
	}

	public static void initialize() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Protostar.id("aphelion"), AphelionGenerator.CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, Protostar.id("aphelion"), AphelionBiomes.CODEC);
		Abyss.initialize();
		DebrisRain.initialize();
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension().equals(LEVEL)) {
				Abyss.tick(level);
				if (!level.players().isEmpty()) {
					Rift.tick(level);
				}
				DebrisRain.tick(level);
			}
		});
	}

	/** Null only when somebody took it out of the world with a data pack. */
	public static @Nullable ServerLevel level(MinecraftServer server) {
		return server.getLevel(LEVEL);
	}

	public static AphelionShape shape(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof AphelionGenerator generator ? generator.shape() : new AphelionShape((int) level.getSeed());
	}
}
