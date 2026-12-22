package fr.vyral.protostar.star;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.registry.ModComponents;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The star in whose light an item was forged. It keeps its colour, even far away from it.
 *
 * @param anchor where its anchor stands
 * @param kind   which list of colours, as in {@link StarTint}
 * @param heat   between 0 and 100. Below 0 when the star is out
 */
public record StarLink(GlobalPos anchor, int kind, int heat) {
	public static final Codec<StarLink> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			GlobalPos.CODEC.fieldOf("anchor").forGetter(StarLink::anchor),
			Codec.INT.optionalFieldOf("kind", 0).forGetter(StarLink::kind),
			Codec.INT.optionalFieldOf("heat", -1).forGetter(StarLink::heat)
	).apply(fields, StarLink::new));
	/** Small changes of the colour are not worth sending the item to everybody. */
	private static final int STEP = 4;
	/** The colour of cold magnets, before any star. */
	public static final int COLD = 0xFF5B7090;

	public static StarLink to(ServerLevel level, StarView star) {
		return new StarLink(GlobalPos.of(level.dimension(), star.anchor()), star.tint(), Math.round(star.heat() * 100 / STEP) * STEP);
	}

	public boolean out() {
		return heat < 0;
	}

	public int color() {
		return out() ? COLD : StarTint.of(kind, heat / 100F);
	}

	/** The star as it is now, or null when it is out, or not there any more. */
	public @Nullable StarView star(MinecraftServer server) {
		ServerLevel level = server.getLevel(anchor.dimension());
		StarView star = level == null ? null : StarIndex.of(level).at(anchor.pos());
		return star != null && star.phase().alight() ? star : null;
	}

	/** What the item should say now. The same as before when nothing worth telling has changed. */
	public StarLink now(MinecraftServer server) {
		StarView star = star(server);
		if (star == null) {
			return out() ? this : new StarLink(anchor, kind, -1);
		}
		StarLink next = to(server.getLevel(anchor.dimension()), star);
		return next.kind == kind && Math.abs(next.heat - heat) < STEP * 2 && !out() ? this : next;
	}

	public static @Nullable StarLink of(ItemStack stack) {
		return stack.get(ModComponents.STAR_LINK);
	}

	/** Writes the colour of today. Only when it has changed: any write sends the item to everybody around. */
	public static void refresh(MinecraftServer server, ItemStack stack) {
		StarLink link = of(stack);
		if (link != null) {
			StarLink now = link.now(server);
			if (!now.equals(link)) {
				stack.set(ModComponents.STAR_LINK, now);
			}
		}
	}
}
