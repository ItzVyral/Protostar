package fr.vyral.protostar.client.render;

import com.mojang.serialization.MapCodec;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarTint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Registry;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Paints a layer of an item in the colour of the star it was forged under, as it is right now. */
public record StarTintSource() implements ItemTintSource {
	public static final StarTintSource INSTANCE = new StarTintSource();
	public static final MapCodec<StarTintSource> CODEC = MapCodec.unit(INSTANCE);
	/** On a shelf, before any star: the gold of the most common one. */
	private static final int UNBOUND = 0xFFFFC65A;

	public static void register() {
		if (!BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE.containsKey(Protostar.id("star"))) {
			Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, Protostar.id("star"), CODEC);
		}
	}

	/** The star itself when this player sees it, or what the item remembers. */
	public static int colorOf(@Nullable StarLink link) {
		if (link == null) {
			return UNBOUND;
		}
		ClientLevel level = Minecraft.getInstance().level;
		ClientStar star = level != null && link.anchor().dimension() == level.dimension() ? ClientStars.at(link.anchor().pos()) : null;
		if (star == null) {
			return link.color();
		}
		return star.view().phase().alight() ? StarTint.of(star.view().tint(), star.view().heat()) : StarLink.COLD;
	}

	@Override
	public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
		return ARGB.opaque(colorOf(StarLink.of(stack)));
	}

	@Override
	public MapCodec<StarTintSource> type() {
		return CODEC;
	}
}
