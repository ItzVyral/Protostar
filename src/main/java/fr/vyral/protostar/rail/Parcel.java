package fr.vyral.protostar.rail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Items gliding along the rails. A parcel always belongs to exactly one rail, which saves and drops it:
 * it moves from one rail to the next in a single step, so it can neither vanish nor exist twice.
 */
public final class Parcel {
	/** Ticks spent on each rail: four blocks per second. */
	public static final int STEPS = 5;
	/** The middle of a rail, where a parcel without a destination waits. */
	static final int MIDDLE = 2;
	private static final AtomicInteger NEXT_ID = new AtomicInteger();

	/** What is saved. The route is not: it is found again, since the world may have changed meanwhile. */
	record Saved(ItemStack stack, Direction entry, int progress, Optional<BlockPos> origin) {
		private static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				ItemStack.CODEC.fieldOf("stack").forGetter(Saved::stack),
				Direction.CODEC.optionalFieldOf("entry", Direction.NORTH).forGetter(Saved::entry),
				Codec.INT.optionalFieldOf("progress", 0).forGetter(Saved::progress),
				BlockPos.CODEC.optionalFieldOf("origin").forGetter(Saved::origin)
		).apply(instance, Saved::new));
		static final Codec<List<Saved>> LIST_CODEC = CODEC.listOf();
	}

	final int id = NEXT_ID.incrementAndGet();
	final ItemStack stack;
	/** The container it was taken from, where it must not go back. */
	final @Nullable BlockPos origin;
	/** The side of the current rail it came in by. */
	Direction entry;
	int progress;
	/** The sides to leave by: the first one is that of the current rail, the last one leads into the target. */
	Direction[] route = {};
	int routeIndex;
	@Nullable RailPort target;
	/** The last tick it moved in, so that a parcel entering another rail does not move twice. */
	long movedAt;
	/** When to look for a destination again, while there is none. */
	long retryAt;
	private @Nullable ItemStack image;

	Parcel(ItemStack stack, @Nullable BlockPos origin, Direction entry) {
		this.stack = stack;
		this.origin = origin;
		this.entry = entry;
	}

	/** What the players see. Weighed once and for all. */
	ItemStack image(RegistryAccess registries) {
		if (image == null) {
			image = ParcelView.image(stack, registries);
		}
		return image.copyWithCount(stack.getCount());
	}

	static Parcel load(Saved saved) {
		Parcel parcel = new Parcel(saved.stack.copy(), saved.origin.orElse(null), saved.entry);
		// A parcel past the middle has lost its exit: it waits in the middle for a new one.
		parcel.progress = Math.clamp(saved.progress, 0, MIDDLE);
		return parcel;
	}

	Saved save() {
		return new Saved(stack.copy(), entry, progress, Optional.ofNullable(origin));
	}

	public ItemStack stack() {
		return stack;
	}

	/** Whether nothing wants these items for now. */
	public boolean isWaiting() {
		return target == null;
	}

	@Nullable Direction exit() {
		return routeIndex < route.length ? route[routeIndex] : null;
	}
}
