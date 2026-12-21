package fr.vyral.protostar.registry;

import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
	public static final Block MACHINE_CASING = register(ModBlockItemIds.MACHINE_CASING, Block::new,
			BlockBehaviour.Properties.of()
					.mapColor(MapColor.COLOR_BLUE)
					.strength(3.5F, 6.0F)
					.sound(BlockSoundSets.COPPER)
					.requiresCorrectToolForDrops()
					.noOcclusion());

	private ModBlocks() {
	}

	/** Loads the class, which registers every block above. */
	public static void initialize() {
	}

	private static Block register(BlockItemId id, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Block block = Registry.register(BuiltInRegistries.BLOCK, id.block(), factory.apply(properties.setId(id.block())));
		Registry.register(BuiltInRegistries.ITEM, id.item(),
				new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(id.item())));
		return block;
	}
}
