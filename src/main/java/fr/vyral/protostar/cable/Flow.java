package fr.vyral.protostar.cable;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** How busy a cable is, shown by the light running through it. */
public enum Flow implements StringRepresentable {
	NONE, LOW, HIGH,
	/** The cables carry all they can, and something still lacks energy. */
	SATURATED;

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
