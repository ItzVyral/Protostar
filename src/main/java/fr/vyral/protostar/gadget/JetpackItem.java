package fr.vyral.protostar.gadget;

import fr.vyral.protostar.fluid.FluidColors;
import fr.vyral.protostar.machine.MachineTank;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModItems;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Burns hydrogen. Filled by clicking on a tank that holds some. */
public final class JetpackItem extends Item {
	public static final long CAPACITY = 8 * FluidConstants.BUCKET;

	public JetpackItem(Properties properties) {
		super(properties);
	}

	public static JetpackState state(ItemStack stack) {
		return stack.getOrDefault(ModComponents.JETPACK, JetpackState.EMPTY);
	}

	/** Whether an item flies: a jetpack, or a stellar chestplate that carries one. */
	public static boolean flies(ItemStack stack) {
		return stack.is(ModItems.JETPACK) || stack.is(ModItems.STELLAR_CHESTPLATE) && stack.has(ModComponents.JETPACK);
	}

	/** What holds the jetpack worn on the back, or an empty stack. */
	public static ItemStack wornBy(LivingEntity entity) {
		ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
		return flies(chest) ? chest : ItemStack.EMPTY;
	}

	/** Returns the hydrogen that went from the tank to the jetpack. */
	public static long refuel(ItemStack stack, MachineTank tank) {
		if (!tank.variant.isOf(ModFluids.HYDROGEN)) {
			return 0;
		}
		JetpackState state = state(stack);
		long moved = tank.consume(CAPACITY - state.fuel());
		if (moved > 0) {
			stack.set(ModComponents.JETPACK, state.withFuel(state.fuel() + moved));
		}
		return moved;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return true;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(13 * state(stack).ratio());
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return FluidColors.HYDROGEN & 0xFFFFFF;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("item.protostar.jetpack.fuel", Math.round(state(stack).ratio() * 100)).withStyle(ChatFormatting.AQUA));
		lines.accept(Component.translatable("item.protostar.jetpack.lasts", JetpackFlight.ticksLeft(CAPACITY, JetpackFlight.Mode.THRUST) / 20, JetpackFlight.ticksLeft(CAPACITY, JetpackFlight.Mode.HOVER) / 20)
				.withStyle(ChatFormatting.GRAY));
		for (String line : new String[] {"fly", "hover", "slam", "refuel"}) {
			lines.accept(Component.translatable("item.protostar.jetpack.tooltip." + line, Component.keybind("key.jump"), Component.keybind("key.protostar.hover"), Component.keybind("key.sneak"))
					.withStyle(ChatFormatting.GRAY));
		}
	}
}
