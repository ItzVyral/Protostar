package fr.vyral.protostar.machine;

import fr.vyral.protostar.recipe.CentrifugingRecipe;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModRecipes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Two buckets on a spinning arm, and oxygen blown through the ore: three dusts instead of two.
 * With the same weight on both sides it runs smoothly. Unbalanced, it shakes and only reaches a third of its speed.
 */
public final class CentrifugeBlockEntity extends PoweredMachineBlockEntity {
	private static final int ARMS = 2;
	private static final int ENERGY_USE = 60;
	private static final float SHAKING_PACE = 1F / 3;

	private final ItemStack[] cachedInput = {ItemStack.EMPTY, ItemStack.EMPTY};
	private final @Nullable CentrifugingRecipe[] recipes = new CentrifugingRecipe[ARMS];
	private int cachedGeneration;
	private float progress;
	private boolean shaking;

	public CentrifugeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.CENTRIFUGE, MachineKind.CENTRIFUGE, pos, state, 160, 200);
	}

	@Override
	protected void work(ServerLevel level) {
		refreshRecipes(level);
		boolean first = recipes[0] != null;
		boolean second = recipes[1] != null;
		if (!first && !second) {
			progress = 0;
			shaking = false;
			coast();
			report(getItem(0).isEmpty() && getItem(1).isEmpty() ? MachineStatus.WAITING_INPUT : MachineStatus.NO_RECIPE, 0);
			return;
		}
		long oxygen = 0;
		int time = 0;
		for (int arm = 0; arm < ARMS; arm++) {
			CentrifugingRecipe recipe = recipes[arm];
			if (recipe != null) {
				if (!canFit(recipe.result().create(), arm + ARMS)) {
					coast();
					report(MachineStatus.OUTPUT_FULL, 0);
					return;
				}
				oxygen += recipe.oxygen();
				time = Math.max(time, recipe.time());
			}
		}
		if (tanks.getFirst().amount < oxygen) {
			coast();
			report(MachineStatus.WAITING_OXYGEN, 0);
			return;
		}
		shaking = !first || !second || Math.abs(getItem(0).getCount() - getItem(1).getCount()) > 1;
		drive(ENERGY_USE);
		progress += pace() * (shaking ? SHAKING_PACE : 1) / time;
		if (progress >= 1) {
			progress = 0;
			tanks.getFirst().consume(oxygen);
			for (int arm = 0; arm < ARMS; arm++) {
				if (recipes[arm] != null) {
					addTo(arm + ARMS, recipes[arm].result().create());
					getItem(arm).shrink(1);
				}
			}
			setChanged();
			celebrate(level, shaking ? "ore_spun" : "balanced_spin");
			celebrate(level, "ore_spun");
		}
		if (shaking && momentum > 0.3F) {
			report(MachineStatus.UNBALANCED, 0);
		} else {
			reportDriving();
		}
	}

	private void refreshRecipes(ServerLevel level) {
		boolean reloaded = cachedGeneration != ModRecipes.generation();
		cachedGeneration = ModRecipes.generation();
		for (int arm = 0; arm < ARMS; arm++) {
			ItemStack input = getItem(arm);
			if (reloaded || !ItemStack.isSameItemSameComponents(cachedInput[arm], input)) {
				cachedInput[arm] = input.isEmpty() ? ItemStack.EMPTY : input.copyWithCount(1);
				recipes[arm] = input.isEmpty() ? null
						: level.recipeAccess().getRecipeFor(ModRecipes.CENTRIFUGING, new SingleRecipeInput(input), level).map(RecipeHolder::value).orElse(null);
			}
		}
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return level != null && ModRecipes.canCentrifuge(level, stack);
	}

	/** Hoppers and pipes serve the lighter arm first, so an automatic factory stays balanced by itself. */
	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, net.minecraft.core.@Nullable Direction side) {
		return super.canPlaceItemThroughFace(slot, stack, side) && (slot >= ARMS || getItem(slot).getCount() <= getItem(1 - slot).getCount());
	}

	@Override
	protected List<ItemStack> displayedItems() {
		return List.of(getItem(0), getItem(1));
	}

	/** Whether it shakes, for the animation. */
	@Override
	protected float detail() {
		return shaking ? 1 : 0;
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
