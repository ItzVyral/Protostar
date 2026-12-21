package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.Holder;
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
	public static final SoundEvent PUMP = register("machine.pump");
	public static final SoundEvent BUBBLES = register("machine.bubbles");
	public static final SoundEvent CENTRIFUGE = register("machine.centrifuge");
	public static final SoundEvent THRUST = register("item.jetpack");
	public static final SoundEvent SLAM = register("item.jetpack.slam");
	public static final SoundEvent REFUEL = register("item.jetpack.refuel");
	public static final SoundEvent WRENCH = register("item.wrench");
	/** Played by the interface, which asks for a holder. */
	public static final Holder<SoundEvent> OBSERVATORY = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(register("ui.observatory"));

	private ModSounds() {
	}

	public static void initialize() {
	}

	private static SoundEvent register(String name) {
		Identifier id = Protostar.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}
}
