package fr.vyral.protostar.client.cinema;

import fr.vyral.protostar.client.dome.ClientDome;
import fr.vyral.protostar.client.dome.ClientDomes;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.DomeView;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import java.util.Collections;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What is filmed: a star, its base, and the player where they stood when the film began. All the places of a film are counted from here. */
final class Scene {
	/** After the end of any film. */
	private static final float OVER = 1.0E6F;
	/** Where the server starts the show of a pulsar that nobody wanted. */
	private static final int PULSAR_SHOW = 160;

	private final String film;
	private final BlockPos anchor;
	private final Vec3 foot;
	private final Vec3 player;
	private final Vec3 eyes;
	/** On the ground, from the star towards the player. */
	private final Vec3 back;
	private final Vec3 right;

	/** @param film it decides of what the time is counted from */
	Scene(String film, BlockPos anchor, Vec3 player, float eyeHeight) {
		this.film = film;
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

	/** The time of what is filmed, or below 0 when there is nothing to see any more. */
	float clock(long gameTime, float partialTick) {
		return switch (film) {
			case "dome" -> unfolding(gameTime, partialTick);
			case "draw" -> draw(gameTime, partialTick);
			case "escape" -> escape(gameTime, partialTick);
			case "quasar" -> star() == null || star().view().quasar().stage() == fr.vyral.protostar.star.Quasar.Stage.CALM ? -1 : star().omen() + partialTick;
			default -> birth(gameTime, partialTick);
		};
	}

	/** From the start of the change, whatever it leads to: nobody may guess it from the camera. */
	private float draw(long gameTime, float partialTick) {
		ClientStar star = star();
		if (star == null) {
			return -1;
		}
		float age = star.age(gameTime, partialTick);
		return switch (star.view().phase()) {
			case SQUEEZING -> 0;
			case TURNING -> star.view().motion().next() == StarStage.PULSAR ? StarBalance.HOLE_REVEAL + Math.max(0, age - PULSAR_SHOW) : age;
			case BURST -> StarBalance.HOLE_REVEAL + age;
			default -> OVER;
		};
	}

	/** From the end of the alarm, then on with the first gulp. */
	private float escape(long gameTime, float partialTick) {
		ClientStar star = star();
		if (star == null) {
			return -1;
		}
		return switch (star.view().phase()) {
			case ALARM -> 0;
			case COLLAPSING -> star.age(gameTime, partialTick);
			case DEVOURING -> Collapse.TICKS + star.age(gameTime, partialTick);
			default -> OVER;
		};
	}

	/** From the moment when the last rib was given to its foot. */
	private float unfolding(long gameTime, float partialTick) {
		ClientDome dome = ClientDomes.at(anchor);
		return dome == null || dome.view().ribs().contains(DomeView.NONE) ? -1 : Math.max(0, gameTime - Collections.max(dome.view().ribs()) + partialTick);
	}

	/** From the first pylon on. */
	private float birth(long gameTime, float partialTick) {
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
		if (!film.equals("ignition")) {
			ClientStar star = star();
			return star == null ? foot.add(0, DomeShape.CANNON_HEIGHT, 0) : star.centre(Minecraft.getInstance().level.getGameTime(), 0);
		}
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
