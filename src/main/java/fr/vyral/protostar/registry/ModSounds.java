package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** All of them are vanilla sounds put together differently: see sounds.json. The music is the exception: it is computed while it plays. */
public final class ModSounds {
	public static final SoundEvent MUSIC = register("music.protostar");
	public static final SoundEvent FIREBOX = register("machine.firebox");
	public static final SoundEvent MILL = register("machine.mill");
	public static final SoundEvent COILS = register("machine.coils");
	public static final SoundEvent BATTERY = register("machine.battery");
	public static final SoundEvent PUMP = register("machine.pump");
	public static final SoundEvent BUBBLES = register("machine.bubbles");
	public static final SoundEvent CENTRIFUGE = register("machine.centrifuge");
	/** A tank or a battery that joins its neighbours, or leaves them. */
	public static final SoundEvent BANK_JOINED = register("block.bank.joined");
	public static final SoundEvent BANK_LEFT = register("block.bank.left");
	public static final SoundEvent OUTFALL_BUBBLES = register("block.outfall.bubbles");
	public static final SoundEvent LAKE_IGNITES = register("block.lake.ignites");
	public static final SoundEvent LAKE_ROARS = register("block.lake.roars");
	/** The mixed gases that look for a way out of an electrolyzer. */
	public static final SoundEvent PRESSURE_WHISTLE = register("block.electrolyzer.whistle");
	public static final SoundEvent PRESSURE_SIREN = register("block.electrolyzer.siren");
	public static final SoundEvent GAS_BLAST = register("block.electrolyzer.blast");
	public static final SoundEvent THRUST = register("item.jetpack");
	public static final SoundEvent SLAM = register("item.jetpack.slam");
	/** It asks for hydrogen: once, then without a break. Then it is nearly dry. */
	public static final SoundEvent FUEL_LOW = register("item.jetpack.low");
	public static final SoundEvent COUGH = register("item.jetpack.cough");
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
	/** The dome: its ribs, its motors, its shutters when they reach their end, its lights. */
	public static final SoundEvent DOME_UNFOLDS = register("dome.unfolds");
	public static final SoundEvent DOME_MOTOR = register("dome.motor");
	public static final SoundEvent DOME_SLAMS = register("dome.slams");
	public static final SoundEvent DOME_WAKES = register("dome.wakes");
	public static final SoundEvent DOME_SLEEPS = register("dome.sleeps");
	public static final SoundEvent DOME_LIFT = register("dome.lift");
	public static final SoundEvent DOME_TEARS = register("dome.tears");
	public static final SoundEvent DOME_ARMED = register("dome.armed");
	public static final SoundEvent LOCK_CLOSES = register("dome.lock");
	/** What a hole does when it fights. */
	public static final SoundEvent HOLE_LUNGES = register("hole.lunges");
	public static final SoundEvent HOLE_STARVES = register("hole.starves");
	public static final SoundEvent HOLE_TIGHTENS = register("hole.tightens");
	public static final SoundEvent QUASAR_OMEN = register("quasar.omen");
	public static final SoundEvent QUASAR_LIT = register("quasar.lit");
	public static final SoundEvent QUASAR_ROAR = register("quasar.roar");
	public static final SoundEvent QUASAR_CUTS = register("quasar.cuts");
	public static final SoundEvent QUASAR_OUT = register("quasar.out");
	public static final SoundEvent HOLE_STRIKES = register("hole.strikes");
	public static final SoundEvent SLAG_LANDS = register("hole.slag");
	public static final SoundEvent CANNON_BURNS = register("dome.cannon.burns");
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
	public static final SoundEvent HOLE_NOTE = register("hole.note");
	public static final SoundEvent HOLE_GULP = register("hole.gulp");
	public static final SoundEvent GATE_OPENS = register("gate.opens");
	public static final SoundEvent GATE_CLOSES = register("gate.closes");
	public static final SoundEvent GATE_CROSSED = register("gate.crossed");
	public static final SoundEvent GATE_THREAD = register("gate.thread");
	public static final SoundEvent STAR_COLLAPSE = register("star.collapse");
	/** The end, in order: a crack, the blow, its echo, what falls back, and ears that whistle. */
	public static final SoundEvent STAR_CRACK = register("star.crack");
	public static final SoundEvent STAR_BURST = register("star.burst");
	public static final SoundEvent STAR_DROP_CAUGHT = register("star.drop.caught");
	public static final SoundEvent STAR_DROP_COLD = register("star.drop.cold");
	/** The note that rises before an eruption. */
	public static final SoundEvent STAR_RISING = register("star.rising");
	public static final SoundEvent STAR_JET = register("star.jet");
	public static final SoundEvent STAR_TURNING = register("star.turning");
	/** One note for each direction of the beam, by its pitch. */
	public static final SoundEvent STAR_NOTE = register("star.note");
	public static final SoundEvent FORGE_LAUNCH = register("block.forge.launch");
	public static final SoundEvent FORGE_LAP = register("block.forge.lap");
	public static final SoundEvent FORGE_READY = register("block.forge.ready");
	public static final SoundEvent FORGE_CALL = register("block.forge.call");
	public static final SoundEvent FORGE_LANDING = register("block.forge.landing");
	public static final SoundEvent SUIT_CUSHION = register("item.suit.cushion");
	public static final SoundEvent SAIL_OPEN = register("item.sail.open");
	public static final SoundEvent SAIL_CLOSE = register("item.sail.close");
	public static final SoundEvent SAIL_WIND = register("item.sail.wind");
	public static final SoundEvent SAIL_BANG = register("item.sail.bang");
	public static final SoundEvent HAMMER_AIM = register("item.hammer.aim");
	public static final SoundEvent HAMMER_READY = register("item.hammer.ready");
	public static final SoundEvent HAMMER_FALL = register("item.hammer.fall");
	public static final SoundEvent HAMMER_STRIKE = register("item.hammer.strike");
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
