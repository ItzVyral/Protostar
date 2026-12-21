package fr.vyral.protostar.machine;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

/** A tank of a machine: what it is for, how many buckets it holds, and what may enter it. */
public record TankSpec(Role role, int buckets, Predicate<FluidVariant> accepted) {
	public enum Role {
		INPUT, OUTPUT,
		/** Filled and emptied from outside, like a storage tank. */
		STORAGE
	}
}
