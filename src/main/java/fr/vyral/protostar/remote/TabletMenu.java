package fr.vyral.protostar.remote;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModMenus;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The list of a tablet. It holds no item: only buttons, each checked again by the server. */
public final class TabletMenu extends AbstractContainerMenu {
	/** Buttons from 0 open a machine, buttons from here forget it. */
	public static final int FORGET = 100;
	private static final int REFRESH_INTERVAL = 10;

	private final Player player;
	private TabletView view;
	private int age;

	public TabletMenu(int containerId, Inventory inventory, TabletView view) {
		super(ModMenus.TABLET, containerId);
		this.player = inventory.player;
		this.view = view;
	}

	public static void open(ServerPlayer player) {
		player.openMenu(new ExtendedMenuProvider<TabletView>() {
			@Override
			public TabletView getScreenOpeningData(ServerPlayer viewer) {
				return look(viewer);
			}

			@Override
			public Component getDisplayName() {
				return RemoteAccess.heldBy(player).getHoverName();
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player viewer) {
				return new TabletMenu(containerId, inventory, look(player));
			}
		});
	}

	static TabletView look(ServerPlayer player) {
		List<TabletView.Row> rows = new ArrayList<>();
		for (MachineLink link : RemoteAccess.links(RemoteAccess.heldBy(player))) {
			RemoteAccess.Answer answer = RemoteAccess.ask(player, link);
			MachineBlockEntity machine = RemoteAccess.find(player, link);
			int distance = answer == RemoteAccess.Answer.OTHER_DIMENSION ? 0 : (int) Math.sqrt(player.distanceToSqr(Vec3.atCenterOf(link.place().pos())));
			rows.add(machine == null ? new TabletView.Row(link.block(), link.place().pos(), answer, MachineStatus.WAITING_INPUT, 0, -1, distance)
					: new TabletView.Row(link.block(), link.place().pos(), answer, machine.status(), machine.view().statusValue(),
							machine.view().capacity() == 0 ? -1 : Math.round(50F * machine.view().energy() / machine.view().capacity()) / 50F, distance));
		}
		return new TabletView(List.copyOf(rows));
	}

	public TabletView view() {
		return view;
	}

	public void receive(TabletView received) {
		view = received;
	}

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (++age % REFRESH_INTERVAL == 0) {
			refresh();
		}
	}

	private void refresh() {
		if (player instanceof ServerPlayer serverPlayer) {
			TabletView now = look(serverPlayer);
			if (!now.equals(view)) {
				view = now;
				ServerPlayNetworking.send(serverPlayer, new TabletView.Payload(containerId, now));
			}
		}
	}

	/** The client only sends the number of a line. What it stands for is read from the tablet that is really in hand. */
	@Override
	public boolean clickMenuButton(Player clicker, int button) {
		if (!(clicker instanceof ServerPlayer serverPlayer)) {
			return false;
		}
		ItemStack tablet = RemoteAccess.heldBy(serverPlayer);
		List<MachineLink> links = RemoteAccess.links(tablet);
		int index = button >= FORGET ? button - FORGET : button;
		if (index < 0 || index >= links.size()) {
			return false;
		}
		MachineLink link = links.get(index);
		if (button >= FORGET) {
			tablet.set(ModComponents.MACHINE_LINKS, links.stream().filter(other -> !other.equals(link)).toList());
			refresh();
			return true;
		}
		MachineBlockEntity machine = RemoteAccess.find(serverPlayer, link);
		if (machine == null) {
			refresh();
			return false;
		}
		machine.openFromAfar(serverPlayer, link);
		ModCriteria.MACHINE_EVENT.trigger(serverPlayer, "remote_opened");
		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player mover, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player viewer) {
		return viewer.getMainHandItem().is(ModItems.LINK_TABLET) || viewer.getOffhandItem().is(ModItems.LINK_TABLET);
	}
}
