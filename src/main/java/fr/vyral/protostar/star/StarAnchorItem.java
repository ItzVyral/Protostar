package fr.vyral.protostar.star;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockItem;
import net.minecraft.world.level.block.Block;

public final class StarAnchorItem extends MultiblockItem {
	public StarAnchorItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public Blueprint plan() {
		return RingBlueprint.PLAN;
	}
}
