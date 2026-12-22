package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.GloveActionPayload;
import fr.vyral.protostar.gadget.GloveHoldPayload;
import fr.vyral.protostar.gadget.ToggleHoverPayload;
import fr.vyral.protostar.gadget.ToggleSailPayload;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineViewPayload;
import fr.vyral.protostar.rail.ParcelView;
import fr.vyral.protostar.rail.SorterMenu;
import fr.vyral.protostar.remote.TabletMenu;
import fr.vyral.protostar.remote.TabletView;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {
	public static final ExtendedMenuType<MachineMenu, MachineMenu.OpenData> MACHINE =
			Registry.register(BuiltInRegistries.MENU, Protostar.id("machine"), new ExtendedMenuType<>(MachineMenu::new, MachineMenu.OpenData.STREAM_CODEC));
	public static final MenuType<SorterMenu> SORTER = Registry.register(BuiltInRegistries.MENU, Protostar.id("sorter"), new MenuType<>(SorterMenu::new, FeatureFlags.VANILLA_SET));
	public static final ExtendedMenuType<TabletMenu, TabletView> TABLET =
			Registry.register(BuiltInRegistries.MENU, Protostar.id("tablet"), new ExtendedMenuType<>(TabletMenu::new, TabletView.STREAM_CODEC));

	private ModMenus() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(MachineViewPayload.TYPE, MachineViewPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ParcelView.TYPE, ParcelView.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(TabletView.Payload.TYPE, TabletView.Payload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(GloveHoldPayload.TYPE, GloveHoldPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(GloveActionPayload.TYPE, GloveActionPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ToggleHoverPayload.TYPE, ToggleHoverPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ToggleSailPayload.TYPE, ToggleSailPayload.CODEC);
	}
}
