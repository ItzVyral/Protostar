package fr.vyral.protostar.gadget;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

/**
 * The items that hang on a piece of the stellar armour, whole: with their names and all that players did to them. The only
 * thing that leaves an item is the fuel of a jetpack: the armour holds it itself, so that the engine works as if it were
 * worn alone.
 */
public record SuitModules(List<ItemStackTemplate> items) {
	public static final SuitModules NONE = new SuitModules(List.of());
	public static final Codec<SuitModules> CODEC = ItemStackTemplate.CODEC.listOf().xmap(SuitModules::new, SuitModules::items);

	public static SuitModules of(ItemStack piece) {
		return piece.getOrDefault(ModComponents.SUIT_MODULES, NONE);
	}

	public static boolean has(ItemStack piece, SuitModule module) {
		for (ItemStackTemplate item : of(piece).items) {
			if (item.item().value() instanceof SuitModuleItem found && found.module() == module) {
				return true;
			}
		}
		return false;
	}

	/** Whether an item has its place on a piece, and is not there already. */
	public static boolean fits(EquipmentSlot slot, ItemStack piece, ItemStack item) {
		if (item.is(ModItems.JETPACK)) {
			return slot == EquipmentSlot.CHEST && !piece.has(ModComponents.JETPACK);
		}
		return item.getItem() instanceof SuitModuleItem module && module.module().slot() == slot && !has(piece, module.module());
	}

	/** Hangs one item on a piece. The caller takes it away from where it was. */
	public static void add(ItemStack piece, ItemStack item) {
		ItemStack one = item.copyWithCount(1);
		if (one.is(ModItems.JETPACK)) {
			piece.set(ModComponents.JETPACK, JetpackItem.state(one).withThrusting(false));
			one.remove(ModComponents.JETPACK);
		}
		List<ItemStackTemplate> items = new ArrayList<>(of(piece).items);
		items.add(ItemStackTemplate.fromNonEmptyStack(one));
		piece.set(ModComponents.SUIT_MODULES, new SuitModules(List.copyOf(items)));
	}

	/** Takes the last one back, as it was. Nothing when there is none. */
	public static ItemStack takeLast(ItemStack piece) {
		List<ItemStackTemplate> items = new ArrayList<>(of(piece).items);
		if (items.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack last = items.removeLast().create();
		if (last.is(ModItems.JETPACK)) {
			JetpackState state = JetpackItem.state(piece).withThrusting(false);
			piece.remove(ModComponents.JETPACK);
			if (!state.equals(JetpackState.EMPTY)) {
				last.set(ModComponents.JETPACK, state);
			}
		}
		if (items.isEmpty()) {
			piece.remove(ModComponents.SUIT_MODULES);
		} else {
			piece.set(ModComponents.SUIT_MODULES, new SuitModules(List.copyOf(items)));
		}
		return last;
	}
}
