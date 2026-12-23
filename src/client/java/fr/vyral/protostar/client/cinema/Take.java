package fr.vyral.protostar.client.cinema;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One shot, once a path was found for it in the real place: the camera never goes through a block, and nothing hides what it films. */
record Take(Film.Shot shot, List<Vec3> path, boolean mirrored) {
	private static final int CHECKS = 12;
	/** A branch may pass in front of the camera for a moment. */
	private static final int HIDDEN = 2;
	/** How far from every wall the camera stays. */
	private static final double ROOM = 0.35;

	Vec3 place(float along) {
		return Film.along(path, along);
	}

	Vec3 seen(Scene scene, float along, float clock) {
		Vec3 from = scene.seen(shot.frame(), shot.look(), mirrored, clock);
		return shot.look().equals(shot.then()) ? from : from.lerp(scene.seen(shot.frame(), shot.then(), mirrored, clock), along);
	}

	/** @return a path for each shot, or null if one of them has none: half a film is worse than no film */
	static @Nullable List<Take> choose(Level level, Player player, Film film, Scene scene) {
		List<Take> takes = new ArrayList<>();
		for (Film.Shot shot : film.shots()) {
			Take found = null;
			for (List<Vec3> path : shot.paths()) {
				for (int side = 0; side < 2 && found == null; side++) {
					boolean mirrored = side == 1;
					Take take = new Take(shot, path.stream().map(place -> scene.place(shot.frame(), place, mirrored)).toList(), mirrored);
					found = take.clear(level, player, scene) ? take : null;
				}
			}
			if (found == null) {
				return null;
			}
			takes.add(found);
		}
		return takes;
	}

	private boolean clear(Level level, Player player, Scene scene) {
		int hidden = 0;
		for (int check = 0; check <= CHECKS; check++) {
			float along = check / (float) CHECKS;
			Vec3 place = place(along);
			if (!free(level, place)) {
				return false;
			}
			float clock = shot.from() + (shot.to() - shot.from()) * along;
			Vec3 seen = seen(scene, along, clock);
			HitResult hit = level.clip(new ClipContext(place, seen, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
			// What is looked at may be a block itself.
			if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceToSqr(seen) > 2.5 * 2.5 && ++hidden > HIDDEN) {
				return false;
			}
		}
		return true;
	}

	private static boolean free(Level level, Vec3 place) {
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(place.subtract(ROOM, ROOM, ROOM)), BlockPos.containing(place.add(ROOM, ROOM, ROOM)))) {
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getFluidState(pos).isEmpty()) {
				return false;
			}
		}
		return level.hasChunk(BlockPos.containing(place).getX() >> 4, BlockPos.containing(place).getZ() >> 4);
	}
}
