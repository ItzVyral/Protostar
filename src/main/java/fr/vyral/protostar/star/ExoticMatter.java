package fr.vyral.protostar.star;

import fr.vyral.protostar.registry.ModItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.item.ItemEntity;

/** What the edge of a black hole leaves behind. It does not know that things fall. */
public final class ExoticMatter {
	private ExoticMatter() {
	}

	public static void initialize() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(ModItems.EXOTIC_MATTER)) {
				item.setNoGravity(true);
			}
		});
	}
}
