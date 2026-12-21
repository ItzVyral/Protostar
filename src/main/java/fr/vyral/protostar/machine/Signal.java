package fr.vyral.protostar.machine;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** The state shown by the lamp of a machine, readable from afar. */
public enum Signal implements StringRepresentable {
	OFF(0xFF5B7090), ON(0xFF4DE1FF), BLOCKED(0xFFFF6A3D);

	private final int color;

	Signal(int color) {
		this.color = color;
	}

	public int color() {
		return color;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
