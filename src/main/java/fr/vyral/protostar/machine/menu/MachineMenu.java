package fr.vyral.protostar.machine.menu;

import fr.vyral.protostar.item.ModuleItem;
import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.SlotSpec;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModMenus;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.remote.MachineLink;
import fr.vyral.protostar.remote.RemoteAccess;
import fr.vyral.protostar.remote.TabletMenu;
import fr.vyral.protostar.star.StarEater;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipePropertySet;
import org.jspecify.annotations.Nullable;

/** The one menu used by all machines. Slots come from the {@link MachineKind}, the rest from a {@link MachineView}. */
public final class MachineMenu extends AbstractContainerMenu {
	public static final int INVENTORY_Y = 96;
	/** Modules and sides live in a side panel, right of the main one. */
	public static final int PANEL_X = 180;
	public static final int MODULES_X = PANEL_X + 13;
	public static final int MODULES_Y = 20;

	/** Buttons 0 to 5 change a side forwards, 6 to 11 backwards, 12 opens every side again. */
	private static final int SIDES = 6;
	public static final int RESET_BUTTON = SIDES * 2;
	/** Goes back to the list of the tablet. */
	public static final int BACK_BUTTON = RESET_BUTTON + 1;
	/** From here on, the buttons that only one kind of machine has. */
	public static final int OWN_BUTTONS = 32;

	private final MachineKind kind;
	private final Container items;
	private final Container modules;
	private final Player player;
	private final @Nullable MachineBlockEntity machine;
	private MachineView view;
	private final boolean remote;
	private final @Nullable MachineLink link;

	/** @param remote opened through a tablet */
	public record OpenData(MachineKind kind, MachineView view, boolean remote) {
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenData> STREAM_CODEC =
				StreamCodec.composite(MachineKind.STREAM_CODEC, OpenData::kind, MachineView.STREAM_CODEC, OpenData::view, ByteBufCodecs.BOOL, OpenData::remote, OpenData::new);
	}

	/** Client side: the containers are filled by the server. */
	public MachineMenu(int containerId, Inventory inventory, OpenData data) {
		this(containerId, inventory, data.kind, new SimpleContainer(data.kind.slots().size()), new SimpleContainer(MachineKind.UPGRADE_SLOTS), null, data.view, data.remote, null);
	}

	public MachineMenu(int containerId, Inventory inventory, MachineBlockEntity machine) {
		this(containerId, inventory, machine.kind(), machine, machine.modules(), machine, machine.view(), false, null);
	}

	/** Through a tablet, for as long as it may reach this machine. */
	public MachineMenu(int containerId, Inventory inventory, MachineBlockEntity machine, MachineLink link) {
		this(containerId, inventory, machine.kind(), machine, machine.modules(), machine, machine.view(), true, link);
	}

	private MachineMenu(int containerId, Inventory inventory, MachineKind kind, Container items, Container modules, @Nullable MachineBlockEntity machine, MachineView view,
			boolean remote, @Nullable MachineLink link) {
		super(ModMenus.MACHINE, containerId);
		this.kind = kind;
		this.items = items;
		this.modules = modules;
		this.player = inventory.player;
		this.machine = machine;
		this.view = view;
		this.remote = remote;
		this.link = link;
		for (int index = 0; index < kind.slots().size(); index++) {
			addSlot(new MachineSlot(items, index, kind.slots().get(index)));
		}
		for (int index = 0; index < MachineKind.UPGRADE_SLOTS; index++) {
			addSlot(new ModuleSlot(modules, index, MODULES_X + index % 2 * 18, MODULES_Y + index / 2 * 18));
		}
		addStandardInventorySlots(inventory, 8, INVENTORY_Y);
	}

	private final class MachineSlot extends Slot {
		private final SlotSpec spec;

		private MachineSlot(Container container, int index, SlotSpec spec) {
			super(container, index, spec.x(), spec.y(), switch (spec.role()) {
				case INPUT -> Section.INPUT;
				case FUEL -> Section.FUEL;
				case OUTPUT -> Section.RESULT;
			});
			this.spec = spec;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return !remote && switch (spec.role()) {
				case OUTPUT -> false;
				case FUEL -> stack.has(DataComponents.COOKING_FUEL);
				case INPUT -> kind == MachineKind.ROLLER_MILL ? ModRecipes.canMill(player.level(), stack)
						: kind == MachineKind.CENTRIFUGE ? ModRecipes.canCentrifuge(player.level(), stack)
						: kind == MachineKind.STAR_ANCHOR ? !StarEater.holdsSomething(stack)
						: kind == MachineKind.STAR_FORGE ? StarForgeBlockEntity.mayLay(player.level(), container, getContainerSlot(), stack)
						: kind == MachineKind.PLASMA_CHAMBER ? ModRecipes.canVaporize(player.level(), stack)
						: player.level().recipeAccess().propertySet(RecipePropertySet.FURNACE_INPUT).test(stack);
			};
		}

		@Override
		public boolean mayPickup(Player taker) {
			return !remote && !(machine != null ? machine.locked(getContainerSlot()) : kind == MachineKind.STAR_FORGE && spec.role() == SlotSpec.Role.INPUT && getContainerSlot() != StarForgeBlockEntity.FLASKS && view.dial(StarForgeBlockEntity.DIAL_PHASE) != StarForgeBlockEntity.IDLE);
		}

		@Override
		public void onTake(Player taker, ItemStack carried) {
			if (spec.role() == SlotSpec.Role.OUTPUT && machine != null && taker instanceof ServerPlayer serverPlayer) {
				machine.onOutputTaken(serverPlayer);
			}
			super.onTake(taker, carried);
		}
	}

	private final class ModuleSlot extends Slot {
		private ModuleSlot(Container container, int index, int x, int y) {
			super(container, index, x, y, Section.EQUIPMENT);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return !remote && stack.getItem() instanceof ModuleItem module && kind.supports(module.type());
		}

		@Override
		public boolean mayPickup(Player taker) {
			return !remote;
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public void setByPlayer(ItemStack stack) {
			super.setByPlayer(stack);
			if (!stack.isEmpty() && player instanceof ServerPlayer serverPlayer) {
				ModCriteria.MACHINE_EVENT.trigger(serverPlayer, "module_installed");
			}
		}
	}

	public MachineKind kind() {
		return kind;
	}

	public boolean remote() {
		return remote;
	}

	public MachineView view() {
		return view;
	}

	public void receive(MachineView received) {
		view = received;
	}

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (machine != null && player instanceof ServerPlayer serverPlayer) {
			MachineView now = machine.view();
			if (!now.equals(view)) {
				view = now;
				ServerPlayNetworking.send(serverPlayer, new MachineViewPayload(containerId, now));
			}
		}
	}

	public static int buttonFor(RelativeSide side, boolean backwards) {
		return side.ordinal() + (backwards ? SIDES : 0);
	}

	/** Vanilla already checked that this menu is the one the player has open, and that the machine is within reach. */
	@Override
	public boolean clickMenuButton(Player clicker, int button) {
		if (remote && button == BACK_BUTTON && clicker instanceof ServerPlayer serverPlayer) {
			TabletMenu.open(serverPlayer);
			return true;
		}
		if (machine != null && button >= OWN_BUTTONS && clicker instanceof ServerPlayer serverPlayer) {
			return machine.pressButton(serverPlayer, button - OWN_BUTTONS);
		}
		if (machine == null || button < 0 || button > RESET_BUTTON) {
			return false;
		}
		if (button == RESET_BUTTON) {
			machine.setFaces(fr.vyral.protostar.machine.FaceLayout.OPEN);
			return true;
		}
		RelativeSide side = RelativeSide.byIndex(button % SIDES);
		FaceMode next = kind.nextMode(machine.faces().get(side), button >= SIDES);
		machine.setFaces(machine.faces().with(side, next));
		if (clicker instanceof ServerPlayer serverPlayer) {
			ModCriteria.MACHINE_EVENT.trigger(serverPlayer, "side_tuned");
		}
		return true;
	}

	/** A star eats at once whatever comes in: a click made too fast must not cost a sword. By hand, everything goes. */
	private boolean mayRushIn(ItemStack stack) {
		return kind != MachineKind.STAR_ANCHOR || StarEater.isPlainFood(player.level().registryAccess(), stack);
	}

	@Override
	public ItemStack quickMoveStack(Player mover, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem() || remote && index < kind.slots().size() + MachineKind.UPGRADE_SLOTS) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		int machineEnd = kind.slots().size();
		int modulesEnd = machineEnd + MachineKind.UPGRADE_SLOTS;
		if (index < modulesEnd) {
			if (!moveItemStackTo(stack, modulesEnd, slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else if (!moveItemStackTo(stack, machineEnd, modulesEnd, false) && !(mayRushIn(stack) && moveItemStackTo(stack, 0, machineEnd, false))) {
			int hotbar = slots.size() - 9;
			boolean moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false) : moveItemStackTo(stack, modulesEnd, hotbar, false);
			if (!moved) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(mover, stack);
		return original;
	}

	@Override
	public boolean stillValid(Player viewer) {
		if (link != null) {
			return viewer instanceof ServerPlayer serverPlayer && RemoteAccess.find(serverPlayer, link) == machine;
		}
		return items.stillValid(viewer);
	}
}
