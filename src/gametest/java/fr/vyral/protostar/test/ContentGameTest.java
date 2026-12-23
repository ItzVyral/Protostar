package fr.vyral.protostar.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModBlocks;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;

/** Checks that hold for all the content of the mod, so nothing is ever shipped half finished. */
public class ContentGameTest {
	@GameTest
	public void languagesAreComplete(GameTestHelper helper) throws IOException {
		JsonObject french = language("fr_fr");
		JsonObject english = language("en_us");
		helper.assertValueEqual(french.keySet(), english.keySet(), "translation keys");
		for (Item item : BuiltInRegistries.ITEM) {
			if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Protostar.MOD_ID)) {
				helper.assertTrue(french.has(item.getDescriptionId()), "missing translation: " + item.getDescriptionId());
			}
		}
		helper.succeed();
	}

	@GameTest
	public void blocksCanBeMinedAndDrop(GameTestHelper helper) {
		for (Block block : BuiltInRegistries.BLOCK) {
			// Water and flames are never mined.
			if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Protostar.MOD_ID) && block.asItem() != net.minecraft.world.item.Items.AIR) {
				helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE) || block.defaultBlockState().is(BlockTags.MINEABLE_WITH_SHOVEL), block + " has no mining tool");
				helper.assertTrue(block.getLootTable().isPresent(), block + " has no loot table");
			}
		}
		helper.setBlock(1, 1, 1, ModBlocks.MACHINE_CASING);
		helper.getLevel().destroyBlock(helper.absolutePos(new BlockPos(1, 1, 1)), true);
		helper.succeedWhen(() -> helper.assertItemEntityPresent(ModBlocks.MACHINE_CASING.asItem()));
	}

	@GameTest
	public void casingIsCraftedFromVanillaMaterials(GameTestHelper helper) {
		ItemStack c = new ItemStack(Items.COPPER_INGOT);
		ItemStack i = new ItemStack(Items.IRON_INGOT);
		ItemStack r = new ItemStack(Items.REDSTONE);
		CraftingInput grid = CraftingInput.of(3, 3, List.of(c, i, c, i, r, i, c, i, c));
		ItemStack result = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
				.map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
		helper.assertTrue(result.is(ModBlocks.MACHINE_CASING.asItem()), "the casing should be crafted, got " + result);
		helper.succeed();
	}

	private static JsonObject language(String code) throws IOException {
		Path file = FabricLoader.getInstance().getModContainer(Protostar.MOD_ID).orElseThrow()
				.findPath("assets/protostar/lang/" + code + ".json").orElseThrow();
		try (Reader reader = Files.newBufferedReader(file)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		}
	}
}
