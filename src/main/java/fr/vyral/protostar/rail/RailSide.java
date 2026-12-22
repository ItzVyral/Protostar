package fr.vyral.protostar.rail;

import fr.vyral.protostar.machine.FaceMode;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What a rail does on one of its sides. The colours are those of the machines: blue goes in, orange comes out. */
public enum RailSide implements StringRepresentable {
	NONE,
	/** Continues into another rail. */
	LINK,
	/** Gives the items to the block next to it. */
	DELIVER,
	/** Takes items from the block next to it. */
	TAKE;

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Seen from the chest or the machine, as everywhere else in the mod. */
	public FaceMode asFaceMode() {
		return this == DELIVER ? FaceMode.INPUT : this == TAKE ? FaceMode.OUTPUT : FaceMode.CLOSED;
	}

	public String translationKey() {
		return "rail_side.protostar." + getSerializedName();
	}
}
