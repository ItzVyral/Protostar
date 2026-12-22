package fr.vyral.protostar.rail;

import fr.vyral.protostar.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Five examples and one switch. Clicking with an item shows it to the sorter, without giving it. */
public final class SorterMenu extends AbstractContainerMenu {
	public static final int INVENTORY_Y = 96;
	public static final int FAMILY_BUTTON = 0;
	/** The examples hang in an arc around the crystal. */
	public static final int[][] SAMPLE_PLACES = {{44, 38}, {60, 24}, {80, 18}, {100, 24}, {116, 38}};
	private static final int LISTEN_INTERVAL = 10;

	private final Container samples;
	private final ContainerData data;
	private final @Nullable SorterBlockEntity sorter;
	private int age;

	/** Client side: the contents are filled by the server. */
	public SorterMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, null);
	}

	public SorterMenu(int containerId, Inventory inventory, @Nullable SorterBlockEntity sorter) {
		super(ModMenus.SORTER, containerId);
		this.sorter = sorter;
		this.samples = new SimpleContainer(SorterBlockEntity.SAMPLES);
		this.data = new SimpleContainerData(3);
		refresh();
		for (int index = 0; index < SAMPLE_PLACES.length; index++) {
			addSlot(new Slot(samples, index, SAMPLE_PLACES[index][0], SAMPLE_PLACES[index][1], Slot.Section.EQUIPMENT) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return false;
				}

				@Override
				public boolean mayPickup(Player player) {
					return false;
				}

				@Override
				public boolean isFake() {
					return true;
				}
			});
		}
		addStandardInventorySlots(inventory, 8, INVENTORY_Y);
		addDataSlots(data);
	}

	private void refresh() {
		if (sorter != null) {
			for (int slot = 0; slot < SorterBlockEntity.SAMPLES; slot++) {
				if (!ItemStack.matches(samples.getItem(slot), sorter.samples().get(slot))) {
					samples.setItem(slot, sorter.samples().get(slot).copy());
				}
			}
			data.set(0, sorter.families() ? 1 : 0);
			if (age++ % LISTEN_INTERVAL == 0) {
				SorterBlockEntity.Resonance resonance = sorter.listen();
				data.set(1, resonance.containers());
				data.set(2, resonance.kinds());
			}
		}
	}

	public boolean families() {
		return data.get(0) != 0;
	}

	/** Chests or machines touching the sorter. */
	public int containers() {
		return data.get(1);
	}

	/** Different items they hold. */
	public int kinds() {
		return data.get(2);
	}

	public boolean hasSamples() {
		return !samples.isEmpty();
	}

	@Override
	public void broadcastChanges() {
		refresh();
		super.broadcastChanges();
	}

	@Override
	public void clicked(int slotIndex, int button, ContainerInput input, Player player) {
		if (slotIndex >= 0 && slotIndex < SorterBlockEntity.SAMPLES) {
			if (input == ContainerInput.PICKUP && sorter != null) {
				show(slotIndex, getCarried());
			}
			return;
		}
		super.clicked(slotIndex, button, input, player);
	}

	private void show(int slot, ItemStack example) {
		if (sorter != null) {
			sorter.setSample(slot, example);
			refresh();
		}
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (sorter == null || button != FAMILY_BUTTON) {
			return false;
		}
		sorter.setFamilies(!sorter.families());
		return true;
	}

	/** Shift-clicking an item of the inventory adds it to the examples. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		ItemStack stack = slots.get(index).getItem();
		if (index >= SorterBlockEntity.SAMPLES && !stack.isEmpty() && sorter != null && sorter.samples().stream().noneMatch(sample -> sample.is(stack.getItem()))) {
			for (int slot = 0; slot < SorterBlockEntity.SAMPLES; slot++) {
				if (sorter.samples().get(slot).isEmpty()) {
					show(slot, stack);
					break;
				}
			}
		}
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return sorter == null || sorter.stillValid(player);
	}
}
