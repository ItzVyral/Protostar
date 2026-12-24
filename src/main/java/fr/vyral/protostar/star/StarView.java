package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.gadget.OrbitalHammer;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/**
 * What everybody in the level knows of a star, even from far away: enough to draw it. The players then play the show of
 * each phase by themselves, from the moment it started.
 *
 * @param since   the game time when the phase started
 * @param pylons  one bit for each pylon that stands and pulls
 * @param squeeze how hard it is held, between 0 and 4
 * @param danger  how far from the anchor its end would destroy the ground, in blocks. 0 when the world forbids it
 * @param asleep  a part of the ring is not loaded: nothing changes until somebody comes back
 * @param quasar  for a hole that is gorged. Never saved: nobody holds it once the world is closed
 */
public record StarView(BlockPos anchor, String name, StarStage stage, float mass, float kelvin, float stability, StarPhase phase, long since, int seed, int pylons, int squeeze, boolean asleep, float danger, Motion motion, Quasar.Look quasar) {
	/**
	 * What moves by itself in the sky, from moments that everybody knows.
	 *
	 * @param beat      a moment when the beam of a pulsar pointed north
	 * @param spin      how fast it turns, as a position of the valve
	 * @param eruption  when the next eruption was announced, or below 0 when there is none
	 * @param direction where it goes, as the number of a pylon
	 * @param next      what it is becoming, while it changes
	 */
	public record Motion(long beat, int spin, long eruption, int direction, StarStage next) {
		public static final Motion NONE = new Motion(0, 0, -1, 0, StarStage.YELLOW_DWARF);
		static final Codec<Motion> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.LONG.optionalFieldOf("beat", 0L).forGetter(Motion::beat),
				Codec.INT.optionalFieldOf("spin", 0).forGetter(Motion::spin),
				Codec.LONG.optionalFieldOf("eruption", -1L).forGetter(Motion::eruption),
				Codec.INT.optionalFieldOf("direction", 0).forGetter(Motion::direction),
				StarStage.CODEC.optionalFieldOf("next", StarStage.YELLOW_DWARF).forGetter(Motion::next)
		).apply(fields, Motion::new));
	}

	/** From the anchor to the middle of a star that is about to be born. */
	public static final int HEIGHT = 24;
	public static final int ALL_PYLONS = 0xFF;
	public static final int LONGEST_NAME = 64;

	public static final Codec<StarView> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			BlockPos.CODEC.fieldOf("anchor").forGetter(StarView::anchor),
			Codec.STRING.optionalFieldOf("name", "").forGetter(StarView::name),
			StarStage.CODEC.optionalFieldOf("stage", StarStage.PROTOSTAR).forGetter(StarView::stage),
			Codec.FLOAT.optionalFieldOf("mass", (float) StarBalance.BIRTH_MASS).forGetter(StarView::mass),
			Codec.FLOAT.optionalFieldOf("kelvin", (float) StarBalance.BIRTH_KELVIN).forGetter(StarView::kelvin),
			Codec.FLOAT.optionalFieldOf("stability", 1F).forGetter(StarView::stability),
			StarPhase.CODEC.optionalFieldOf("phase", StarPhase.BURNING).forGetter(StarView::phase),
			Codec.LONG.optionalFieldOf("since", 0L).forGetter(StarView::since),
			Codec.INT.optionalFieldOf("seed", 0).forGetter(StarView::seed),
			Codec.INT.optionalFieldOf("pylons", ALL_PYLONS).forGetter(StarView::pylons),
			Codec.INT.optionalFieldOf("squeeze", 0).forGetter(StarView::squeeze),
			Codec.BOOL.optionalFieldOf("asleep", true).forGetter(StarView::asleep),
			Codec.FLOAT.optionalFieldOf("danger", 0F).forGetter(StarView::danger),
			Motion.CODEC.optionalFieldOf("motion", Motion.NONE).forGetter(StarView::motion)
	).apply(fields, StarView::new));

	public StarView(BlockPos anchor, String name, StarStage stage, float mass, float kelvin, float stability, StarPhase phase, long since, int seed, int pylons, int squeeze, boolean asleep, float danger, Motion motion) {
		this(anchor, name, stage, mass, kelvin, stability, phase, since, seed, pylons, squeeze, asleep, danger, motion, Quasar.Look.NONE);
	}

	/** One that does not move. */
	public StarView(BlockPos anchor, String name, StarStage stage, float mass, float kelvin, float stability, StarPhase phase, long since, int seed, int pylons, int squeeze, boolean asleep, float danger) {
		this(anchor, name, stage, mass, kelvin, stability, phase, since, seed, pylons, squeeze, asleep, danger, Motion.NONE);
	}

	public static final StreamCodec<ByteBuf, StarView> STREAM_CODEC = StreamCodec.of(StarView::write, StarView::read);

	private static void write(ByteBuf plain, StarView view) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		buffer.writeBlockPos(view.anchor);
		buffer.writeUtf(view.name.length() > LONGEST_NAME ? view.name.substring(0, LONGEST_NAME) : view.name, LONGEST_NAME);
		buffer.writeUtf(view.stage.id());
		buffer.writeFloat(view.mass);
		buffer.writeFloat(view.kelvin);
		buffer.writeFloat(view.stability);
		buffer.writeByte(view.phase.ordinal());
		buffer.writeVarLong(view.since);
		buffer.writeInt(view.seed);
		buffer.writeByte(view.pylons);
		buffer.writeByte(view.squeeze);
		buffer.writeBoolean(view.asleep);
		buffer.writeFloat(view.danger);
		buffer.writeVarLong(view.motion.beat);
		buffer.writeByte(view.motion.spin);
		buffer.writeLong(view.motion.eruption);
		buffer.writeByte(view.motion.direction);
		buffer.writeUtf(view.motion.next.id());
		view.quasar.write(buffer);
	}

	private static StarView read(ByteBuf plain) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		return new StarView(buffer.readBlockPos(), buffer.readUtf(LONGEST_NAME), StarStage.byId(buffer.readUtf()), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
				StarPhase.values()[Math.clamp(buffer.readByte(), 0, StarPhase.values().length - 1)], buffer.readVarLong(), buffer.readInt(), buffer.readByte() & ALL_PYLONS, buffer.readByte(), buffer.readBoolean(), buffer.readFloat(),
				new Motion(buffer.readVarLong(), buffer.readByte(), buffer.readLong(), buffer.readByte(), StarStage.byId(buffer.readUtf())), Quasar.Look.read(buffer));
	}

	public static Vec3 centre(BlockPos anchor) {
		return new Vec3(anchor.getX() + 0.5, anchor.getY() + HEIGHT + 0.5, anchor.getZ() + 0.5);
	}

	public Vec3 centre() {
		return new Vec3(anchor.getX() + 0.5, anchor.getY() + StarBalance.height(stage, mass) + 0.5, anchor.getZ() + 0.5);
	}

	/** From the anchor to its middle, in whole blocks. */
	public int height() {
		return (int) Math.ceil(StarBalance.height(stage, mass));
	}

	public float radius() {
		return (float) StarBalance.radius(stage, mass);
	}

	/** Between 0 and 1, for the colours. */
	public float heat() {
		return stage.heat(kelvin);
	}

	/** Which list of colours it takes: see {@link StarTint}. */
	public int tint() {
		return stage.tint();
	}

	/** How long a turn of the pieces of a forge lasts around it, in ticks. */
	public int lapTicks() {
		return switch (stage) {
			case PULSAR -> 2 * period();
			case BLUE_GIANT -> 100;
			// Time itself is slower there.
			case BLACK_HOLE -> 160;
			default -> 120;
		};
	}

	/** How long a turn of its beam lasts, for a pulsar. */
	public int period() {
		return Rhythm.period(motion.spin);
	}

	/** The energy that an armour drinks under it during some ticks. */
	public double suitLight(long time, int ticks) {
		return switch (stage) {
			case PROTOSTAR -> 250 * ticks;
			case YELLOW_DWARF -> 1_000 * ticks;
			case BLUE_GIANT -> 4_000 * ticks;
			case BLACK_HOLE -> 2_000 * heat() * ticks;
			// All at once, when the beam goes over the land: twice the same for a slow one and a fast one would not be fair.
			case PULSAR -> Math.floorMod(time - motion.beat, (long) period()) < ticks ? 20_000 : 0;
		};
	}

	/** What an orbital hammer calls down from it. */
	public OrbitalHammer.Style hammer() {
		return switch (stage) {
			case BLUE_GIANT, BLACK_HOLE -> OrbitalHammer.Style.GIANT;
			case PULSAR -> OrbitalHammer.Style.ROW;
			default -> OrbitalHammer.Style.COLUMN;
		};
	}

	/** Whether it gives twice as much to those who forge around it. */
	public boolean generous() {
		return stage == StarStage.BLUE_GIANT;
	}

	public boolean stands(int pylon) {
		return (pylons >> pylon & 1) != 0;
	}

	/** Whether the players would notice the difference. */
	public boolean looksLike(StarView other) {
		return phase == other.phase && since == other.since && stage == other.stage && pylons == other.pylons && squeeze == other.squeeze && asleep == other.asleep && name.equals(other.name) && motion.equals(other.motion)
				&& quasar.looksLike(other.quasar) && Math.abs(mass - other.mass) < 0.02F && Math.abs(kelvin - other.kelvin) < 4 && Math.abs(stability - other.stability) < 0.004F;
	}
}
