package fr.vyral.protostar.star;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/** Looks for a star from a block. Glass and leaves let its light through: only what hides the view stops it. */
public final class StarSight {
	/** @param star the closest one that nothing hides, or null. {@code hidden} says that there is one behind something */
	public record Found(@Nullable StarView star, double distance, boolean hidden) {
	}

	private StarSight() {
	}

	public static Found look(ServerLevel level, BlockPos from, Vec3 eye, double range) {
		StarView nearest = null;
		double distance = range;
		boolean hidden = false;
		for (StarView star : StarIndex.of(level).stars()) {
			// From its surface: a star that grows is never further away.
			double away = star.centre().distanceTo(eye) - star.radius();
			if (star.asleep() || !star.phase().alight() || away > distance) {
				continue;
			}
			if (clear(level, from, eye, surface(star, eye))) {
				nearest = star;
				distance = away;
			} else {
				hidden = true;
			}
		}
		return new Found(nearest, distance, nearest == null && hidden);
	}

	/** Up to the surface: the middle of the star is hidden by the star itself. */
	public static Vec3 surface(StarView star, Vec3 eye) {
		return star.centre().add(eye.subtract(star.centre()).normalize().scale(star.radius()));
	}

	private static boolean clear(Level level, BlockPos own, Vec3 from, Vec3 to) {
		// Starts out of the block itself, which would be the first obstacle.
		Vec3 start = from.add(to.subtract(from).normalize().scale(Math.min(0.95, from.distanceTo(to))));
		BlockHitResult hit = level.clip(new ClipContext(start, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(own);
	}
}
