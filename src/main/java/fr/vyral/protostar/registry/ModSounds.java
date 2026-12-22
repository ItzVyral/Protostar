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
	/** Items getting on or off the rails. */
	public static final SoundEvent RAIL = register("block.rail");
	public static final SoundEvent TABLET = register("item.tablet");
	public static final SoundEvent GLOVE_GRAB = register("item.glove.grab");
	public static final SoundEvent GLOVE_HOLD = register("item.glove.hold");
	public static final SoundEvent GLOVE_THROW = register("item.glove.throw");
	public static final SoundEvent GLOVE_RELEASE = register("item.glove.release");
	public static final SoundEvent GLOVE_FAIL = register("item.glove.fail");
	public static final SoundEvent GLOVE_IMPACT = register("item.glove.impact");
	public static final SoundEvent CHARGE = register("item.charge");
	public static final SoundEvent WRENCH = register("item.wrench");
	public static final SoundEvent PLASMA = register("machine.plasma");
	public static final SoundEvent CHAMBER_CLOSED = register("block.chamber.closed");
	public static final SoundEvent PART_PLACED = register("block.chamber.part");
	public static final SoundEvent LEVER = register("block.chamber.lever");
	public static final SoundEvent KLAXON = register("block.chamber.klaxon");
	/** The silence before the accident. */
	public static final SoundEvent HUSH = register("block.chamber.hush");
	public static final SoundEvent BURST = register("block.chamber.burst");
	public static final SoundEvent PURGE = register("block.chamber.purge");
	public static final SoundEvent LANCE = register("item.lance");
	public static final SoundEvent LANCE_START = register("item.lance.start");
	public static final SoundEvent LANCE_OVERHEAT = register("item.lance.overheat");
	public static final SoundEvent LANCE_READY = register("item.lance.ready");
	public static final SoundEvent LANCE_MELT = register("item.lance.melt");
	/** One note for each pylon, by its pitch. */
	public static final SoundEvent STAR_PYLON = register("star.pylon");
	public static final SoundEvent STAR_FLOW = register("star.flow");
	public static final SoundEvent STAR_HEARTBEAT = register("star.heartbeat");
	public static final SoundEvent STAR_BIRTH = register("star.birth");
	public static final SoundEvent STAR_CHOIR = register("star.choir");
	public static final SoundEvent STAR_HUM = register("star.hum");
	public static final SoundEvent STAR_FAILED = register("star.failed");
	public static final SoundEvent STAR_PUFF = register("star.puff");
	public static final SoundEvent STAR_FLARE = register("star.flare");
	public static final SoundEvent STAR_CHIME = register("star.chime");
	public static final SoundEvent STAR_GULP = register("star.gulp");
	public static final SoundEvent STAR_COLLAPSE = register("star.collapse");
	/** The end, in order: a crack, the blow, its echo, what falls back, and ears that whistle. */
	public static final SoundEvent STAR_CRACK = register("star.crack");
	public static final SoundEvent STAR_BURST = register("star.burst");
	public static final SoundEvent STAR_BOOM = register("star.boom");
	public static final SoundEvent STAR_ECHO = register("star.echo");
	public static final SoundEvent STAR_RUBBLE = register("star.rubble");
	public static final SoundEvent STAR_RINGING = register("star.ringing");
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
