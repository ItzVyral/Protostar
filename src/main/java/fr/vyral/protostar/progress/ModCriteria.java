package fr.vyral.protostar.progress;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModCriteria {
	public static final MachineEventTrigger MACHINE_EVENT = Registry.register(BuiltInRegistries.TRIGGER_TYPES, Protostar.id("machine_event"), new MachineEventTrigger());

	private ModCriteria() {
	}

	public static void initialize() {
	}
}
