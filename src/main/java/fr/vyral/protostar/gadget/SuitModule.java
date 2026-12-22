package fr.vyral.protostar.gadget;

import java.util.Locale;
import net.minecraft.world.entity.EquipmentSlot;

/** What can be added to the stellar armour, and the piece where it goes. The jetpack goes on the chest as it is. */
public enum SuitModule {
	/** Wings of light. */
	SAIL(EquipmentSlot.CHEST),
	/** Sees in the dark, through walls, and as far as the star. */
	GAZE(EquipmentSlot.HEAD),
	/** Pulls what lies on the ground. */
	TRAIL(EquipmentSlot.LEGS),
	/** Takes the shock of the falls, and gives it back to the monsters. */
	IMPACT(EquipmentSlot.FEET);

	private final EquipmentSlot slot;

	SuitModule(EquipmentSlot slot) {
		this.slot = slot;
	}

	public EquipmentSlot slot() {
		return slot;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT) + "_module";
	}
}
