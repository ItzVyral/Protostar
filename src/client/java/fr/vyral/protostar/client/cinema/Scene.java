package fr.vyral.protostar.client.cinema;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What is filmed: a star, its base, and the player where they stood when the film began. All the places of a film are counted from here. */
final class Scene {
	private final BlockPos anchor;
	private final Vec3 foot;
	private final Vec3 player;
	private final Vec3 eyes;
	/** On the ground, from the star towards the player. */
	private final Vec3 back;
	private final Vec3 right;

	Scene(BlockPos anchor, Vec3 player, float eyeHeight) {
		this.anchor = anchor;
		this.player = player;
		foot = Vec3.atBottomCenterOf(anchor);
		eyes = player.add(0, eyeHeight, 0);
		Vec3 towards = player.subtract(foot).multiply(1, 0, 1);
		back = towards.lengthSqr() < 0.25 ? new Vec3(0, 0, 1) : towards.normalize();
		right = new Vec3(back.z, 0, -back.x);
	}

	@Nullable ClientStar star() {
		return ClientStars.at(anchor);
	}

	/** The time of a birth, from the first pylon on, or below 0 when there is nothing to see any more. */
	float clock(long gameTime, float partialTick) {
		ClientStar star = star();
		if (star == null) {
			return -1;
		}
		if (star.view().phase() == StarPhase.IGNITING) {
			return star.age(gameTime, partialTick);
		}
		return star.view().phase() == StarPhase.BURNING ? Ignition.BIRTH + star.sinceBirth(gameTime, partialTick) : -1;
	}

	/** @param mirrored whether left and right change places: another way to film the same thing */
	Vec3 place(Film.Frame frame, Vec3 place, boolean mirrored) {
		return (frame == Film.Frame.PLAYER ? player : foot).add(right.scale(mirrored ? -place.x : place.x)).add(0, place.y, 0).add(back.scale(place.z));
	}

	Vec3 seen(Film.Frame frame, Film.Look look, boolean mirrored, float clock) {
		return switch (look.target()) {
			case STAR -> middle();
			case PLAYER -> eyes;
			case SPOT -> place(frame, look.spot(), mirrored);
			case PYLON -> pylon(clock);
		};
	}

	/** The middle of the star, or the place where it will be. */
	Vec3 middle() {
		return Vec3.atCenterOf(anchor).add(0, StarBalance.height(StarStage.PROTOSTAR, StarBalance.BIRTH_MASS), 0);
	}

	/** The head that has just lit up. The eye slides from each one to the next. */
	private Vec3 pylon(float clock) {
		float lit = Math.clamp(clock / Ignition.PYLON_STEP, 0F, Pylons.COUNT - 1F);
		int index = (int) lit;
		return Pylons.tip(anchor, index).lerp(Pylons.tip(anchor, Math.min(Pylons.COUNT - 1, index + 1)), Mth.smoothstep(lit - index));
	}

	Vec3 eyes() {
		return eyes;
	}
}
