package fr.vyral.protostar.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;
import team.reborn.energy.api.base.SimpleEnergyStorage;

/** Team Reborn Energy 5.0.0 was built for Minecraft 26.1: these tests prove it still works here. */
public class EnergyApiGameTest {
	@GameTest
	public void committedTransferMovesExactAmount(GameTestHelper helper) {
		SimpleEnergyStorage from = new SimpleEnergyStorage(1000, 0, 80);
		SimpleEnergyStorage to = new SimpleEnergyStorage(1000, 50, 0);
		from.amount = 500;
		long moved = EnergyStorageUtil.move(from, to, Long.MAX_VALUE, null);
		helper.assertValueEqual(50L, moved, "moved energy, limited by the slowest side");
		helper.assertValueEqual(450L, from.amount, "source energy");
		helper.assertValueEqual(50L, to.amount, "target energy");
		helper.succeed();
	}

	@GameTest
	public void abortedTransferChangesNothing(GameTestHelper helper) {
		SimpleEnergyStorage from = new SimpleEnergyStorage(1000, 0, 100);
		SimpleEnergyStorage to = new SimpleEnergyStorage(1000, 100, 0);
		from.amount = 500;
		try (Transaction outer = Transaction.openOuter()) {
			EnergyStorageUtil.move(from, to, 100, outer);
			helper.assertValueEqual(100L, to.amount, "target energy inside the transaction");
		}
		helper.assertValueEqual(500L, from.amount, "source energy after the abort");
		helper.assertValueEqual(0L, to.amount, "target energy after the abort");
		helper.succeed();
	}

	@GameTest
	public void blockLookupFindsStorage(GameTestHelper helper) {
		BlockPos relative = new BlockPos(1, 1, 1);
		helper.setBlock(relative, Blocks.LAPIS_BLOCK);
		BlockPos pos = helper.absolutePos(relative);
		EnergyStorage storage = EnergyStorage.SIDED.find(helper.getLevel(), pos, Direction.UP);
		helper.assertTrue(storage != null, "energy storage should be found on the test block");
		try (Transaction transaction = Transaction.openOuter()) {
			helper.assertValueEqual(100L, storage.insert(5000, transaction), "energy accepted in one go");
			transaction.commit();
		}
		helper.assertValueEqual(100L, EnergyStorage.SIDED.find(helper.getLevel(), pos, Direction.DOWN).getAmount(), "energy seen from another side");
		helper.assertTrue(EnergyStorage.SIDED.find(helper.getLevel(), pos.above(), Direction.UP) == null, "air should not hold energy");
		helper.succeed();
	}

	@GameTest
	public void itemEnergySurvivesSaving(GameTestHelper helper) {
		ItemStack stack = new ItemStack(Items.COPPER_INGOT);
		stack.set(EnergyStorage.ENERGY_COMPONENT, 1234L);
		RegistryOps<Tag> ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Tag saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
		ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
		helper.assertValueEqual(1234L, loaded.get(EnergyStorage.ENERGY_COMPONENT), "energy stored in the item after a save");
		helper.succeed();
	}
}
