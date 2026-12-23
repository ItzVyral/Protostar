package fr.vyral.protostar.pipe;

import fr.vyral.protostar.registry.ModFluids;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** What is seen flowing through the windows of a pipe. */
public enum PipeContent implements StringRepresentable {
	NONE, WATER, LAVA, HYDROGEN, OXYGEN,
	/** A fluid of another mod. */
	OTHER,
	HELIUM, CONTAMINATED_WATER;

	public static PipeContent of(Fluid fluid) {
		if (fluid == Fluids.WATER) {
			return WATER;
		}
		if (fluid == Fluids.LAVA) {
			return LAVA;
		}
		if (fluid == ModFluids.HYDROGEN) {
			return HYDROGEN;
		}
		if (fluid == ModFluids.CONTAMINATED_WATER) {
			return CONTAMINATED_WATER;
		}
		return fluid == ModFluids.OXYGEN ? OXYGEN : fluid == ModFluids.HELIUM ? HELIUM : fluid == Fluids.EMPTY ? NONE : OTHER;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
