package fr.vyral.protostar.machine;

import fr.vyral.protostar.recipe.MillingRecipe;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.registry.ModTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Two heavy rollers. They take ten seconds to reach full speed, then crush without a pause while they are fed. */
public final class RollerMillBlockEntity extends PoweredMachineBlockEntity {
	private static final int INPUT = 0;
	private static final int[] OUTPUTS = {1, 2};
	private static final int ENERGY_USE = 20;

	private float progress;
	private ItemStack cachedInput = ItemStack.EMPTY;
	private int cachedGeneration;
	private @Nullable MillingRecipe recipe;

	public RollerMillBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.ROLLER_MILL, MachineKind.ROLLER_MILL, pos, state, 200, 120);
	}

	@Override
	protected void work(ServerLevel level) {
		ItemStack input = getItem(INPUT);
		if (input.isEmpty()) {
			progress = 0;
			coast();
			report(MachineStatus.WAITING_INPUT, 0);
			return;
		}
		refreshRecipe(level, input);
		if (recipe == null) {
			progress = 0;
			coast();
			report(MachineStatus.NO_RECIPE, 0);
			return;
		}
		ItemStack result = recipe.assemble(new SingleRecipeInput(input));
		int slot = slotFor(result);
		if (slot < 0) {
			coast();
			report(MachineStatus.OUTPUT_FULL, 0);
			return;
		}
		drive(ENERGY_USE);
		progress += pace() / recipe.time();
		if (progress >= 1) {
			progress = 0;
			addTo(slot, result);
			input.shrink(1);
			setChanged();
			if (result.is(ModTags.METAL_DUSTS)) {
				celebrate(level, "ore_milled");
			}
		}
		reportDriving();
	}

	private void refreshRecipe(ServerLevel level, ItemStack input) {
		if (cachedGeneration != ModRecipes.generation() || !ItemStack.isSameItemSameComponents(cachedInput, input)) {
			// Another item starts from scratch. After loading, nothing is cached yet: the saved progress still counts.
			if (!cachedInput.isEmpty() && !ItemStack.isSameItemSameComponents(cachedInput, input)) {
				progress = 0;
			}
			cachedGeneration = ModRecipes.generation();
			cachedInput = input.copyWithCount(1);
			recipe = level.recipeAccess().getRecipeFor(ModRecipes.MILLING, new SingleRecipeInput(input), level).map(RecipeHolder::value).orElse(null);
		}
	}

	private int slotFor(ItemStack result) {
		// Prefer completing a stack, so that two kinds of dust can share the outputs.
		for (int slot : OUTPUTS) {
			if (!getItem(slot).isEmpty() && canFit(result, slot)) {
				return slot;
			}
		}
		for (int slot : OUTPUTS) {
			if (getItem(slot).isEmpty()) {
				return slot;
			}
		}
		return -1;
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return level != null && ModRecipes.canMill(level, stack);
	}

	@Override
	protected List<ItemStack> displayedItems() {
		return List.of(getItem(INPUT), getItem(OUTPUTS[0]).isEmpty() ? getItem(OUTPUTS[1]) : getItem(OUTPUTS[0]));
	}

	@Override
	protected float[] progress() {
		return new float[] {progress};
	}

	@Override
	protected float[] saveWork() {
		return new float[] {momentum, progress};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		progress = work[1];
	}
}
