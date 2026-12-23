package fr.vyral.protostar.dome;

import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockItem;
import fr.vyral.protostar.registry.ModBlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public final class DomeCoreItem extends MultiblockItem {
	public DomeCoreItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public Blueprint plan() {
		return DomeBlueprint.PLAN;
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		if (!context.getLevel().getBlockState(context.getClickedPos().below()).is(ModBlocks.STAR_ANCHOR)) {
			if (context.getPlayer() instanceof ServerPlayer player) {
				player.sendOverlayMessage(Component.translatable("message.protostar.dome_on_anchor"));
			}
			return InteractionResult.FAIL;
		}
		return super.place(context);
	}
}
