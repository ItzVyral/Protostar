package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.fluid.ContaminatedFluid;
import fr.vyral.protostar.fluid.GasFluid;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FogType;

public final class ModFluids {
	/** What the star will be fed with. */
	public static final Fluid HYDROGEN = gas("hydrogen");
	public static final Fluid OXYGEN = gas("oxygen");
	/** What the hydrogen becomes in a plasma. */
	public static final Fluid HELIUM = gas("helium");

	/** Water full of hydrogen. The only one of ours that exists in the world. */
	public static final FlowingFluid CONTAMINATED_WATER = Registry.register(BuiltInRegistries.FLUID, Protostar.id("contaminated_water"), new ContaminatedFluid(Fluid.Properties.of()
			.bucketItem(ResourceKey.create(Registries.ITEM, Protostar.id("contaminated_water_bucket"))).soundEvent(SoundEvents.BUCKET_FILL).dripParticle(ParticleTypes.DRIPPING_WATER)
			.explosionResistance(100).randomTicking().drag(0.8F).fogType(FogType.WATER).useCameraPositionForFogDetection().fallDistanceMultiplier(0).pathfindable()));

	private ModFluids() {
	}

	public static void initialize() {
		name(CONTAMINATED_WATER, "contaminated_water");
	}

	private static void name(Fluid fluid, String name) {
		FluidVariantAttributes.register(fluid, new FluidVariantAttributeHandler() {
			@Override
			public Component getName(FluidVariant variant) {
				return Component.translatable("fluid.protostar." + name);
			}
		});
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
