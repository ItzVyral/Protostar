package fr.vyral.protostar.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.cinema.Cinema;
import fr.vyral.protostar.client.dome.ClientDomes;
import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.client.dome.DomeRenderer;
import fr.vyral.protostar.client.gadget.GloveClient;
import fr.vyral.protostar.client.gadget.HammerClient;
import fr.vyral.protostar.client.gadget.JetpackClient;
import fr.vyral.protostar.client.gadget.LanceClient;
import fr.vyral.protostar.client.gadget.SuitClient;
import fr.vyral.protostar.client.lens.ClientGates;
import fr.vyral.protostar.client.lens.Iris;
import fr.vyral.protostar.client.lens.LensPass;
import fr.vyral.protostar.client.multiblock.GhostRenderer;
import fr.vyral.protostar.client.music.FightMusic;
import fr.vyral.protostar.client.music.Overture;
import fr.vyral.protostar.client.music.QuietMusic;
import fr.vyral.protostar.client.rail.RailParcels;
import fr.vyral.protostar.client.render.JetpackRenderer;
import fr.vyral.protostar.client.render.LiftedBlockRenderer;
import fr.vyral.protostar.client.render.MachineEffects;
import fr.vyral.protostar.client.render.MachineRenderers;
import fr.vyral.protostar.client.render.PlasmaEffects;
import fr.vyral.protostar.client.render.StarDropRenderer;
import fr.vyral.protostar.client.render.StarTintSource;
import fr.vyral.protostar.client.render.StellarArmorRenderer;
import fr.vyral.protostar.client.screen.BlueprintPicture;
import fr.vyral.protostar.client.screen.FightOverlay;
import fr.vyral.protostar.client.screen.GazeOverlay;
import fr.vyral.protostar.client.screen.MachineScreen;
import fr.vyral.protostar.client.screen.ObservatoryScreen;
import fr.vyral.protostar.client.screen.PlasmaPanel;
import fr.vyral.protostar.client.screen.RaisedWords;
import fr.vyral.protostar.client.screen.SorterScreen;
import fr.vyral.protostar.client.screen.StatusOverlay;
import fr.vyral.protostar.client.screen.TabletScreen;
import fr.vyral.protostar.client.sound.MachineSounds;
import fr.vyral.protostar.client.star.ApheliaSky;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.Finale;
import fr.vyral.protostar.client.star.StarCues;
import fr.vyral.protostar.client.star.StarDebris;
import fr.vyral.protostar.client.star.StarFoodTooltip;
import fr.vyral.protostar.client.star.StarPicture;
import fr.vyral.protostar.client.star.StarRenderer;
import fr.vyral.protostar.client.star.StarSky;
import fr.vyral.protostar.item.StarChartItem;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineViewPayload;
import fr.vyral.protostar.registry.ModEntities;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModMenus;
import fr.vyral.protostar.remote.TabletMenu;
import fr.vyral.protostar.remote.TabletView;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import fr.vyral.protostar.client.water.SlickLook;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

public final class ProtostarClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Protostar.id("main"));
	public static final KeyMapping OBSERVATORY_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.protostar.observatory",
			InputConstants.Type.KEYBOARD, InputConstants.KEY_O, CATEGORY));

	@Override
	@SuppressWarnings("unchecked")
	public void onInitializeClient() {
		MachineRenderers.register();
		SlickLook.initialize();
		ArmorRenderer.register(JetpackRenderer::new, ModItems.JETPACK);
		StarTintSource.register();
		ArmorRenderer.register(StellarArmorRenderer::new, ModItems.STELLAR_HELMET, ModItems.STELLAR_CHESTPLATE, ModItems.STELLAR_LEGGINGS, ModItems.STELLAR_BOOTS);
		JetpackClient.initialize(CATEGORY);
		RailParcels.initialize();
		GloveClient.initialize(CATEGORY);
		LanceClient.initialize();
		SuitClient.initialize(CATEGORY);
		HammerClient.initialize();
		GhostRenderer.initialize();
		PlasmaEffects.initialize();
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> PlasmaPanel.explainItem(stack, lines));
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> StarFoodTooltip.explain(stack, lines));
		PictureInPictureRendererRegistry.register(context -> new BlueprintPicture());
		PictureInPictureRendererRegistry.register(context -> new StarPicture());
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.LIFTED_BLOCK, LiftedBlockRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.STAR_DROP, StarDropRenderer::new);
		MachineBlockEntity.clientEffects = MachineEffects::tick;
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, ModMenus.MACHINE, MachineScreen::new);
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, ModMenus.SORTER, SorterScreen::new);
		ClientPlayNetworking.registerGlobalReceiver(MachineViewPayload.TYPE, (payload, context) -> {
			if (context.player().containerMenu instanceof MachineMenu menu && menu.containerId == payload.containerId()) {
				menu.receive(payload.view());
			}
		});
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, ModMenus.TABLET, TabletScreen::new);
		ClientPlayNetworking.registerGlobalReceiver(TabletView.Payload.TYPE, (payload, context) -> {
			if (context.player().containerMenu instanceof TabletMenu menu && menu.containerId == payload.containerId()) {
				menu.receive(payload.view());
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Protostar.id("machine_status"), StatusOverlay::draw);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Protostar.id("gaze"), GazeOverlay::draw);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Protostar.id("fight"), FightOverlay::draw);
		RaisedWords.initialize();

		LensPass.initialize();
		ClientGates.initialize();
		ClientStars.initialize();
		ClientDomes.initialize();
		ClientFights.initialize();
		DomeRenderer.initialize();
		StarRenderer.initialize();
		ApheliaSky.initialize();
		StarSky.initialize();
		StarCues.initialize();
		StarDebris.initialize();
		Finale.initialize();
		Iris.initialize();
		Cinema.initialize();
		Overture.initialize();
		FightMusic.initialize();
		fr.vyral.protostar.client.music.QuasarMusic.initialize();
		fr.vyral.protostar.client.star.QuasarCues.initialize();
		QuietMusic.initialize();

		StarChartItem.openObservatory = ProtostarClient::openObservatory;
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (OBSERVATORY_KEY.consumeClick()) {
				if (client.player != null) {
					openObservatory();
				}
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(MachineSounds::clear));
	}

	private static void openObservatory() {
		Minecraft.getInstance().gui.setScreen(new ObservatoryScreen());
	}
}
