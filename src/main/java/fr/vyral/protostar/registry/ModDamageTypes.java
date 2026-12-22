package fr.vyral.protostar.registry;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

public final class ModDamageTypes {
	/** Hot enough to hurt even what lives in fire: on purpose, it is not in the tag of the fires. */
	public static final ResourceKey<DamageType> PLASMA = ResourceKey.create(Registries.DAMAGE_TYPE, Protostar.id("plasma"));

	private ModDamageTypes() {
	}
}
