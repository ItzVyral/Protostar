package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** All of them are vanilla sounds put together differently: see sounds.json. */
public final class ModSounds {
	public static final SoundEvent FIREBOX = register("machine.firebox");
	public static final SoundEvent MILL = register("machine.mill");
	public static final SoundEvent COILS = register("machine.coils");
	public static final SoundEvent BATTERY = register("machine.battery");
	public static final SoundEvent WRENCH = register("item.wrench");
	public static final SoundEvent OBSERVATORY = register("ui.observatory");

	private ModSounds() {
	}

	public static void initialize() {
	}

	private static SoundEvent register(String name) {
		Identifier id = Protostar.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}
}
