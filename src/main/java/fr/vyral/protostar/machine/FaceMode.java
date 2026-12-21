package fr.vyral.protostar.machine;

import java.util.Locale;

/** What may cross a side of a machine. The colour is the same everywhere in the mod. */
public enum FaceMode {
	/** Energy, items in, finished items out. The default, so that anything works without any setting. */
	OPEN(0xFFC9D3E0, true, true, true),
	INPUT(0xFF5B8DEF, true, false, false),
	/** Finished items leave through this side, and are pushed into the container next to it. */
	OUTPUT(0xFFFFA04A, false, true, false),
	ENERGY(0xFF4DE1FF, false, false, true),
	CLOSED(0xFF2A3553, false, false, false),
	/** Fluids and gases only. Kept last: saved machines remember the position of each mode in this list. */
	FLUID(0xFF5FD6A4, false, false, false);

	private static final FaceMode[] VALUES = values();

	private final int color;
	private final boolean insertsItems;
	private final boolean extractsItems;
	private final boolean energy;

	FaceMode(int color, boolean insertsItems, boolean extractsItems, boolean energy) {
		this.color = color;
		this.insertsItems = insertsItems;
		this.extractsItems = extractsItems;
		this.energy = energy;
	}

	public int color() {
		return color;
	}

	public boolean insertsItems() {
		return insertsItems;
	}

	public boolean extractsItems() {
		return extractsItems;
	}

	public boolean energy() {
		return energy;
	}

	public boolean insertsFluids() {
		return this == OPEN || this == INPUT || this == FLUID;
	}

	public boolean extractsFluids() {
		return this == OPEN || this == OUTPUT || this == FLUID;
	}

	public static FaceMode byIndex(int index) {
		return index >= 0 && index < VALUES.length ? VALUES[index] : OPEN;
	}

	public String translationKey() {
		return "face_mode.protostar." + name().toLowerCase(Locale.ROOT);
	}
}
