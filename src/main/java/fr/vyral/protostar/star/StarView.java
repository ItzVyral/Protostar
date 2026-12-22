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
 */
public record StarView(BlockPos anchor, String name, StarStage stage, float mass, float kelvin, float stability, StarPhase phase, long since, int seed, int pylons, int squeeze, boolean asleep, float danger) {
	/** From the anchor to the middle of the star. */
	public static final int HEIGHT = 22;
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
			Codec.FLOAT.optionalFieldOf("danger", 0F).forGetter(StarView::danger)
	).apply(fields, StarView::new));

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
	}

	private static StarView read(ByteBuf plain) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		return new StarView(buffer.readBlockPos(), buffer.readUtf(LONGEST_NAME), StarStage.byId(buffer.readUtf()), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
				StarPhase.values()[Math.clamp(buffer.readByte(), 0, StarPhase.values().length - 1)], buffer.readVarLong(), buffer.readInt(), buffer.readByte() & ALL_PYLONS, buffer.readByte(), buffer.readBoolean(), buffer.readFloat());
	}

	public static Vec3 centre(BlockPos anchor) {
		return new Vec3(anchor.getX() + 0.5, anchor.getY() + HEIGHT + 0.5, anchor.getZ() + 0.5);
	}

	public Vec3 centre() {
		return centre(anchor);
	}

	public float radius() {
		return (float) StarBalance.radius(mass);
	}

	/** Between 0 and 1, for the colours. */
	public float heat() {
		return (float) (kelvin / StarBalance.HOTTEST);
	}

	/** Which list of colours it takes: see {@link StarTint}. */
	public int tint() {
		return StarTint.HEAT;
	}

	/** How long a turn of the pieces of a forge lasts around it, in ticks. */
	public int lapTicks() {
		return 120;
	}

	/** The energy that an armour drinks under it during some ticks. */
	public double suitLight(long time, int ticks) {
		return (stage == StarStage.PROTOSTAR ? 250 : 1_000) * ticks;
	}

	/** What an orbital hammer calls down from it. */
	public OrbitalHammer.Style hammer() {
		return OrbitalHammer.Style.COLUMN;
	}

	/** Whether it gives twice as much to those who forge around it. */
	public boolean generous() {
		return false;
	}

	public boolean stands(int pylon) {
		return (pylons >> pylon & 1) != 0;
	}

	/** Whether the players would notice the difference. */
	public boolean looksLike(StarView other) {
		return phase == other.phase && since == other.since && stage == other.stage && pylons == other.pylons && squeeze == other.squeeze && asleep == other.asleep && name.equals(other.name)
				&& Math.abs(mass - other.mass) < 0.02F && Math.abs(kelvin - other.kelvin) < 4 && Math.abs(stability - other.stability) < 0.004F;
	}
}
