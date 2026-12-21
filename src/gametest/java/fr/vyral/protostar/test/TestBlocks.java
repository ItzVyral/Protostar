package fr.vyral.protostar.test;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

/** Exposes a battery on a vanilla block, so the energy lookup can be tested before real machines exist. */
public final class TestBlocks implements ModInitializer {
	static final Map<BlockPos, SimpleEnergyStorage> BATTERIES = new ConcurrentHashMap<>();

	@Override
	public void onInitialize() {
		EnergyStorage.SIDED.registerForBlocks((level, pos, state, blockEntity, side) ->
				BATTERIES.computeIfAbsent(pos.immutable(), p -> new SimpleEnergyStorage(1000, 100, 100)), Blocks.LAPIS_BLOCK);
	}
}
