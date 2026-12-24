package fr.vyral.protostar;

import fr.vyral.protostar.cable.CableNetworks;
import fr.vyral.protostar.cinema.Audience;
import fr.vyral.protostar.command.ProtostarCommand;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.DomeIndex;
import fr.vyral.protostar.dome.DomeLift;
import fr.vyral.protostar.dome.DomePayloads;
import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.gadget.HammerPayloads;
import fr.vyral.protostar.gadget.JetpackFlight;
import fr.vyral.protostar.gadget.OrbitalHammer;
import fr.vyral.protostar.gate.GatePayloads;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.hole.Devourer;
import fr.vyral.protostar.hole.Ledgers;
import fr.vyral.protostar.hole.WhiteHoles;
import fr.vyral.protostar.gadget.PlasmaLance;
import fr.vyral.protostar.gadget.StellarSuit;
import fr.vyral.protostar.machine.Banks;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.pipe.PipeNetworks;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.progress.WholeSky;
import fr.vyral.protostar.rail.RailNetworks;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModCreativeTabs;
import fr.vyral.protostar.registry.ModEntities;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModMenus;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.ExoticMatter;
import fr.vyral.protostar.star.QuietNights;
import fr.vyral.protostar.star.StarAccident;
import fr.vyral.protostar.star.StarEater;
import fr.vyral.protostar.star.StarFoods;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarTicket;
import fr.vyral.protostar.story.Memories;
import fr.vyral.protostar.water.Slicks;
import fr.vyral.protostar.water.Sparks;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Protostar implements ModInitializer {
	public static final String MOD_ID = "protostar";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ProtostarConfig.load();
		ModComponents.initialize();
		ModSounds.initialize();
		ModBlocks.initialize();
		ModFluids.initialize();
		ModItems.initialize();
		ModBlockEntities.initialize();
		ModEntities.initialize();
		ModRecipes.initialize();
		ModMenus.initialize();
		ModCreativeTabs.initialize();
		ModCriteria.initialize();
		CoreIndex.initialize();
		Banks.initialize();
		CableNetworks.initialize();
		PipeNetworks.initialize();
		RailNetworks.initialize();
		JetpackFlight.initialize();
		GravityGlove.initialize();
		PlasmaLance.initialize();
		StellarSuit.initialize();
		HammerPayloads.initialize();
		OrbitalHammer.initialize();
		StarFoods.initialize();
		StarPayloads.initialize();
		GatePayloads.initialize();
		StarIndex.initialize();
		StarTicket.initialize();
		DomePayloads.initialize();
		DomeIndex.initialize();
		DomeLift.initialize();
		StarAccident.initialize();
		StarEater.initialize();
		ExoticMatter.initialize();
		fr.vyral.protostar.star.QuasarShards.initialize();
		QuietNights.initialize();
		WholeSky.initialize();
		Memories.initialize();
		Audience.initialize();
		Aphelion.initialize();
		Ledgers.initialize();
		WhiteHoles.initialize();
		Devourer.initialize();
		Slicks.initialize();
		Sparks.initialize();
		ProtostarCommand.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
