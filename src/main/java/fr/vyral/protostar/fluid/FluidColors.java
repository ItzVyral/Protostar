package fr.vyral.protostar.fluid;

import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.world.level.material.Fluids;

/** One colour per fluid, the same in tanks, pipes and interfaces. */
public final class FluidColors {
	/** Excited hydrogen really glows pink. */
	public static final int HYDROGEN = 0xFFFF9AD8;
	public static final int OXYGEN = 0xFF9CC9FF;
	public static final int HELIUM = 0xFFFFE27A;

	private FluidColors() {
	}

	public static int of(FluidVariant fluid) {
		if (fluid.isOf(ModFluids.HYDROGEN)) {
			return HYDROGEN;
		}
		if (fluid.isOf(ModFluids.OXYGEN)) {
			return OXYGEN;
		}
		if (fluid.isOf(ModFluids.HELIUM)) {
			return HELIUM;
		}
		return fluid.isOf(Fluids.WATER) ? 0xFF4F86F0 : fluid.isOf(Fluids.LAVA) ? 0xFFFF8A2E : 0xFFA9C48A;
	}
}
