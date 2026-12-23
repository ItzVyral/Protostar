package fr.vyral.protostar.client.star;

import fr.vyral.protostar.client.dome.ClientFights;
import fr.vyral.protostar.dome.Experiment;
import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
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
 * @param kind   which list of colours it takes: see {@link StarTint}
 * @param open   only for a hole: how much of its disc is lit, from the inside out
 * @param bend   only for a hole: how much it bends the light, between 0 and 1
 */
public record StarShow(float radius, float heat, float strain, float glare, float halo, float violet, float beams, float light, float dark, int kind, float open, float bend) {
	private StarShow(float radius, float heat, float strain, float glare, float halo, float violet, float beams, float light, float dark, int kind) {
		this(radius, heat, strain, glare, halo, violet, beams, light, dark, kind, 1, 1);
	}

	private StarShow(float radius, float heat, float strain, float glare, float halo, float violet, float beams, float light, float dark) {
		this(radius, heat, strain, glare, halo, violet, beams, light, dark, StarTint.HEAT);
	}

	private StarShow in(int kind) {
		return new StarShow(radius, heat, strain, glare, halo, violet, beams, light, dark, kind, open, bend);
	}

	private static final StarShow NOTHING = new StarShow(0, 0, 0, 0, 0, 0, 0, 0, 0);
	/** How long an explosion lights the land, in ticks. */
	private static final float LAST_LIGHT = 330;
	/** Ticks between two calls of the klaxon, and between the last ones. */
	private static final float KLAXON = 40;
	private static final float HURRIED = 24;
	private static final int LAST_KLAXONS = 10;
	/** The knot of plasma before the birth, in blocks. */
	private static final float KNOT = 0.75F;

	public static StarShow of(ClientStar star, long gameTime, float partialTick) {
		float age = star.age(gameTime, partialTick);
		return switch (star.view().phase()) {
			case IGNITING -> igniting(age);
			case BURNING, ALARM, STRUGGLING -> burning(star, gameTime, partialTick, age).in(star.view().tint());
			case SQUEEZING -> squeezed(star, gameTime, partialTick, age);
			case COLLAPSING -> collapsing(star, partialTick, age).in(star.view().tint());
			case TURNING -> switch (star.view().motion().next()) {
				case PULSAR -> intoPulsar(star, partialTick, age);
				case BLACK_HOLE -> intoHole(star, partialTick, age);
				default -> intoGiant(star, partialTick, age);
			};
			case BURST -> star.view().stage() == StarStage.BLACK_HOLE ? opened(star, partialTick, age) : burst(StarFury.of(star.view()), age);
			case FADING -> fading(star, partialTick, age).in(star.view().tint());
			case DEVOURING -> devouring(star, partialTick, age);
		};
	}

	/** How much the red of the danger colours what is around the star, between 0 and 1. */
	static float alert(ClientStar star, long gameTime, float partialTick) {
		return switch (star.view().phase()) {
			case ALARM -> star.view().asleep() ? 0 : smooth(star.age(gameTime, partialTick), 0, 30);
			case COLLAPSING -> 1;
			case DEVOURING -> 0.55F;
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

	/** The two changes, in ticks: the breath that is held, then the moment when the new star is there. */
	static final int GIANT_BREATH = 60;
	static final int GIANT_WAVE = 240;
	static final int PULSAR_SILENCE = 100;
	static final int PULSAR_FLASH = 160;

	/** When the light of the new star runs over the land, counted from the seed. */
	static int wave(ClientStar star) {
		return switch (star.view().motion().next()) {
			case PULSAR -> PULSAR_FLASH;
			case BLACK_HOLE -> HOLE_FLASH;
			default -> GIANT_WAVE;
		};
	}

	/** How much higher than usual it hangs right now: a giant pushes itself up, and falls back down to become a hole. */
	static float lift(ClientStar star, long gameTime, float partialTick) {
		StarStage next = star.view().motion().next();
		if (star.view().phase() == StarPhase.DEVOURING || star.view().phase() == StarPhase.BURST && star.view().stage() == StarStage.BLACK_HOLE) {
			return (float) -Collapse.sunk(star.view().radius(), star.view().phase() == StarPhase.BURST ? 1_000 : star.age(gameTime, partialTick));
		}
		if (star.view().phase() != StarPhase.TURNING || next != StarStage.BLUE_GIANT && next != StarStage.BLACK_HOLE) {
			return 0;
		}
		float age = star.age(gameTime, partialTick);
		float moved = next == StarStage.BLUE_GIANT ? smooth(age, GIANT_BREATH, GIANT_WAVE) : smooth(age, HOLE_FALL, HOLE_FLASH);
		return moved * (float) (StarBalance.height(next, star.view().mass()) - StarBalance.height(star.view().stage(), star.view().mass()));
	}

	/** The end of a giant, in ticks: three beats of a heart of iron, the fall, one flash. Then nothing at all, and what is there. */
	static final int[] HOLE_BEATS = {8, 34, 72};
	static final int HOLE_FALL = 104;
	static final int HOLE_FLASH = 160;
	static final int HOLE_BENDS = 236;
	static final int HOLE_LIGHTS = 284;

	/** It turns to iron, stops, and falls into itself. Long after the flash, the stars start to slide around something. */
	private static StarShow intoHole(ClientStar star, float partialTick, float age) {
		float before = star.radius(partialTick);
		if (age < HOLE_FLASH) {
			float crusted = smooth(age, 0, HOLE_FALL - 8);
			float beat = 0;
			for (int start : HOLE_BEATS) {
				beat = Math.max(beat, age < start ? 0 : pulse(age - start));
			}
			float fallen = smooth(age, HOLE_FALL, HOLE_FLASH - 12);
			float radius = before * (1 - 0.12F * crusted) * (1 + 0.05F * beat * (1 - fallen)) * (1 - fallen * fallen);
			float heat = Mth.lerp(crusted, star.view().heat(), 0) + 0.26F * beat * (1 - fallen) + 0.9F * fallen;
			return new StarShow(Math.max(0.12F, radius), Math.min(1, heat), 0.5F * crusted, 0.85F * fallen * fallen, 1 - 0.75F * crusted + 0.5F * beat + 0.4F * fallen, 0, 1 - fallen,
					Math.max(0, 1.1F - 1.1F * crusted + 0.4F * beat * (1 - fallen)), 0.5F * crusted + 0.44F * fallen, StarTint.GIANT);
		}
		float since = age - HOLE_FLASH;
		float dark = 0.94F * smooth(since, 6, 20) * (1 - 0.35F * smooth(age, HOLE_BENDS, StarBalance.HOLE_TURNING_TICKS) - 0.65F * smooth(age, HOLE_LIGHTS, StarBalance.HOLE_TURNING_TICKS));
		if (age < HOLE_BENDS) {
			float flash = (float) Math.exp(-since / 5);
			return new StarShow(since < 14 ? 0.5F + 2.5F * flash : 0, 1, 0, 1, since < 14 ? 2.4F * flash : 0, 0, 0, 2.2F * flash, dark, StarTint.HOLE);
		}
		float after = (float) StarBalance.radius(StarStage.BLACK_HOLE, star.view().mass());
		float grown = smooth(age, HOLE_BENDS, HOLE_BENDS + 70);
		float opened = smooth(age, HOLE_LIGHTS, StarBalance.HOLE_TURNING_TICKS - 6);
		float heat = StarStage.BLACK_HOLE.heat(StarBalance.HOLE_BIRTH_KELVIN) * (1 + 0.8F * bump(age, HOLE_LIGHTS + 70, 60));
		return new StarShow(Math.max(0.05F, after * grown), heat, 0.4F * (1 - opened), 0, 1, 0, opened, 0.9F * opened, dark, StarTint.HOLE, opened, grown);
	}

	/** It holds its breath, swells, goes white, and comes out blue on the other side. */
	private static StarShow intoGiant(ClientStar star, float partialTick, float age) {
		float before = star.radius(partialTick);
		float after = (float) StarBalance.radius(StarStage.BLUE_GIANT, star.view().mass());
		float held = smooth(age, 0, GIANT_BREATH);
		float grown = smooth(age, GIANT_BREATH, GIANT_WAVE);
		float radius = Mth.lerp(grown, before * (1 - 0.18F * held), after * 1.08F) * (1 + 0.015F * held * Mth.sin(age * 1.1F));
		radius *= 1 - 0.074F * smooth(age, GIANT_WAVE, StarBalance.TURNING_TICKS);
		float white = smooth(age, GIANT_BREATH + 20, 150) * (1 - smooth(age, 160, GIANT_WAVE + 20));
		boolean blue = age >= 155;
		float heat = blue ? Mth.lerp(smooth(age, 155, GIANT_WAVE), 1, StarStage.BLUE_GIANT.heat(StarBalance.settledKelvin(StarStage.BLUE_GIANT, star.view().mass(), 0, false)))
				: Mth.lerp(smooth(age, GIANT_BREATH, 150), star.view().heat(), 1);
		float light = Mth.lerp(held, 1, 0.45F) + 1.1F * grown + 0.9F * bump(age, GIANT_WAVE, 40);
		return new StarShow(radius, heat, 0.35F * held * (1 - smooth(age, GIANT_WAVE, StarBalance.TURNING_TICKS)), 0.95F * white, 1 + 0.5F * white, 0, 1, light, 0.35F * held * (1 - grown), blue ? StarTint.GIANT : StarTint.HEAT);
	}

	/** It goes out under its crust, falls into itself, and nothing is left. Then a point that nobody can look at. */
	private static StarShow intoPulsar(ClientStar star, float partialTick, float age) {
		float before = star.radius(partialTick);
		if (age < PULSAR_SILENCE) {
			float crusted = smooth(age, 0, PULSAR_SILENCE - 10);
			return new StarShow(before * (1 - 0.35F * crusted * crusted), Mth.lerp(crusted, star.view().heat(), 0.1F), 0.5F * crusted, 0, 1 - 0.7F * crusted, 0, 1, 1 - 0.85F * crusted, 0.55F * crusted);
		}
		if (age < PULSAR_FLASH) {
			float fallen = smooth(age, PULSAR_SILENCE, PULSAR_SILENCE + 14);
			float left = before * 0.65F * (1 - fallen);
			return new StarShow(Math.max(0.05F, left), 0.05F, 1 - fallen, 0, 0.25F * (1 - fallen), 0, 1 - fallen, 0, 0.55F + 0.4F * fallen);
		}
		float since = age - PULSAR_FLASH;
		float radius = (float) StarBalance.radius(StarStage.PULSAR, star.view().mass()) * (1 + 1.5F * (float) Math.exp(-since / 9));
		return new StarShow(radius, 1, 0.3F * (float) Math.exp(-since / 30), 0.6F + 0.4F * (float) Math.exp(-since / 25), 1 + 1.4F * (float) Math.exp(-since / 22), 0, Math.min(1, since / 30),
				0.3F + 2 * (float) Math.exp(-since / 20), 0, StarTint.PULSAR);
	}

	/** The lasers close around it. It gets smaller, whiter, and beats faster and faster. */
	private static StarShow squeezed(ClientStar star, long gameTime, float partialTick, float age) {
		StarShow quiet = burning(star, gameTime, partialTick, age).in(star.view().tint());
		float done = smooth(age, 0, Experiment.SQUEEZE);
		float beat = pulse(age % Mth.lerp(done, 44, 18)) * (0.3F + 0.7F * done);
		ClientFights.ClientFight fight = ClientFights.at(star.view().anchor());
		float swell = fight == null ? 0 : fight.swell(partialTick);
		return new StarShow(quiet.radius * (1 - 0.3F * done + 0.02F * beat - 0.03F * swell), Math.min(1, quiet.heat + 0.35F * done), 0.25F + 0.6F * done, 0.12F + 0.3F * done * beat, 1 + 0.35F * done, 0, 1, quiet.light * (1 + 0.35F * beat * done), 0, StarTint.GIANT, 1, 1);
	}

	private static float bump(float value, float middle, float wide) {
		float away = Math.abs(value - middle) / wide;
		return away >= 1 ? 0 : (1 - away) * (1 - away);
	}

	/** How many times the klaxon has rung since the alarm: every two seconds, then faster and faster near the end. */
	static float klaxons(float age) {
		float last = StarBalance.ALARM_TICKS - LAST_KLAXONS * HURRIED;
		return age < last ? age / KLAXON : last / KLAXON + (age - last) / HURRIED;
	}

	private static StarShow burning(ClientStar star, long gameTime, float partialTick, float age) {
		float radius = star.radius(partialTick);
		float heat = star.view().stage().heat(star.kelvin(partialTick));
		float stability = star.stability(partialTick);
		float strain = Math.clamp((0.35F - stability) / 0.35F, 0F, 1F);
		float glare = 0;
		float light = 1;
		float halo = 1;
		if (star.view().phase() == StarPhase.ALARM) {
			strain = 0.7F + 0.3F * Math.min(1, age / StarBalance.ALARM_TICKS);
			// The whole landscape breathes with the klaxon.
			float breath = 0.5F + 0.5F * Mth.sin(klaxons(age) * Mth.TWO_PI);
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
		if (star.view().stage() == StarStage.BLACK_HOLE) {
			ClientFights.ClientFight fight = ClientFights.at(star.view().anchor());
			if (fight != null) {
				// It holds its breath, small and bright, then it strikes. Hungry, its disc goes dark.
				float tight = fight.tight(partialTick);
				boolean hungry = fight.view().threats().stream().anyMatch(threat -> threat.kind() == HoleFight.Kind.HUNGER);
				radius *= 1 - 0.22F * tight * (0.7F + 0.3F * Mth.sin(gameTime * 0.32F));
				heat = Math.min(1, heat * (hungry ? 0.45F : 1) + 0.3F * tight);
				strain = Math.max(strain, fight.view().fighting() ? 0.25F + 0.75F * (1 - fight.grip(partialTick)) : 0);
			}
			// The disc is the only light. Without it, the night is really a night.
			return new StarShow(radius, heat, strain, 0, halo, 0, 1, light * Math.min(1.05F, 1.7F * heat), 0);
		}
		// A bigger star lights better.
		if (star.view().stage() == StarStage.PULSAR) {
			// Tiny and blinding. Its nights stay dark: the beams do the rest.
			return new StarShow(radius, heat, strain, Math.max(glare, 0.6F), halo, 0, 1, 0.26F * light, 0);
		}
		return new StarShow(radius, heat, strain, glare, halo, 0, 1, light * Math.clamp(radius / 3, 0F, 1.15F), 0);
	}

	/** Wide open for minutes. It swells with every gulp, and the land around is only lit by what falls in. */
	private static StarShow devouring(ClientStar star, float partialTick, float age) {
		float since = age % Collapse.GULP;
		float gulp = smooth(since, 0, 5) * (1 - smooth(since, 5, 26));
		float grown = star.radius(partialTick) * (1 + 0.35F * smooth(age, 0, 400) + 0.07F * gulp);
		return new StarShow(grown, 0.72F + 0.28F * gulp, 0.35F + 0.5F * gulp, 0, 1, 0, 0, 0.62F + 0.3F * gulp, 0.3F * smooth(age, 0, 100), StarTint.HOLE, 1, 1);
	}

	/** It closes, black. One second without anything. Then the last blow, white and violet. */
	private static StarShow opened(ClientStar star, float partialTick, float age) {
		float since = age - Collapse.HOLE_BLAST;
		if (since >= 0) {
			float light = 2.4F * (float) Math.exp(-since / 20) + 1.1F * (float) Math.exp(-since / 80);
			return new StarShow(0, 0.6F, 0, since < 10 ? 1 : 0, since < 40 ? 2 * (float) Math.exp(-since / 12) : 0, 0, 0, light * (1 - smooth(since, LAST_LIGHT - 80, LAST_LIGHT)), 0, StarTint.PULSAR);
		}
		float left = 1 - smooth(age, 0, Collapse.HOLE_EATS);
		float grown = star.radius(partialTick) * 1.35F * (1 + 0.02F * Mth.sin(age * 0.7F));
		// A little light first, so that everybody sees what is happening. Then none at all.
		float dark = 0.45F + 0.53F * (1 - left);
		return new StarShow(Math.max(0.01F, grown * left), 0.25F * left, 1, 0, 0, 0, 0, 0.35F * left, dark, StarTint.HOLE, 0.5F * left, 1);
	}

	private static StarShow collapsing(ClientStar star, float partialTick, float age) {
		if (star.view().stage() == StarStage.BLACK_HOLE) {
			float done = Math.clamp(age / Collapse.TICKS, 0F, 1F);
			float heat = Mth.lerp(smooth(done, 0, 0.5F), StarStage.BLACK_HOLE.heat(star.kelvin(partialTick)), 1);
			float open = 1 - 0.5F * smooth(done, 0.6F, 1);
			return new StarShow(star.radius(partialTick) * (1 + 0.04F * Mth.sin(age * 0.9F) * done), Mth.lerp(smooth(done, 0.6F, 1), heat, 0.25F), 1, 0, 1, 0, Mth.sin(age * 1.3F) > done * 2 - 1 ? 1 - 0.5F * done : 0,
					1 - 0.65F * smooth(done, 0.5F, 1), 0.45F * done, StarTint.HOLE, open, 1);
		}
		if (age >= Collapse.TICKS - Collapse.HELD) {
			// Everything is inside. One black breath.
			return new StarShow(0.14F, 1, 0, 1, 1, 0, 0, 0, 0.97F);
		}
		float done = Math.clamp(age / (Collapse.TICKS - Collapse.HELD), 0F, 1F);
		// A giant takes one more breath before it falls into itself.
		float swollen = star.view().stage() == StarStage.BLUE_GIANT ? 0.2F * smooth(done, 0, 0.3F) * (1 - smooth(done, 0.3F, 0.5F)) : 0;
		float fallen = star.view().stage() == StarStage.BLUE_GIANT ? 0.95F * smooth(done, 0.32F, 1) : 0.86F * done * done;
		float radius = star.radius(partialTick) * (1 + swollen) * (1 - fallen) * (1 + 0.05F * Mth.sin(age * 1.7F));
		float heat = Mth.lerp(done, star.view().stage().heat(star.kelvin(partialTick)), 1);
		return new StarShow(radius, heat, 1, done * done, 1 + 0.5F * done, 0, Mth.sin(age * 1.3F) > done * 2 - 1 ? 1 - 0.5F * done : 0, 1 - 0.7F * done, 0.5F * done);
	}

	/** The heart of the fire, soon hidden by it, and its light on the land: white, then blood orange. */
	private static StarShow burst(StarFury fury, float real) {
		float age = real / (float) Collapse.slowness(fury);
		int second = Collapse.secondBlow(fury);
		float again = second > 0 && real > second ? 0.9F * (float) Math.exp((second - real) / 14) * smooth(real, second, second + 3) : 0;
		if (age >= LAST_LIGHT) {
			return NOTHING;
		}
		float radius = age < 18 ? (float) fury.fireball() * 0.6F * (1 - (float) Math.exp(-age / 5)) : 0;
		float glare = (float) Math.exp(-age / 16);
		float flicker = 1 + 0.07F * Mth.sin(age * 1.3F) + 0.05F * Mth.sin(age * 2.9F);
		float light = (2 * (float) Math.exp(-age / 24) + 1.15F * (float) Math.exp(-age / 95)) * flicker * (1 - smooth(age, LAST_LIGHT - 80, LAST_LIGHT)) + again;
		return new StarShow(radius, 0.26F + 0.74F * (float) Math.exp(-age / 45), 0.5F, glare, radius > 0 ? 1.6F : 0, 0, 0, light, 0);
	}

	private static StarShow fading(ClientStar star, float partialTick, float age) {
		float left = 1 - smooth(age, 0, Collapse.FADING_TICKS);
		float heat = star.view().stage().heat(star.kelvin(partialTick));
		return left <= 0 ? NOTHING : new StarShow(star.radius(partialTick) * (0.15F + 0.85F * left), heat * (0.35F + 0.65F * left), 0, 0, left, 0, left, left * 0.9F, 0);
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
