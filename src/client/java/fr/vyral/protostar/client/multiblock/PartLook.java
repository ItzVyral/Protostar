package fr.vyral.protostar.client.multiblock;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.plasma.ChamberGlassBlock;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;

/** How a part looks once in its place: ports turned outwards, panes joined to their neighbours. */
public final class PartLook {
	private static final Map<BlockState, List<BakedQuad>> QUADS = new IdentityHashMap<>();
	private static BlockStateModelSet knownModels;

	private PartLook() {
	}

	/** @param turn which of the accepted blocks to show, when there are several */
	public static BlockState of(Blueprint.Cell cell, int turn) {
		List<Block> options = cell.part().options();
		// Neighbours do not change together: a crown of many colours shows better that the choice is free.
		int choices = cell.part() == ChamberBlueprint.SOCKET ? options.size() - 1 : options.size();
		int index = choices <= 1 ? 0 : Math.floorMod(turn + cell.offset().getX() * 5 + cell.offset().getZ() * 3, choices);
		BlockState state = options.get(index).defaultBlockState();
		if (state.hasProperty(ChamberPortBlock.FACING)) {
			state = state.setValue(ChamberPortBlock.FACING, cell.outward());
		}
		if (cell.part() == ChamberBlueprint.GLASS) {
			for (Direction side : Direction.values()) {
				Blueprint.Cell neighbour = ChamberBlueprint.PLAN.at(cell.offset().relative(side));
				state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), neighbour != null && neighbour.part() == ChamberBlueprint.GLASS);
			}
			Blueprint.Cell below = ChamberBlueprint.PLAN.at(cell.offset().below());
			state = state.setValue(ChamberGlassBlock.FLOOR, below != null && (below.part() == ChamberBlueprint.CASING || below.part() == ChamberBlueprint.PORT));
		}
		return state;
	}

	/** The name of a part, or of the family when the player may choose. */
	public static Component name(Part part) {
		return part == ChamberBlueprint.SOCKET ? Component.translatable("screen.protostar.blueprint.socket") : part.options().getFirst().getName();
	}

	/** Every face of a block, kept until the resource packs change. */
	public static List<BakedQuad> quads(BlockState state) {
		BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (models != knownModels) {
			knownModels = models;
			QUADS.clear();
		}
		return QUADS.computeIfAbsent(state, key -> {
			List<BlockStateModelPart> parts = new ArrayList<>();
			models.get(key).collectParts(RandomSource.createThreadLocalInstance(42), parts);
			List<BakedQuad> quads = new ArrayList<>();
			for (BlockStateModelPart part : parts) {
				quads.addAll(part.getQuads(null));
				for (Direction side : Direction.values()) {
					quads.addAll(part.getQuads(side));
				}
			}
			return List.copyOf(quads);
		});
	}
}
