package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

/**
 * What happens when a star eats something: one file each, in {@code data/<namespace>/protostar/star_food}.
 *
 * @param items     the items it speaks of, or {@code entities} for creatures
 * @param mass      in points, for a single item
 * @param kelvin    in kelvins
 * @param stability between -1 and 1
 * @param show      what the players see
 * @param priority  when several files speak of the same item, the highest wins
 */
public record StarFood(Optional<HolderSet<Item>> items, Optional<HolderSet<EntityType<?>>> entities, double mass, double kelvin, double stability, Show show, int priority) {
	public static final Codec<StarFood> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			RegistryCodecs.holderSet(Registries.ITEM).optionalFieldOf("items").forGetter(StarFood::items),
			RegistryCodecs.holderSet(Registries.ENTITY_TYPE).optionalFieldOf("entities").forGetter(StarFood::entities),
			Codec.doubleRange(-100, 100).optionalFieldOf("mass", 0.0).forGetter(StarFood::mass),
			Codec.doubleRange(-12_000, 12_000).optionalFieldOf("kelvin", 0.0).forGetter(StarFood::kelvin),
			Codec.doubleRange(-1, 1).optionalFieldOf("stability", 0.0).forGetter(StarFood::stability),
			Show.CODEC.optionalFieldOf("show", Show.PUFF).forGetter(StarFood::show),
			Codec.INT.optionalFieldOf("priority", 0).forGetter(StarFood::priority)
	).apply(fields, StarFood::new));

	/** How the star takes it. Sent to the players by its position in this list. */
	public enum Show implements StringRepresentable {
		PUFF("puff"),
		SPARKS("sparks"),
		FLASH("flash"),
		/** A dark spot that spreads, then fades. */
		SMOTHER("smother"),
		GOLDEN_RAIN("golden_rain"),
		FLARE("flare"),
		STEAM("steam"),
		CHIME("chime"),
		BOOM("boom"),
		/** Swallowed whole. The noise comes later. */
		CREEPER("creeper"),
		NOVA("nova"),
		/** Gives its name to the star. */
		NAMING("naming");

		public static final Codec<Show> CODEC = StringRepresentable.fromEnum(Show::values);
		private final String id;

		Show(String id) {
			this.id = id;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}

	public StarState.Meal meal() {
		return new StarState.Meal(mass, kelvin, stability);
	}
}
