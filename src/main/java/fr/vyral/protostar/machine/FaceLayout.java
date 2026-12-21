package fr.vyral.protostar.machine;

import com.mojang.serialization.Codec;

/** The mode of the six sides, packed in an int: three bits per side, zero meaning everything open. */
public record FaceLayout(int packed) {
	public static final FaceLayout OPEN = new FaceLayout(0);
	public static final Codec<FaceLayout> CODEC = Codec.INT.xmap(FaceLayout::new, FaceLayout::packed);

	public FaceMode get(RelativeSide side) {
		return FaceMode.byIndex(packed >> side.ordinal() * 3 & 7);
	}

	public FaceLayout with(RelativeSide side, FaceMode mode) {
		int shift = side.ordinal() * 3;
		return new FaceLayout(packed & ~(7 << shift) | mode.ordinal() << shift);
	}

	/** Replaces the modes a machine cannot use, for instance when settings come from another kind of machine. */
	public FaceLayout adaptedTo(MachineKind kind) {
		FaceLayout result = OPEN;
		for (RelativeSide side : RelativeSide.values()) {
			FaceMode mode = get(side);
			result = result.with(side, kind.faceModes().contains(mode) ? mode : FaceMode.OPEN);
		}
		return result;
	}
}
