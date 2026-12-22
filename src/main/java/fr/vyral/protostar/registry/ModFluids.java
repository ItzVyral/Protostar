package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.fluid.GasFluid;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;

public final class ModFluids {
	/** What the star will be fed with. */
	public static final Fluid HYDROGEN = gas("hydrogen");
	public static final Fluid OXYGEN = gas("oxygen");
	/** What the hydrogen becomes in a plasma. */
	public static final Fluid HELIUM = gas("helium");

	private ModFluids() {
	}

	public static void initialize() {
	}

	private static Fluid gas(String name) {
		Fluid gas = Registry.register(BuiltInRegistries.FLUID, Protostar.id(name), new GasFluid(Fluid.Properties.of()));
		FluidVariantAttributes.register(gas, new FluidVariantAttributeHandler() {
			@Override
			public Component getName(FluidVariant variant) {
				return Component.translatable("fluid.protostar." + name);
			}

			@Override
			public boolean isLighterThanAir(FluidVariant variant) {
				return true;
			}
		});
		return gas;
	}
}
