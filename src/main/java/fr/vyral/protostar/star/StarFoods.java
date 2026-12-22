package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The menu of the stars. The clients know it too, to say on each item what it would do. */
public final class StarFoods {
	public static final ResourceKey<Registry<StarFood>> REGISTRY = ResourceKey.createRegistryKey(Protostar.id("star_food"));
	/** Whatever is not on the menu still does something. */
	private static final StarFood ANYTHING = plain(0.002, 1, 0, StarFood.Show.PUFF);
	/** Coal burns this long, and any other fuel is worth half of it. */
	private static final double COAL_TICKS = 1_600;

	private StarFoods() {
	}

	public static void initialize() {
		DynamicRegistries.registerSynced(REGISTRY, StarFood.CODEC);
	}

	private static StarFood plain(double mass, double kelvin, double stability, StarFood.Show show) {
		return new StarFood(Optional.empty(), Optional.empty(), mass, kelvin, stability, show, Integer.MIN_VALUE);
	}

	/** What the menu says of an item, or nothing. */
	public static @Nullable StarFood listed(RegistryAccess registries, ItemStack stack) {
		return best(registries, food -> food.items().isPresent() && stack.is(food.items().get()));
	}

	/** @param burnTicks how long the item burns in a furnace, or 0 */
	public static StarFood of(RegistryAccess registries, ItemStack stack, int burnTicks) {
		StarFood listed = listed(registries, stack);
		if (listed != null) {
			return listed;
		}
		if (burnTicks <= 0) {
			return ANYTHING;
		}
		double coals = Math.min(10, burnTicks / COAL_TICKS) / 2;
		return plain(0.02 * coals, 8 * coals, -0.004 * coals, StarFood.Show.SPARKS);
	}

	public static StarFood of(RegistryAccess registries, Entity creature) {
		StarFood listed = best(registries, food -> food.entities().isPresent() && food.entities().get().contains(creature.typeHolder()));
		return listed != null ? listed : ANYTHING;
	}

	private static @Nullable StarFood best(RegistryAccess registries, Predicate<StarFood> matching) {
		StarFood best = null;
		for (StarFood food : registries.lookupOrThrow(REGISTRY)) {
			if ((best == null || food.priority() > best.priority()) && matching.test(food)) {
				best = food;
			}
		}
		return best;
	}
}
