package fr.vyral.protostar.dome;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * What everybody in the level knows of a dome, even from far away: enough to draw it. What moves is played by each client, from the
 * moment it started.
 *
 * @param ribs    when each rib started to unfold, in the time of the game, or {@link #NONE}
 * @param cannons the same for the cannons
 * @param closing whether the shutters are closed, or on their way
 * @param since   when they were told so
 * @param lit     whether it has the energy to hold anything
 * @param asleep  a part of it is not loaded
 */
public record DomeView(BlockPos anchor, List<Long> ribs, List<Long> cannons, boolean closing, long since, boolean lit, boolean asleep) {
	public static final long NONE = Long.MIN_VALUE;

	public static final Codec<DomeView> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			BlockPos.CODEC.fieldOf("anchor").forGetter(DomeView::anchor),
			Codec.LONG.listOf(DomeShape.SIDES, DomeShape.SIDES).fieldOf("ribs").forGetter(DomeView::ribs),
			Codec.LONG.listOf(DomeShape.SIDES, DomeShape.SIDES).fieldOf("cannons").forGetter(DomeView::cannons),
			Codec.BOOL.optionalFieldOf("closing", false).forGetter(DomeView::closing),
			Codec.LONG.optionalFieldOf("since", 0L).forGetter(DomeView::since),
			Codec.BOOL.optionalFieldOf("lit", false).forGetter(DomeView::lit),
			Codec.BOOL.optionalFieldOf("asleep", true).forGetter(DomeView::asleep)
	).apply(fields, DomeView::new));

	public static final StreamCodec<ByteBuf, DomeView> STREAM_CODEC = StreamCodec.of(DomeView::write, DomeView::read);

	private static void write(ByteBuf plain, DomeView view) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		buffer.writeBlockPos(view.anchor);
		view.ribs.forEach(buffer::writeLong);
		view.cannons.forEach(buffer::writeLong);
		buffer.writeByte((view.closing ? 1 : 0) | (view.lit ? 2 : 0) | (view.asleep ? 4 : 0));
		buffer.writeLong(view.since);
	}

	private static DomeView read(ByteBuf plain) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(plain);
		BlockPos anchor = buffer.readBlockPos();
		List<Long> ribs = eight(buffer);
		List<Long> cannons = eight(buffer);
		int flags = buffer.readByte();
		return new DomeView(anchor, ribs, cannons, (flags & 1) != 0, buffer.readLong(), (flags & 2) != 0, (flags & 4) != 0);
	}

	private static List<Long> eight(FriendlyByteBuf buffer) {
		Long[] times = new Long[DomeShape.SIDES];
		for (int side = 0; side < times.length; side++) {
			times[side] = buffer.readLong();
		}
		return List.of(times);
	}

	DomeView sleeping() {
		return new DomeView(anchor, ribs, cannons, closing, since, lit, true);
	}

	/** How much of a rib has unfolded, between 0 and 1. */
	public float rib(int side, double time) {
		return grown(ribs.get(side), time, DomeShape.UNFOLDING);
	}

	public float cannon(int side, double time) {
		return rib(side, time) < 1 ? 0 : grown(cannons.get(side), time, DomeShape.MOUNTING);
	}

	private static float grown(long from, double time, int ticks) {
		return from == NONE ? 0 : (float) Math.clamp((time - from) / ticks, 0, 1);
	}

	/** How far the shutters after a rib are closed, between 0 and 1. They hang from two ribs. */
	public float shut(int side, double time) {
		if (rib(side, time) < 1 || rib((side + 1) % DomeShape.SIDES, time) < 1) {
			return 0;
		}
		return DomeShape.shut(closing, (float) (time - since), side);
	}

	/** The whole of it, between 0 and 1: how much of the sky the shutters hide. */
	public float closed(double time) {
		float sum = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			sum += shut(side, time);
		}
		return sum / DomeShape.SIDES;
	}
}
