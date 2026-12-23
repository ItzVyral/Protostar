package fr.vyral.protostar.machine;

import fr.vyral.protostar.recipe.CentrifugingRecipe;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModRecipes;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * Two buckets on a spinning arm, and oxygen blown through the ore: three dusts instead of two.
 * With the same weight on both sides it runs smoothly. Unbalanced, it shakes and only reaches a third of its speed.
 *
 * <p>Its drum also parts a spoiled water from its hydrogen, with or without ore on the arms: clean water, and a little hydrogen.
 */
public final class CentrifugeBlockEntity extends PoweredMachineBlockEntity {
	private static final int ARMS = 2;
	private static final int ENERGY_USE = 60;
	private static final float SHAKING_PACE = 1F / 3;
	public static final int OXYGEN = 0;
	public static final int SPOILED = 1;
	public static final int CLEAN = 2;
	public static final int HYDROGEN = 3;
	/** One bucket every ten seconds at full speed. */
	private static final int SIP_TICKS = 10;
	private static final long SIP = FluidConstants.BUCKET / 20;
	private static final long RESCUED = SIP / 5;

	private final ItemStack[] cachedInput = {ItemStack.EMPTY, ItemStack.EMPTY};
	private final @Nullable CentrifugingRecipe[] recipes = new CentrifugingRecipe[ARMS];
	private int cachedGeneration;
	private float progress;
	private boolean shaking;
	private float washing;
	/** What the next turn of the ore costs, as last seen by {@link #oreTrouble}. */
	private long oxygen;
	private int time;

	public CentrifugeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.CENTRIFUGE, MachineKind.CENTRIFUGE, pos, state, 160, 200);
	}

	@Override
	protected void work(ServerLevel level) {
		MachineStatus trouble = oreTrouble(level);
		boolean canWash = tanks.get(SPOILED).amount >= SIP;
		boolean washes = canWash && tanks.get(CLEAN).room() >= SIP && tanks.get(HYDROGEN).room() >= RESCUED;
		if (trouble != null && !washes) {
			coast();
			report(canWash && trouble != MachineStatus.WAITING_OXYGEN ? MachineStatus.OUTPUT_FULL : trouble, 0);
			return;
		}
		drive(ENERGY_USE);
		if (washes) {
			wash(level);
		}
		if (trouble == null) {
			spin(level);
		}
		if (trouble == null && shaking && momentum > 0.3F) {
			report(MachineStatus.UNBALANCED, 0);
		} else if (trouble != null && momentum > 0.5F) {
			report(MachineStatus.WASHING_WATER, 0);
		} else {
			reportDriving();
		}
	}

	private void wash(ServerLevel level) {
		washing += pace() / SIP_TICKS;
		if (washing >= 1) {
			washing = 0;
			tanks.get(SPOILED).consume(SIP);
			tanks.get(CLEAN).produce(FluidVariant.of(Fluids.WATER), SIP);
			tanks.get(HYDROGEN).produce(FluidVariant.of(ModFluids.HYDROGEN), RESCUED);
		}
	}

	/** Why the ore on the arms does not turn, or null when it does. */
	private @Nullable MachineStatus oreTrouble(ServerLevel level) {
		refreshRecipes(level);
		boolean first = recipes[0] != null;
		boolean second = recipes[1] != null;
		if (!first && !second) {
			progress = 0;
			shaking = false;
			return getItem(0).isEmpty() && getItem(1).isEmpty() ? MachineStatus.WAITING_INPUT : MachineStatus.NO_RECIPE;
		}
		oxygen = 0;
		time = 0;
		for (int arm = 0; arm < ARMS; arm++) {
			CentrifugingRecipe recipe = recipes[arm];
			if (recipe != null) {
				if (!canFit(recipe.result().create(), arm + ARMS)) {
					shaking = false;
					return MachineStatus.OUTPUT_FULL;
				}
				oxygen += recipe.oxygen();
				time = Math.max(time, recipe.time());
			}
		}
		if (tanks.get(OXYGEN).amount < oxygen) {
			shaking = false;
			return MachineStatus.WAITING_OXYGEN;
		}
		shaking = !first || !second || Math.abs(getItem(0).getCount() - getItem(1).getCount()) > 1;
		return null;
	}

	private void spin(ServerLevel level) {
		progress += pace() * (shaking ? SHAKING_PACE : 1) / time;
		if (progress >= 1) {
			progress = 0;
			tanks.get(OXYGEN).consume(oxygen);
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
		return new float[] {momentum, progress, washing};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		progress = work[1];
		washing = work[2];
	}
}
