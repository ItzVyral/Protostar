package fr.vyral.protostar.test;

import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;

/** Builds whole plasma chambers for the tests. */
public final class ChamberKit {
	private ChamberKit() {
	}

	/** Every part around the core, the crown filled with the given coolers in turn. */
	public static PlasmaChamberBlockEntity build(ServerLevel level, BlockPos core, Block... crown) {
		level.setBlock(core, ModBlocks.PLASMA_CORE.defaultBlockState(), Block.UPDATE_ALL);
		int socket = 0;
		for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
			if (cell.part().empty() || cell.part() == ChamberBlueprint.CORE) {
				continue;
			}
			Block block = cell.part() == ChamberBlueprint.SOCKET ? crown[socket++ % crown.length] : cell.part().options().getFirst();
			level.setBlock(core.offset(cell.offset()), block.defaultBlockState(), Block.UPDATE_ALL);
		}
		return (PlasmaChamberBlockEntity) level.getBlockEntity(core);
	}

	/** Full of energy, hydrogen and water. */
	public static void fill(PlasmaChamberBlockEntity chamber) {
		chamber.energy().setAmount(chamber.energy().capacity());
		var tanks = chamber.tanks();
		tanks.get(PlasmaChamberBlockEntity.HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), tanks.get(PlasmaChamberBlockEntity.HYDROGEN).room() / FluidConstants.BUCKET * FluidConstants.BUCKET);
		tanks.get(PlasmaChamberBlockEntity.WATER).produce(FluidVariant.of(Fluids.WATER), tanks.get(PlasmaChamberBlockEntity.WATER).room() / FluidConstants.BUCKET * FluidConstants.BUCKET);
	}
}
