package fr.vyral.protostar.client.star;

import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.hole.Precession;
import fr.vyral.protostar.star.Quasar;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarView;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A star as this player sees it: what the server said, softened, and the traces of what it has just eaten. */
public final class ClientStar {
	/** Something was swallowed whole: the noise comes from inside, later. */
	private static final int CREEPER_DELAY = 30;
	private static final float SMOOTHING = 0.12F;

	final DangerZone zone = new DangerZone();
	private StarView view;
	private float mass;
	private float kelvin;
	private float stability;
	private float massBefore;
	private float kelvinBefore;
	private float stabilityBefore;
	/** Its size, and how high above its anchor it hangs, in blocks: when it becomes something else, it takes its time. */
	private float radius;
	private float radiusBefore;
	private float height;
	private float heightBefore;
	/** How far the axis of a quasar leans, in degrees, and how bright its jets are. */
	private Vec3 lean = Vec3.ZERO;
	private Vec3 leanBefore = Vec3.ZERO;
	private float jets;
	private float jetsBefore;
	/** How white its disc is, and how much its jets are torn when they touch something. */
	private float white;
	private float whiteBefore;
	private float torn;
	private float tornBefore;
	/** Ticks since the omen started, then since the light, as this player saw them. */
	private int omen;
	private int lit;
	/** When it was lit, if this player saw it. */
	private long birth = Long.MIN_VALUE / 2;
	/** The time of its surface. It stops while the ring sleeps. */
	private long life;
	private boolean animated = true;

	private StarFood.Show meal = StarFood.Show.PUFF;
	private Vec3 mealSide = new Vec3(0, -1, 0);
	private long mealTime = Long.MIN_VALUE / 2;
	private long creeperTime = Long.MIN_VALUE / 2;
	private long now;

	ClientStar(StarView view) {
		this.view = view;
		mass = massBefore = view.mass();
		kelvin = kelvinBefore = view.kelvin();
		stability = stabilityBefore = view.stability();
		settle(view);
		life = Math.floorMod(view.seed(), 60_000);
	}

	void receive(StarView next) {
		if (view.phase() == StarPhase.IGNITING && next.phase() == StarPhase.BURNING) {
			birth = next.since();
			mass = massBefore = next.mass();
			kelvin = kelvinBefore = next.kelvin();
			stability = stabilityBefore = next.stability();
			settle(next);
		}
		if (view.phase() == StarPhase.TURNING && next.phase() != StarPhase.TURNING) {
			// The show has just ended on what the star is now.
			mass = massBefore = next.mass();
			kelvin = kelvinBefore = next.kelvin();
			settle(next);
		}
		view = next;
	}

	private void settle(StarView view) {
		radius = radiusBefore = view.radius();
		height = heightBefore = (float) StarBalance.height(view.stage(), view.mass());
	}

	void tick(Level level) {
		now = level.getGameTime();
		animated = ProtostarConfig.get().animations();
		massBefore = mass;
		kelvinBefore = kelvin;
		stabilityBefore = stability;
		mass += (view.mass() - mass) * SMOOTHING;
		kelvin += (view.kelvin() - kelvin) * SMOOTHING;
		stability += (view.stability() - stability) * SMOOTHING;
		radiusBefore = radius;
		heightBefore = height;
		radius += (view.radius() - radius) * SMOOTHING;
		height += ((float) StarBalance.height(view.stage(), view.mass()) - height) * SMOOTHING;
		leanBefore = lean;
		jetsBefore = jets;
		boolean burns = view.quasar().stage() == Quasar.Stage.BURNING;
		if (burns) {
			lean = lean.lerp(new Vec3(view.quasar().leanX(), 0, view.quasar().leanZ()), jets == 0 ? 1 : SMOOTHING);
		}
		jets = Math.clamp(jets + (burns ? 0.09F : -0.03F), 0F, 1F);
		boolean waits = view.quasar().stage() == Quasar.Stage.OMEN;
		omen = waits || burns ? omen + 1 : 0;
		lit = burns ? lit + 1 : 0;
		whiteBefore = white;
		tornBefore = torn;
		white += Math.clamp((burns ? 1 : waits ? 0.75F * Math.min(1, omen / 160F) : 0) - white, -0.02F, 0.08F);
		torn += ((burns && Math.hypot(view.quasar().leanX(), view.quasar().leanZ()) > Precession.LICKS ? 1 : 0) - torn) * 0.15F;
		if (creeperTime == now) {
			StarCues.digested(this);
		}
		if (!view.asleep() && animated) {
			life = (life + 1) % Math.round(StarLook.LOOP * 20);
		}
	}

	void ate(StarFood.Show show, Vec3 from) {
		mealTime = now;
		mealSide = from.lengthSqr() < 1.0E-6 ? new Vec3(0, -1, 0) : from.normalize();
		meal = show;
		StarCues.ate(this, show);
		if (show == StarFood.Show.CREEPER) {
			creeperTime = now + CREEPER_DELAY;
		}
	}

	public StarView view() {
		return view;
	}

	public float mass(float partialTick) {
		return Mth.lerp(partialTick, massBefore, mass);
	}

	public float kelvin(float partialTick) {
		return Mth.lerp(partialTick, kelvinBefore, kelvin);
	}

	public float stability(float partialTick) {
		return Mth.lerp(partialTick, stabilityBefore, stability);
	}

	float radius(float partialTick) {
		return Mth.lerp(partialTick, radiusBefore, radius);
	}

	/** Which way the upper jet of a quasar goes. The lower one goes the other way. */
	Vec3 axis(float partialTick) {
		Vec3 now = leanBefore.lerp(lean, partialTick);
		double angle = Math.toRadians(now.length());
		return angle < 1.0E-4 ? new Vec3(0, 1, 0) : now.normalize().scale(Math.sin(angle)).add(0, Math.cos(angle), 0);
	}

	/** Between 0 for an ordinary disc and 1 under a quasar. */
	public float white(float partialTick) {
		return Mth.lerp(partialTick, whiteBefore, white);
	}

	float torn(float partialTick) {
		return Mth.lerp(partialTick, tornBefore, torn);
	}

	/** Ticks since the omen of its quasar started, or 0. */
	public int omen() {
		return omen;
	}

	/** Ticks since its jets left, or 0. */
	public int lit() {
		return lit;
	}

	public float jets(float partialTick) {
		return Mth.lerp(partialTick, jetsBefore, jets);
	}

	/** Where its middle is drawn. */
	public Vec3 centre(long gameTime, float partialTick) {
		float high = Mth.lerp(partialTick, heightBefore, height) + StarShow.lift(this, gameTime, partialTick);
		return new Vec3(view.anchor().getX() + 0.5, view.anchor().getY() + high + 0.5, view.anchor().getZ() + 0.5).add(ClientFights.slid(view.anchor(), partialTick));
	}

	/** In seconds, for the shaders. */
	float seconds(float partialTick) {
		return (life + (view.asleep() || !animated ? 0 : partialTick)) / 20;
	}

	/** Ticks spent in this phase. */
	public float age(long gameTime, float partialTick) {
		return Math.max(0, gameTime - view.since() + partialTick);
	}

	/** Ticks since the blow of its end. Below 0 while a black hole is still eating. */
	float blown(long gameTime, float partialTick) {
		return gameTime - view.since() + partialTick - Collapse.fuse(view.stage());
	}

	/** Ticks since it was lit, or a lot when nobody saw it. */
	public float sinceBirth(long gameTime, float partialTick) {
		return Math.clamp(gameTime - birth + partialTick, 0, 1.0E6F);
	}

	/** Ticks since the creeper blew up inside, below 0 while it has not. */
	float sinceCreeper(long gameTime, float partialTick) {
		return Math.clamp(gameTime - creeperTime + partialTick, -1.0E6F, 1.0E6F);
	}

	Vec3 mealSide() {
		return mealSide;
	}

	/** The colour of the trace, with what is left of it as alpha. */
	int mealColor(long gameTime, float partialTick) {
		float age = gameTime - mealTime + partialTick;
		if (meal == StarFood.Show.CREEPER) {
			age = sinceCreeper(gameTime, partialTick);
		}
		float lasts = lasts(meal);
		if (age < 0 || age >= lasts) {
			return 0;
		}
		float grown = Math.min(1, age / 8);
		float left = 1 - age / lasts;
		return ARGB.color(strongest(meal) * grown * Math.min(1, left * 1.6F), color(meal));
	}

	private static float lasts(StarFood.Show show) {
		return switch (show) {
			case PUFF, STEAM, SPARKS -> 24;
			case SMOTHER -> 160;
			case CREEPER, NOVA -> 90;
			default -> 50;
		};
	}

	private static float strongest(StarFood.Show show) {
		return switch (show) {
			case PUFF, STEAM, SPARKS -> 0.12F;
			case SMOTHER -> 0.55F;
			case NOVA -> 1;
			case CREEPER, BOOM -> 0.75F;
			default -> 0.35F;
		};
	}

	private static int color(StarFood.Show show) {
		return switch (show) {
			case PUFF, SPARKS, FLARE -> 0xFFDB7D;
			case FLASH, STEAM, NOVA -> 0xDDF3FF;
			case SMOTHER -> 0x3A2630;
			case GOLDEN_RAIN, NAMING -> 0xFFD24A;
			case CHIME -> 0xC79BFF;
			case BOOM -> 0xFFF7DC;
			case CREEPER -> 0x6BE04E;
		};
	}
}
