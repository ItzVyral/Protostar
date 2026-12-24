package fr.vyral.protostar.dome;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.hole.Precession;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What those who are in a dome, or close to it, must know of what goes on there: sent four times per second, and at once when something
 * happens.
 *
 * @param caught  during the squeeze, how many bulges were pushed back
 * @param bulge   the bulge of now: its side, or -1
 * @param clock   its age in ticks, or how long the wave or the open lock has lasted
 * @param stage   that of the fight, or -1 during the squeeze
 * @param heats   out of 255, for each cannon
 * @param burnt   one bit for each cannon that rests
 * @param slag    one bit for each cannon that is covered
 * @param blind   one bit for each cannon that is covered for too long
 * @param pushed  one bit for each cannon that somebody pushes with
 * @param locking how much of the lock is closed, out of 255
 * @param frozen  nobody is there: everything waits
 */
public record FightView(BlockPos anchor, int caught, int bulge, int clock, int stage, int wave, int temper, float x, float z, float grip, byte[] heats, int burnt, int slag, int blind, int pushed, int locking, boolean frozen, List<Threat> threats)
		implements CustomPacketPayload {
	/** From this angle on, the side that a jet leans towards is said. */
	private static final double WORTH_A_WORD = 2;
	private static final int JOLT = -2;
	private static final int LEAN = -3;
	private static final int LAST = -4;
	/** The angle of a jet that is drawn on the edge of the plan, in degrees. */
	public static final double WIDEST = 15;
	/** During the last chance, it strikes with this warning, as during a fight. */
	private static final int STRIKE = HoleFight.Kind.WAVE.warning();

	/** @param wanted how many bites are still missing */
	public record Threat(HoleFight.Kind kind, int side, int age, int wanted) {
	}

	public static final Type<FightView> TYPE = new Type<>(Protostar.id("fight"));
	public static final StreamCodec<ByteBuf, FightView> CODEC = StreamCodec.of(FightView::write, FightView::read);

	@Override
	public Type<FightView> type() {
		return TYPE;
	}

	/** The end of it: nothing is shown any more. */
	public static FightView over(BlockPos anchor) {
		return new FightView(anchor, 0, -1, -1, -1, 0, 0, 0, 0, 0, new byte[DomeShape.SIDES], 0, 0, 0, 0, 0, false, List.of());
	}

	/** A hole that is held tries once: the same words as for a bulge, with another clock. */
	public static FightView jolting(BlockPos anchor, int side, int age, int[] pushes) {
		return new FightView(anchor, 0, side, age, JOLT, 0, 0, 0, 0, 0, new byte[DomeShape.SIDES], 0, 0, 0, bits(pushes), 0, false, List.of());
	}

	public boolean jolting() {
		return stage == JOLT;
	}

	/** A quasar burns: how far its axis leans, and what it has cut. */
	public static FightView leaning(BlockPos anchor, Precession axis, int[] pushes, boolean fed) {
		byte[] heats = new byte[DomeShape.SIDES];
		int burnt = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			heats[side] = (byte) Math.round(axis.heat(side) * 255);
			burnt |= axis.burnt(side) > 0 ? 1 << side : 0;
		}
		double scale = 1 / Math.max(WIDEST, axis.angle());
		return new FightView(anchor, axis.cut(), axis.angle() > WORTH_A_WORD ? axis.side() : -1, axis.licking(), LEAN, 0, 0, (float) (axis.x() * scale), (float) (axis.z() * scale), 1, heats, burnt, 0, 0, bits(pushes), 0, !fed, List.of());
	}

	/**
	 * Its jet has come down, and the hole is loose: the helm held straight up is all that is left.
	 *
	 * @param held   how much of it is done, between 0 and 1
	 * @param strike ticks before it strikes, or below 0
	 */
	public static FightView lastChance(BlockPos anchor, int age, double held, int strike) {
		return new FightView(anchor, 0, -1, age, LAST, 0, 0, 0, 0, 0, new byte[DomeShape.SIDES], 0, 0, 0, 0, (int) Math.round(Math.clamp(held, 0, 1) * 255), false,
				strike < 0 || strike > STRIKE ? List.of() : List.of(new Threat(HoleFight.Kind.WAVE, 0, STRIKE - strike, 0)));
	}

	public boolean leaning() {
		return stage == LEAN;
	}

	public boolean lastChance() {
		return stage == LAST;
	}

	/** Whether the giant is being squeezed: the only one of these views that has no stage of its own. */
	public boolean squeezing() {
		return stage == -1;
	}

	public boolean isOver() {
		return clock < 0;
	}

	public static FightView squeezing(BlockPos anchor, int age, Experiment experiment, int[] pushes, boolean frozen) {
		int bulge = Experiment.bulge(age);
		return new FightView(anchor, experiment.caught(), bulge < 0 || experiment.pushedBack() ? -1 : Experiment.bulgeSide(experiment.seed(), bulge), bulge < 0 ? 0 : Experiment.bulgeAge(age), -1, 0, 0, 0, 0, 0,
				new byte[DomeShape.SIDES], 0, 0, 0, bits(pushes), 0, frozen, List.of());
	}

	private static int bits(int[] pushes) {
		int bits = 0;
		for (int side = 0; side < pushes.length; side++) {
			bits |= pushes[side] > 0 ? 1 << side : 0;
		}
		return bits;
	}

	public static FightView fighting(BlockPos anchor, Experiment experiment, HoleFight fight, int[] pushes, boolean frozen) {
		byte[] heats = new byte[DomeShape.SIDES];
		int burnt = 0;
		int slag = 0;
		int blind = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			heats[side] = (byte) Math.round(fight.heat(side) * 255);
			burnt |= fight.burnt(side) > 0 ? 1 << side : 0;
			slag |= fight.slag(side) >= 0 ? 1 << side : 0;
			blind |= fight.slag(side) >= HoleFight.SLAG_WAKES ? 1 << side : 0;
		}
		return new FightView(anchor, experiment.caught(), -1, Math.max(0, fight.age()), fight.stage().ordinal(), fight.wave(), fight.temper().ordinal(), (float) fight.x(), (float) fight.z(), (float) fight.grip(), heats, burnt, slag, blind, bits(pushes),
				(int) Math.round(fight.locking() * 255), frozen, fight.attacks().stream().map(attack -> new Threat(attack.kind(), attack.side(), attack.age(), attack.wanted())).toList());
	}

	private static void write(ByteBuf plain, FightView view) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		buffer.writeBlockPos(view.anchor);
		buffer.writeByte(view.caught).writeByte(view.bulge);
		buffer.writeInt(view.clock);
		buffer.writeByte(view.stage).writeByte(view.wave).writeByte(view.temper);
		buffer.writeFloat(view.x).writeFloat(view.z).writeFloat(view.grip);
		buffer.writeBytes(view.heats);
		buffer.writeByte(view.burnt).writeByte(view.slag).writeByte(view.blind).writeByte(view.pushed).writeByte(view.locking);
		buffer.writeBoolean(view.frozen);
		buffer.writeByte(view.threats.size());
		for (Threat threat : view.threats) {
			buffer.writeByte(threat.kind.ordinal()).writeByte(threat.side).writeShort(threat.age).writeByte(threat.wanted);
		}
	}

	private static FightView read(ByteBuf plain) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		BlockPos anchor = buffer.readBlockPos();
		int caught = buffer.readByte();
		int bulge = buffer.readByte();
		int clock = buffer.readInt();
		int stage = buffer.readByte();
		int wave = buffer.readByte();
		int temper = buffer.readByte();
		float x = buffer.readFloat();
		float z = buffer.readFloat();
		float grip = buffer.readFloat();
		byte[] heats = new byte[DomeShape.SIDES];
		buffer.readBytes(heats);
		int burnt = buffer.readUnsignedByte();
		int slag = buffer.readUnsignedByte();
		int blind = buffer.readUnsignedByte();
		int pushed = buffer.readUnsignedByte();
		int locking = buffer.readUnsignedByte();
		boolean frozen = buffer.readBoolean();
		int count = buffer.readByte();
		List<Threat> threats = new ArrayList<>();
		for (int index = 0; index < count; index++) {
			threats.add(new Threat(HoleFight.Kind.values()[Math.floorMod(buffer.readByte(), HoleFight.Kind.values().length)], buffer.readByte(), buffer.readShort(), buffer.readByte()));
		}
		return new FightView(anchor, caught, bulge, clock, stage, wave, temper, x, z, grip, heats, burnt, slag, blind, pushed, locking, frozen, List.copyOf(threats));
	}

	public float heat(int side) {
		return (heats[side] & 0xFF) / 255F;
	}

	public boolean fighting() {
		return stage >= 0;
	}

	public HoleFight.Stage step() {
		return HoleFight.Stage.values()[Math.clamp(stage, 0, HoleFight.Stage.values().length - 1)];
	}

	public HoleFight.Temper mood() {
		return HoleFight.Temper.values()[Math.floorMod(temper, HoleFight.Temper.values().length)];
	}
}
