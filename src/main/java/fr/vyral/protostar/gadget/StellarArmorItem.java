package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.star.StarLink;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorType;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** A piece of armour in the colour of a star. Modules are clicked onto it in the inventory, like into a bundle. */
public class StellarArmorItem extends Item {
	private static final int LINK_INTERVAL = 100;

	private final ArmorType type;

	public StellarArmorItem(ArmorType type, Properties properties) {
		super(properties);
		this.type = type;
	}

	public EquipmentSlot slot() {
		return type.getSlot();
	}

	/** The one that holds the energy of the whole armour. It only takes: a battery is cheaper to carry. */
	public static final class Chestplate extends StellarArmorItem implements SimpleEnergyItem {
		public static final long CAPACITY = 1_000_000;
		private static final long INPUT = 20_000;

		public Chestplate(Properties properties) {
			super(ArmorType.CHESTPLATE, properties);
		}

		@Override
		public long getEnergyCapacity(ItemStack stack) {
			return CAPACITY;
		}

		@Override
		public long getEnergyMaxInput(ItemStack stack) {
			return INPUT;
		}

		@Override
		public long getEnergyMaxOutput(ItemStack stack) {
			return 0;
		}

		@Override
		public boolean isBarVisible(ItemStack stack) {
			return true;
		}

		@Override
		public int getBarWidth(ItemStack stack) {
			return Math.round(13F * getStoredEnergy(stack) / CAPACITY);
		}

		@Override
		public int getBarColor(ItemStack stack) {
			return 0x4DE1FF;
		}
	}

	/** Takes the colour of its star again from time to time, worn or not. */
	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (owner.tickCount % LINK_INTERVAL == 0) {
			StarLink.refresh(level.getServer(), stack);
		}
	}

	// ---- Modules

	@Override
	public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess carried) {
		if (!slot.allowModification(player)) {
			return false;
		}
		if (action == ClickAction.PRIMARY && isModule(other)) {
			if (SuitModules.fits(slot(), self, other)) {
				SuitModules.add(self, other);
				other.shrink(1);
				click(player, 1.2F);
				changed(player);
			} else {
				player.playSound(SoundEvents.BUNDLE_INSERT_FAIL);
			}
			return true;
		}
		if (action == ClickAction.SECONDARY && other.isEmpty()) {
			ItemStack taken = SuitModules.takeLast(self);
			if (!taken.isEmpty()) {
				carried.set(taken);
				click(player, 0.9F);
				changed(player);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean overrideStackedOnOther(ItemStack self, Slot slot, ClickAction action, Player player) {
		ItemStack other = slot.getItem();
		if (action == ClickAction.PRIMARY && isModule(other) && SuitModules.fits(slot(), self, other) && slot.allowModification(player)) {
			ItemStack one = slot.safeTake(1, 1, player);
			if (!one.isEmpty()) {
				SuitModules.add(self, one);
				click(player, 1.2F);
				changed(player);
			}
			return true;
		}
		if (action == ClickAction.SECONDARY && other.isEmpty() && !SuitModules.of(self).items().isEmpty()) {
			ItemStack next = SuitModules.of(self).items().getLast().create();
			if (slot.mayPlace(next) && slot.getMaxStackSize(next) > 0) {
				slot.setByPlayer(SuitModules.takeLast(self));
				click(player, 0.9F);
				changed(player);
			}
			return true;
		}
		return false;
	}

	private static boolean isModule(ItemStack stack) {
		return stack.is(ModItems.JETPACK) || stack.getItem() instanceof SuitModuleItem;
	}

	private static void click(Player player, float pitch) {
		player.playSound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 0.7F, pitch);
	}

	private static void changed(Player player) {
		player.containerMenu.slotsChanged(player.getInventory());
	}

	// ---- Words

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		StarLink link = StarLink.of(stack);
		lines.accept(Component.translatable(link == null || link.out() ? "item.protostar.stellar.cold" : "item.protostar.stellar.bound").withColor((link == null ? StarLink.COLD : link.color()) & 0xFFFFFF));
		if (this instanceof Chestplate chestplate) {
			lines.accept(Component.translatable("item.protostar.gravity_glove.energy", Math.round(100F * chestplate.getStoredEnergy(stack) / Chestplate.CAPACITY)).withStyle(ChatFormatting.AQUA));
			if (stack.has(ModComponents.JETPACK)) {
				lines.accept(Component.translatable("item.protostar.jetpack.fuel", Math.round(JetpackItem.state(stack).ratio() * 100)).withStyle(ChatFormatting.AQUA));
			}
		}
		for (ItemStackTemplate module : SuitModules.of(stack).items()) {
			lines.accept(Component.translatable("item.protostar.stellar.module", module.create().getHoverName()).withStyle(ChatFormatting.GOLD));
		}
		lines.accept(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable(SuitModules.of(stack).items().isEmpty() ? "item.protostar.stellar.how" : "item.protostar.stellar.take").withStyle(ChatFormatting.DARK_GRAY));
	}
}
