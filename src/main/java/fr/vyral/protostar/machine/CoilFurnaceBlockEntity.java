package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.registry.ModTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Cooks three items side by side under the same coils: heating them once for three is what makes it worth it. */
public final class CoilFurnaceBlockEntity extends PoweredMachineBlockEntity {
	public static final int LANES = 3;
	private static final int HEATING_USE = 10;
	private static final int LANE_USE = 10;
	/** Compared to a vanilla furnace, once the coils are white hot. */
	private static final float COOKING_SPEED = 1F / 0.6F;

	private final Lane[] lanes = {new Lane(0), new Lane(1), new Lane(2)};
	private float experience;

	public CoilFurnaceBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.COIL_FURNACE, MachineKind.COIL_FURNACE, pos, state, 300, 400);
	}

	@Override
	protected void work(ServerLevel level) {
		spreadInputs();
		int cooking = 0;
		MachineStatus trouble = MachineStatus.WAITING_INPUT;
		for (Lane lane : lanes) {
			MachineStatus laneTrouble = lane.prepare(level);
			if (laneTrouble == null) {
				cooking++;
			} else if (laneTrouble.signal() == Signal.BLOCKED) {
				trouble = laneTrouble;
			}
		}
		if (cooking == 0) {
			coast();
			report(trouble, 0);
			return;
		}
		drive(HEATING_USE + LANE_USE * cooking);
		for (Lane lane : lanes) {
			if (lane.ready) {
				lane.cook(level);
			}
		}
		reportDriving();
	}

	/** Shares a stack with the empty lanes, so that a hopper on one side is enough to feed all three. */
	private void spreadInputs() {
		for (int empty = 0; empty < LANES; empty++) {
			if (!getItem(empty).isEmpty()) {
				continue;
			}
			int fullest = -1;
			for (int slot = 0; slot < LANES; slot++) {
				if (getItem(slot).getCount() > 1 && (fullest < 0 || getItem(slot).getCount() > getItem(fullest).getCount())) {
					fullest = slot;
				}
			}
			if (fullest >= 0) {
				setItem(empty, getItem(fullest).split(getItem(fullest).getCount() / 2));
			}
		}
	}

	private final class Lane {
		private final int slot;
		private float progress;
		private boolean ready;
		private ItemStack cachedInput = ItemStack.EMPTY;
		private int cachedGeneration;
		private @Nullable SmeltingRecipe recipe;
		private ItemStack result = ItemStack.EMPTY;

		private Lane(int slot) {
			this.slot = slot;
		}

		/** Returns null when the lane can cook, or the reason why it cannot. */
		private @Nullable MachineStatus prepare(ServerLevel level) {
			ready = false;
			ItemStack input = getItem(slot);
			if (input.isEmpty()) {
				progress = 0;
				return MachineStatus.WAITING_INPUT;
			}
			if (cachedGeneration != ModRecipes.generation() || !ItemStack.isSameItemSameComponents(cachedInput, input)) {
				// Another item starts from scratch. After loading, nothing is cached yet: the saved progress still counts.
				if (!cachedInput.isEmpty() && !ItemStack.isSameItemSameComponents(cachedInput, input)) {
					progress = 0;
				}
				cachedGeneration = ModRecipes.generation();
				cachedInput = input.copyWithCount(1);
				recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(input), level).map(RecipeHolder::value).orElse(null);
				result = recipe == null ? ItemStack.EMPTY : recipe.assemble(new SingleRecipeInput(input));
			}
			if (recipe == null || result.isEmpty()) {
				progress = 0;
				return MachineStatus.NO_RECIPE;
			}
			if (!canFit(result, slot + LANES)) {
				return MachineStatus.OUTPUT_FULL;
			}
			ready = true;
			return null;
		}

		private void cook(ServerLevel level) {
			progress += pace() * COOKING_SPEED / Math.max(1, recipe.cookingTime());
			if (progress >= 1) {
				progress = 0;
				if (cachedInput.is(ModTags.METAL_DUSTS)) {
					celebrate(level, "dust_smelted");
				}
				addTo(slot + LANES, result);
				getItem(slot).shrink(1);
				experience += recipe.experience();
				setChanged();
			}
		}
	}

	@Override
	public void onOutputTaken(ServerPlayer player) {
		int whole = Mth.floor(experience);
		if (player.getRandom().nextFloat() < experience - whole) {
			whole++;
		}
		experience = 0;
		if (whole > 0) {
			ExperienceOrb.award(player.level(), Vec3.atCenterOf(worldPosition).add(0, 0.6, 0), whole);
		}
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return level != null && level.recipeAccess().propertySet(RecipePropertySet.FURNACE_INPUT).test(stack);
	}

	@Override
	protected List<ItemStack> displayedItems() {
		return List.of(shown(0), shown(1), shown(2));
	}

	/** The item being cooked, or the last finished one while nobody took it. */
	private ItemStack shown(int lane) {
		return getItem(lane).isEmpty() ? getItem(lane + LANES) : getItem(lane);
	}

	@Override
	protected float[] progress() {
		return new float[] {lanes[0].progress, lanes[1].progress, lanes[2].progress};
	}

	@Override
	protected float[] saveWork() {
		return new float[] {momentum, lanes[0].progress, lanes[1].progress, lanes[2].progress, experience};
	}

	@Override
	protected void loadWork(float[] work) {
		momentum = work[0];
		for (int lane = 0; lane < LANES; lane++) {
			lanes[lane].progress = work[lane + 1];
		}
		experience = work[4];
	}
}
