package fr.vyral.protostar.client.dome;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarShow;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.DomeView;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** A dome as this player sees it: what the server said, and everything that turns, swings and shines by itself. */
public final class ClientDome {
	/** Without any star, the cannons wait for this place. */
	private static final double IDLE_HEIGHT = 34.6;
	/** From this radius on, a star leaves no room for the upper cap. */
	private static final float TOO_BIG = 19;
	private static final float TIRED = 0.45F;
	/** The giant has fallen into itself: everything goes out. */
	private static final int NIGHT = 148;

	/** Something that follows its target, softly, whatever the pace of the pictures. */
	static final class Glide {
		private float now;
		private float before;

		void to(float target, float speed) {
			before = now;
			now += (target - now) * speed;
		}

		void set(float value) {
			now = before = value;
		}

		void add(float more) {
			before = now;
			now += more;
		}

		float at(float partialTick) {
			return Mth.lerp(partialTick, before, now);
		}
	}

	private DomeView view;
	private long time;
	final Glide light = new Glide();
	final Glide capLow = new Glide();
	final Glide capTurn = new Glide();
	final Glide flower = new Glide();
	final Glide flowerTurn = new Glide();
	final Glide yaw = new Glide();
	final Glide pitch = new Glide();
	final Glide[] draw = new Glide[DomeShape.SIDES];
	final Glide[] power = new Glide[DomeShape.SIDES];
	final Glide[] heat = new Glide[DomeShape.SIDES];
	/** How much the plates around each rib glow: something comes that way. */
	final Glide[] alert = new Glide[DomeShape.SIDES];
	/** Ticks since a rib was torn off, or 0. */
	private final int[] torn = new int[DomeShape.SIDES];
	private static final int TORN = 46;
	private int clock;

	ClientDome(DomeView view) {
		this.view = view;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			draw[side] = new Glide();
			power[side] = new Glide();
			heat[side] = new Glide();
			alert[side] = new Glide();
		}
		light.set(view.lit() ? 1 : 0);
		capLow.set(roomForCap() ? 1 : 0);
	}

	void receive(DomeView next) {
		ClientStar star = star();
		for (int side = 0; side < DomeShape.SIDES; side++) {
			// A rib that goes while a hole hangs there does not fold back: it is torn away.
			if (view.ribs().get(side) != DomeView.NONE && next.ribs().get(side) == DomeView.NONE && star != null && star.view().stage() == StarStage.BLACK_HOLE) {
				torn[side] = 1;
			}
		}
		view = next;
	}

	public DomeView view() {
		return view;
	}

	public @Nullable ClientStar star() {
		ClientStar star = ClientStars.at(view.anchor());
		return star == null || star.view().phase() == StarPhase.FADING || star.view().phase() == StarPhase.BURST ? null : star;
	}

	private boolean roomForCap() {
		ClientStar star = star();
		if (star == null) {
			return true;
		}
		StarPhase phase = star.view().phase();
		// Whoever fights at the console must see what they fight. It closes under the hole once it is held.
		if (phase == StarPhase.SQUEEZING || phase == StarPhase.STRUGGLING || phase == StarPhase.TURNING || fights()) {
			return false;
		}
		return star.view().stage() != StarStage.BLUE_GIANT || star.view().radius() < TOO_BIG;
	}

	private boolean fights() {
		ClientFights.ClientFight fight = ClientFights.at(view.anchor());
		return fight != null && !fight.view().jolting();
	}

	/** Whether something is held in earnest: the machines of the dome wake up. */
	private boolean working() {
		ClientStar star = star();
		return view.lit() && star != null && star.view().phase().alight() && !star.view().asleep();
	}

	/** Where the middle of what hangs there is, from the middle of the dome. */
	Vec3 target(float partialTick) {
		ClientStar star = star();
		return star == null ? new Vec3(0, IDLE_HEIGHT, 0) : star.centre(time, partialTick).subtract(DomeShape.middle(view.anchor()));
	}

	void tick(long gameTime) {
		time = gameTime;
		clock++;
		boolean moving = ProtostarConfig.get().animations() && !view.asleep();
		ClientStar star = star();
		boolean working = working();
		boolean hole = star != null && star.view().stage() == StarStage.BLACK_HOLE;
		float strain = star == null ? 0 : Math.clamp((TIRED - star.view().stability()) / TIRED, 0F, 1F);
		ClientFights.ClientFight fight = ClientFights.at(view.anchor());
		// While nobody knows what the giant has become, there is no light at all.
		boolean night = star != null && star.view().phase() == StarPhase.TURNING && star.view().motion().next() == StarStage.BLACK_HOLE && star.age(gameTime, 0) > NIGHT && star.age(gameTime, 0) < StarBalance.HOLE_REVEAL;
		light.to(night ? 0 : (view.lit() ? view.asleep() ? 0.5F : 1 : 0) * (fight == null ? 1 : fight.strips()), night ? 0.35F : fight != null && fight.strips() < 1 ? 0.7F : 0.09F);
		capLow.to(roomForCap() ? 1 : 0, 0.03F);
		// Closed around its console in calm times. It opens for what is dangerous.
		boolean fighting = star != null && (star.view().phase() == StarPhase.SQUEEZING || star.view().phase() == StarPhase.STRUGGLING || star.view().phase() == StarPhase.TURNING || fight != null && !fight.view().jolting());
		flower.to(view.lit() && (view.closing() || hole) ? fighting ? 2 : 1 : 0, 0.03F);
		if (moving) {
			float pace = view.lit() ? 0.0016F + 0.006F * strain + (hole ? 0.0014F : 0) : 0;
			capTurn.add(pace);
			flowerTurn.add(-pace * 1.4F);
		}
		Vec3 target = target(1);
		float radius = star == null ? 0 : (float) star.view().radius();
		for (int side = 0; side < DomeShape.SIDES; side++) {
			boolean ready = view.cannon(side, gameTime) >= 1;
			Vec3 pivot = DomeShape.cannon(side);
			draw[side].to(ready ? (float) (DomeShape.CANNON_LENGTH - DomeShape.barrel(pivot, target, radius)) : 4, 0.06F);
			// One ring after the other, and one cannon after the other.
			boolean on = working && ready && clock > side * 4;
			power[side].to(on ? 1 : view.lit() && ready ? 0.3F : 0, on ? 0.05F : 0.08F);
			boolean rests = fight != null && ((fight.view().burnt() | fight.view().blind()) >> side & 1) != 0;
			if (rests) {
				power[side].to(0, 0.25F);
			}
			heat[side].to(rests ? 1 : fight != null && (fight.view().fighting() || fight.view().leaning()) ? fight.view().heat(side) : on ? 0.75F * strain : 0, 0.12F);
			alert[side].to(fight == null ? 0 : fight.alert[side].at(1), 0.5F);
			torn[side] = torn[side] > 0 && torn[side] < TORN ? torn[side] + 1 : 0;
		}
	}

	/** The turns of a cannon: beside, then up. */
	float[] aim(int side, float partialTick) {
		Vec3 way = target(partialTick).subtract(DomeShape.cannon(side));
		Vec3 ahead = DomeShape.out(DomeShape.angle(side)).scale(-1);
		Vec3 beside = new Vec3(-ahead.z, 0, ahead.x).scale(-1);
		// The same axes as in dome.vsh: beside is the north turned to the east.
		beside = new Vec3(Math.cos(DomeShape.angle(side)), 0, Math.sin(DomeShape.angle(side)));
		return new float[] {(float) Math.atan2(way.dot(beside), way.dot(ahead)), (float) Math.atan2(way.y, way.horizontalDistance())};
	}

	/** Where the light of a cannon comes out, from the middle of the dome. */
	Vec3 mouth(int side, float partialTick) {
		Vec3 pivot = DomeShape.cannon(side);
		return pivot.add(target(partialTick).subtract(pivot).normalize().scale(DomeShape.CANNON_LENGTH - draw[side].at(partialTick)));
	}

	/** What the star looks like right now, or null. */
	@Nullable StarShow show(float partialTick) {
		ClientStar star = star();
		return star == null ? null : StarShow.of(star, time, partialTick);
	}

	/** What lights the ground, the machines and the players once the shutters are closed: a little of the strips, a little of the star. */
	/** How much a quasar floods the hall, between 0 and 1. */
	float quasar(float partialTick) {
		ClientStar star = star();
		return star == null ? 0 : star.white(partialTick) * (0.4F + 0.6F * star.jets(partialTick));
	}

	public Vector3f inside(float partialTick) {
		float lit = light.at(partialTick);
		Vector3f sum = DomeRenderer.stripColor(this, partialTick).mul(0.045F + 0.07F * lit);
		StarShow show = show(partialTick);
		if (show != null && show.radius() > 0) {
			sum.add(DomeRenderer.colorOf(show, quasar(partialTick)).mul(0.11F * DomeRenderer.strengthOf(show, quasar(partialTick))));
		}
		return sum;
	}

	/** How far a rib that was torn off is on its way to the hole, between 0 and 1, or 0 when it is not. */
	float torn(int side, float partialTick) {
		return torn[side] == 0 ? 0 : Math.min(1, (torn[side] + partialTick) / TORN);
	}

	/** Whether all its ribs have met at the top. */
	boolean stands() {
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if (view.rib(side, time) < 1) {
				return false;
			}
		}
		return true;
	}

	public float closed(float partialTick) {
		return view.closed(time + partialTick);
	}

	double time(float partialTick) {
		return time + partialTick;
	}
}
