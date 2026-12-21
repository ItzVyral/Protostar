package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.ToggleHoverPayload;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineViewPayload;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModMenus {
	public static final ExtendedMenuType<MachineMenu, MachineMenu.OpenData> MACHINE =
			Registry.register(BuiltInRegistries.MENU, Protostar.id("machine"), new ExtendedMenuType<>(MachineMenu::new, MachineMenu.OpenData.STREAM_CODEC));

	private ModMenus() {
	}

	public static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(MachineViewPayload.TYPE, MachineViewPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ToggleHoverPayload.TYPE, ToggleHoverPayload.CODEC);
	}
}
