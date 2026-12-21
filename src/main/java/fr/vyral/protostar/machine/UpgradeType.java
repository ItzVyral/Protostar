package fr.vyral.protostar.machine;

import java.util.Locale;

public enum UpgradeType {
	SPEED, EFFICIENCY, CAPACITY, SILENCE;

	public String id() {
		return name().toLowerCase(Locale.ROOT) + "_module";
	}
}
