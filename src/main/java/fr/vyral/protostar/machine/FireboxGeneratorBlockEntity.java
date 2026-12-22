package fr.vyral.protostar.machine;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.registry.ModBlockEntities;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;

/**
 * Burns fuel. The firebox warms up slowly, and a hot firebox gives four times more energy than a cold one:
 * keeping the fire alive is worth it. When the reserve is full the fire is banked, and no fuel is wasted.
 */
public final class FireboxGeneratorBlockEntity extends MachineBlockEntity {
	public static final int COLD_OUTPUT = 10;
	public static final int HOT_OUTPUT = 40;
	private static final float WARMING = 1F / 600;
	private static final float COOLING = 1F / 1200;
	private static final int FUEL_SLOT = 0;

	private float heat;
	private float burnLeft;
	private float burnTotal;
	private int rate;
	private boolean wasHot;

	public FireboxGeneratorBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.FIREBOX_GENERATOR, MachineKind.FIREBOX_GENERATOR, pos, state);
	}

	@Override
	protected void work(ServerLevel level) {
		rate = 0;
		int output = output();
		if (energy.room() < output) {
			heat = Math.max(0, heat - COOLING / 2);
			report(MachineStatus.ENERGY_FULL, 0);
			return;
		}
		if (burnLeft <= 0 && !lightFuel(level)) {
			heat = Math.max(0, heat - COOLING);
			report(MachineStatus.NO_FUEL, 0);
			return;
		}
		burnLeft = Math.max(0, burnLeft - modifiers.energyUse());
		rate = (int) energy.produce(output);
		heat = Math.min(1, heat + WARMING);
		boolean hot = heat >= 1;
		if (hot && !wasHot) {
			celebrate(level, "firebox_hot");
		}
		wasHot = hot;
		report(hot ? MachineStatus.RUNNING : MachineStatus.WARMING_UP, Math.round(heat * 100));
	}

	private int output() {
		return Math.round(Mth.lerp(heat, COLD_OUTPUT, HOT_OUTPUT) * modifiers.speed() * ProtostarConfig.get().generatorOutput());
	}

	private boolean lightFuel(ServerLevel level) {
		ItemStack fuel = getItem(FUEL_SLOT);
		int burn = fuel.isEmpty() ? 0 : burnTime(level, fuel);
		if (burn <= 0) {
			return false;
		}
		ItemStackTemplate remainder = fuel.getItem().getCraftingRemainder();
		if (remainder != null && fuel.getCount() == 1) {
			setItem(FUEL_SLOT, remainder.create());
		} else if (remainder != null) {
			// Fuels that leave a container do not stack in vanilla. Keep the rest safe if a mod changes that.
			fuel.shrink(1);
			net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(), remainder.create());
		} else {
			fuel.shrink(1);
		}
		setChanged();
		burnLeft = burn;
		burnTotal = burn;
		return true;
	}

	private int burnTime(ServerLevel level, ItemStack fuel) {
		return burnTime(level, this, fuel);
	}

	/** How long an item burns in a machine. The game lets data packs decide, depending on the machine. */
	public static int burnTime(ServerLevel level, MachineBlockEntity machine, ItemStack fuel) {
		LootContext context = new LootContext.Builder(new LootParams.Builder(level)
				.withParameter(LootContextParams.BLOCK_STATE, machine.getBlockState())
				.withParameter(LootContextParams.BLOCK_ENTITY, machine)
				.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(machine.getBlockPos()))
				.withParameter(LootContextParams.CONTAINER, machine)
				.create(LootContextParamSets.CONTAINER_PROCESS)).create(Optional.empty());
		return ResolvableInt.getFromItem(fuel, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return stack.has(DataComponents.COOKING_FUEL);
	}

	@Override
	protected float intensity() {
		return heat;
	}

	@Override
	protected float secondaryGauge() {
		return burnTotal <= 0 ? 0 : burnLeft / burnTotal;
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return rate;
	}

	@Override
	protected float[] saveWork() {
		return new float[] {heat, burnLeft, burnTotal};
	}

	@Override
	protected void loadWork(float[] work) {
		heat = Math.clamp(work[0], 0F, 1F);
		burnLeft = work[1];
		burnTotal = work[2];
		wasHot = heat >= 1;
	}
}
