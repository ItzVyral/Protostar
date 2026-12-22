package fr.vyral.protostar.client.star;

import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import net.minecraft.util.Mth;

/**
 * What a star looks like at each moment of its life. Only maths: every player finds the same picture from the time alone,
 * and somebody who arrives in the middle joins the show where it is.
 *
 * @param radius in blocks. Nothing is drawn at 0
 * @param heat   between 0 and 1, for the colours
 * @param strain how much it shakes and swells, between 0 and 1
 * @param glare  how white it is, between 0 and 1
 * @param halo   how far and how bright its glow is. 1 for a quiet star
 * @param violet how much of the glow still belongs to the magnets, between 0 and 1
 * @param beams  the strength of the lines that hold it, between 0 and 1
 * @param light  what it sheds on the landscape. 1 for a quiet star of a good size
 * @param dark   how much of the light of the world it takes away, between 0 and 1
 */
public record StarShow(float radius, float heat, float strain, float glare, float halo, float violet, float beams, float light, float dark) {
	private static final StarShow NOTHING = new StarShow(0, 0, 0, 0, 0, 0, 0, 0, 0);
	/** How long an explosion lights the land, in ticks. */
	private static final float LAST_LIGHT = 330;
	/** The knot of plasma before the birth, in blocks. */
	private static final float KNOT = 0.75F;

	public static StarShow of(ClientStar star, long gameTime, float partialTick) {
		float age = star.age(gameTime, partialTick);
		return switch (star.view().phase()) {
			case IGNITING -> igniting(age);
			case BURNING, ALARM -> burning(star, gameTime, partialTick, age);
			case COLLAPSING -> collapsing(star, partialTick, age);
			case BURST -> burst(StarFury.of(star.view()), age);
			case FADING -> fading(star, partialTick, age);
		};
	}

	/** How much the red of the danger colours what is around the star, between 0 and 1. */
	static float alert(ClientStar star, long gameTime, float partialTick) {
		return switch (star.view().phase()) {
			case ALARM -> star.view().asleep() ? 0 : smooth(star.age(gameTime, partialTick), 0, 30);
			case COLLAPSING -> 1;
			default -> 0;
		};
	}

	/** How dark the world gets while the plasma gathers. */
	static float ignitionDark(float age) {
		float gathering = smooth(age, Ignition.CONVERGENCE - 40, Ignition.COUNTDOWN) * 0.65F;
		return Math.max(gathering, smooth(age, Ignition.COUNTDOWN, Ignition.SILENCE + 10) * 0.94F);
	}

	private static StarShow igniting(float age) {
		float gathered = smooth(age, Ignition.CONVERGENCE, Ignition.COUNTDOWN);
		float beams = age < Ignition.SILENCE ? 1 : Math.max(0, 1 - (age - Ignition.SILENCE) / 4);
		float dark = ignitionDark(age);
		if (age >= Ignition.SILENCE) {
			// One white point, that hardly dares to shine.
			float held = 1 - (age - Ignition.SILENCE) / (Ignition.BIRTH - Ignition.SILENCE);
			float point = 0.13F + 0.05F * Mth.sin(age * 0.9F) * held;
			return new StarShow(age < Ignition.BIRTH ? point : 0.02F, 1, 0, 1, 1, 0.2F, beams, 0, dark);
		}
		if (gathered <= 0) {
			return new StarShow(0, 0, 0, 0, 0, 0, beams, 0, dark);
		}
		float beat = age < Ignition.COUNTDOWN ? 0 : pulse((age - Ignition.COUNTDOWN) % Ignition.HEARTBEAT);
		float squeezed = 1 - 0.55F * smooth(age, Ignition.COUNTDOWN, Ignition.SILENCE);
		float radius = KNOT * gathered * squeezed * (1 + 0.6F * beat + 0.06F * Mth.sin(age * 0.8F));
		return new StarShow(radius, 0.95F, 0.6F * gathered, 0.25F + 0.5F * beat, 0.6F + 0.5F * gathered + 0.7F * beat, 1 - 0.3F * beat, beams, 0.35F * beat, dark * (1 - 0.35F * beat));
	}

	private static StarShow burning(ClientStar star, long gameTime, float partialTick, float age) {
		float radius = (float) StarBalance.radius(star.mass(partialTick));
		float heat = (float) (star.kelvin(partialTick) / StarBalance.HOTTEST);
		float stability = star.stability(partialTick);
		float strain = Math.clamp((0.35F - stability) / 0.35F, 0F, 1F);
		float glare = 0;
		float light = 1;
		float halo = 1;
		if (star.view().phase() == StarPhase.ALARM) {
			strain = 0.7F + 0.3F * Math.min(1, age / StarBalance.ALARM_TICKS);
			// The whole landscape breathes with the klaxon.
			float breath = 0.5F + 0.5F * Mth.sin(age * Mth.TWO_PI / 40);
			light = 0.55F + 0.75F * breath;
			glare = 0.12F * breath;
		}
		float swallowed = star.sinceCreeper(gameTime, partialTick);
		if (swallowed >= 0 && swallowed < 30) {
			radius *= 1 + 0.15F * Mth.sin(swallowed / 30 * Mth.PI) * (1 - swallowed / 60);
		}
		float born = star.sinceBirth(gameTime, partialTick);
		if (born < Ignition.SETTLED) {
			// It bursts out, too big, then falls back into the arms of the field.
			float out = born < 26 ? 1.4F * easeOut(born / 26) : 1 + 0.4F * Mth.cos(Math.min(1, (born - 26) / 170) * Mth.HALF_PI) * (1 + 0.12F * Mth.sin(born * 0.22F));
			radius *= out;
			glare = Math.max(glare, 1 - smooth(born, 4, 110));
			halo = 1 + 1.6F * (1 - smooth(born, 0, 130));
			strain = Math.max(strain, 0.75F * (1 - smooth(born, 60, Ignition.SETTLED)));
			light = 1 + 1.3F * (1 - smooth(born, 0, 160));
		}
		// A bigger star lights better.
		return new StarShow(radius, heat, strain, glare, halo, 0, 1, light * Math.clamp(radius / 3, 0F, 1.15F), 0);
	}

	private static StarShow collapsing(ClientStar star, float partialTick, float age) {
		if (age >= Collapse.TICKS - Collapse.HELD) {
			// Everything is inside. One black breath.
			return new StarShow(0.14F, 1, 0, 1, 1, 0, 0, 0, 0.97F);
		}
		float done = Math.clamp(age / (Collapse.TICKS - Collapse.HELD), 0F, 1F);
		float radius = (float) StarBalance.radius(star.mass(partialTick)) * (1 - 0.86F * done * done) * (1 + 0.05F * Mth.sin(age * 1.7F));
		float heat = Mth.lerp(done, (float) (star.kelvin(partialTick) / StarBalance.HOTTEST), 1);
		return new StarShow(radius, heat, 1, done * done, 1 + 0.5F * done, 0, Mth.sin(age * 1.3F) > done * 2 - 1 ? 1 - 0.5F * done : 0, 1 - 0.7F * done, 0.5F * done);
	}

	/** The heart of the fire, soon hidden by it, and its light on the land: white, then blood orange. */
	private static StarShow burst(StarFury fury, float age) {
		if (age >= LAST_LIGHT) {
			return NOTHING;
		}
		float radius = age < 18 ? (float) fury.fireball() * 0.6F * (1 - (float) Math.exp(-age / 5)) : 0;
		float glare = (float) Math.exp(-age / 16);
		float flicker = 1 + 0.07F * Mth.sin(age * 1.3F) + 0.05F * Mth.sin(age * 2.9F);
		float light = (2 * (float) Math.exp(-age / 24) + 1.15F * (float) Math.exp(-age / 95)) * flicker * (1 - smooth(age, LAST_LIGHT - 80, LAST_LIGHT));
		return new StarShow(radius, 0.26F + 0.74F * (float) Math.exp(-age / 45), 0.5F, glare, radius > 0 ? 1.6F : 0, 0, 0, light, 0);
	}

	private static StarShow fading(ClientStar star, float partialTick, float age) {
		float left = 1 - smooth(age, 0, Collapse.FADING_TICKS);
		float heat = (float) (star.kelvin(partialTick) / StarBalance.HOTTEST);
		return left <= 0 ? NOTHING : new StarShow((float) StarBalance.radius(star.mass(partialTick)) * (0.15F + 0.85F * left), heat * (0.35F + 0.65F * left), 0, 0, left, 0, left, left * 0.9F, 0);
	}

	/** From 0 to 1 between two moments, without a jolt. */
	static float smooth(float value, float from, float to) {
		float t = Math.clamp((value - from) / (to - from), 0F, 1F);
		return t * t * (3 - 2 * t);
	}

	private static float easeOut(float t) {
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** A beat of the heart: up at once, down slowly. */
	private static float pulse(float sinceBeat) {
		return sinceBeat < 2 ? sinceBeat / 2 : (float) Math.exp(-(sinceBeat - 2) / 5);
	}
}
