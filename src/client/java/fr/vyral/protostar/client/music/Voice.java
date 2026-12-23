package fr.vyral.protostar.client.music;

import java.util.SplittableRandom;

/** One note being played. It adds itself to the two channels of its track, block after block, until nothing of it is left. */
abstract class Voice {
	static final int RATE = Score.RATE;
	/** The shortest fade of all: what cuts a note without a click. */
	private static final int CUT = RATE / 50;
	private static final int WAVE = 2_048;
	private static final float[] SINE = new float[WAVE + 2];

	static {
		for (int i = 0; i < SINE.length; i++) {
			SINE[i] = (float) Math.sin(2 * Math.PI * i / WAVE);
		}
	}

	final Score.Note note;
	/** Samples already played, and the age at which the player lets go. */
	int age;
	int gate;
	boolean done;

	Voice(Score.Note note) {
		this.note = note;
		gate = note.gate();
	}

	static double hertz(double pitch) {
		return 440 * Math.pow(2, (pitch - 69) / 12);
	}

	/** Lets go of the note now, whatever was written. */
	final void release() {
		gate = Math.min(gate, age);
	}

	/** Adds samples {@code from} to {@code to}. {@code curve} is how loud and bright the track is at the end of them. */
	abstract void render(float[] left, float[] right, int from, int to, float curve);

	static Voice of(Score.Note note, boolean light) {
		return switch (note.track().instrument) {
			case "piano", "glass", "bell", "harp", "metal" -> new Ringing(note, light);
			case "strings", "spiccato", "choir", "horn", "bass" -> new Bowed(note, light);
			case "sub", "flute" -> new Blown(note);
			case "drum", "heart" -> new Struck(note);
			case "air" -> new Air(note);
			default -> throw new IllegalArgumentException("No instrument " + note.track().instrument);
		};
	}

	/** Drums and wind have no pitch that could be out of key. */
	static boolean pitched(String instrument) {
		return switch (instrument) {
			case "drum", "heart", "air" -> false;
			default -> true;
		};
	}

	/** A sine out of a table, for a phase counted in turns. */
	static float wave(double turns) {
		double at = (turns - Math.floor(turns)) * WAVE;
		int whole = (int) at;
		return SINE[whole] + (SINE[whole + 1] - SINE[whole]) * (float) (at - whole);
	}

	/** Cheap noise: the next state, whose bits are read as a number between -1 and 1 by {@link #noise}. */
	static int shuffle(int state) {
		state ^= state << 13;
		state ^= state >>> 17;
		return state ^ state << 5;
	}

	static float noise(int state) {
		return state * 4.656613E-10F;
	}

	/** Never zero, which would stay zero. */
	static int grain(Score.Note note) {
		return (int) (note.seed() >>> 32) | 1;
	}

	/** A rise and a fall without corners, 0 to 1. */
	static float smooth(double value) {
		double part = Math.clamp(value, 0, 1);
		return (float) (part * part * (3 - 2 * part));
	}

	/** Everything that is struck or plucked once and then dies away by itself: a sum of pure sounds, each with its own life. */
	static final class Ringing extends Voice {
		private static final double[] GLASS = {1, 2.002, 2.76, 4.07, 5.41};
		private static final double[] GLASS_LEVEL = {1, 0.22, 0.17, 0.07, 0.03};
		private static final double[] BELL = {0.5, 1, 1.19, 1.5, 2, 2.51, 3.01, 4.1};
		private static final double[] BELL_LEVEL = {0.55, 0.5, 0.3, 0.16, 0.5, 0.13, 0.09, 0.04};
		private static final double[] METAL = {1, 1.41, 1.93, 2.57, 3.28, 4.11};
		private static final double[] METAL_LEVEL = {0.7, 0.55, 0.5, 0.3, 0.2, 0.09};
		private final int partials;
		/** For each partial and each ear: the recurrence of a sine, and its two last values. */
		private final double[] turn;
		private final double[] last;
		private final double[] previous;
		private final double[] level;
		private final double[] fast;
		private final double[] slow;
		private final float[] now;
		private final double quick;
		private final int attack;
		private final double damper;
		private final float[] one = new float[Synth.BLOCK];
		private final float[] two = new float[Synth.BLOCK];
		private double hammer;
		private double hammerSmooth;
		private double hammerSmoother;
		private final double hammerTone;
		private int grain;
		private float damped = 1;

		Ringing(Score.Note note, boolean light) {
			super(note);
			SplittableRandom random = new SplittableRandom(note.seed());
			grain = grain(note);
			String kind = note.track().instrument;
			double base = hertz(note.pitch());
			float hard = note.velocity();
			double[] ratio;
			double[] loud;
			double life;
			double detune;
			double shape;
			switch (kind) {
				case "glass" -> {
					ratio = GLASS;
					loud = GLASS_LEVEL.clone();
					for (int i = 1; i < loud.length; i++) {
						loud[i] *= 0.4 + hard;
					}
					life = 6.5 * Math.pow(2, (74 - note.pitch()) / 22);
					detune = 1.1;
					shape = 0.9;
					quick = 0.35;
					attack = RATE / 300;
				}
				case "bell" -> {
					ratio = BELL;
					loud = BELL_LEVEL.clone();
					life = 9 * Math.pow(2, (62 - note.pitch()) / 24);
					detune = 1.6;
					shape = 0.55;
					quick = 0.4;
					attack = RATE / 350;
				}
				case "metal" -> {
					ratio = METAL;
					loud = METAL_LEVEL.clone();
					life = 10;
					detune = 5;
					shape = 0.25;
					quick = 0;
					attack = (int) (RATE * note.track().value("attack", 1.4F));
				}
				default -> {
					boolean harp = kind.equals("harp");
					// Struck strings are a little stiff: their partials are not quite multiples.
					double stiff = 0.00012 * Math.pow(2, (note.pitch() - 40) / 11);
					int count = (int) Math.clamp(7_000 / base, 3, light ? 6 : 14);
					ratio = new double[count];
					loud = new double[count];
					// Felt: the harder it is struck, the more of the high partials wake up.
					double open = harp ? 900 + 1_500 * hard + base : 330 + 2_300 * Math.pow(hard, 1.25) + 0.85 * base;
					double where = harp ? 0.31 : 0.121;
					for (int i = 0; i < count; i++) {
						int n = i + 1;
						ratio[i] = n * Math.sqrt(1 + stiff * n * n);
						double frequency = ratio[i] * base;
						double strike = Math.sqrt(Math.abs(Math.sin(Math.PI * n * where)) / Math.sin(Math.PI * where) + 0.02);
						double felt = 1 / (1 + Math.pow(frequency / open, 2.2));
						double board = frequency * frequency / (frequency * frequency + 75 * 75);
						loud[i] = strike * felt * board * Math.pow(n, harp ? -1.1 : -0.85);
					}
					life = (harp ? 5 : 10) * Math.pow(2, (57 - note.pitch()) / 17);
					detune = harp ? 0.4 : 0.8;
					shape = 0.33;
					quick = harp ? 0.5 : 0.68;
					attack = harp ? RATE / 600 : (int) (RATE * (0.0065 - 0.004 * hard));
				}
			}
			partials = ratio.length;
			double sum = 0;
			for (double value : loud) {
				sum += value * value;
			}
			double norm = 0.24 * (0.01 + Math.pow(hard, 1.4)) / Math.sqrt(sum);
			turn = new double[partials * 2];
			last = new double[partials * 2];
			previous = new double[partials * 2];
			level = new double[partials];
			fast = new double[partials];
			slow = new double[partials];
			now = new float[partials];
			for (int i = 0; i < partials; i++) {
				double cents = detune * (0.6 + 0.8 * random.nextDouble());
				double phase = kind.equals("metal") ? random.nextDouble() * 2 * Math.PI : 0;
				for (int ear = 0; ear < 2; ear++) {
					double angle = 2 * Math.PI * base * ratio[i] * Math.pow(2, (ear == 0 ? -cents : cents) / 1200) / RATE;
					turn[i * 2 + ear] = 2 * Math.cos(angle);
					last[i * 2 + ear] = Math.sin(phase - angle);
					previous[i * 2 + ear] = Math.sin(phase - 2 * angle);
				}
				boolean heard = base * ratio[i] < RATE * 0.42;
				level[i] = heard ? loud[i] * norm : 0;
				double rate = 6.9 / life * (1 + shape * (ratio[i] / ratio[0] - 1));
				fast[i] = -rate * 3.4;
				slow[i] = -rate * 0.8;
			}
			damper = 1 / (RATE * (double) note.track().value("release", kind.equals("piano") ? 0.16F : 0.5F));
			hammer = kind.equals("piano") ? 0.05 * hard + 0.004 : kind.equals("harp") ? 0.02 * hard : 0;
			hammerTone = 1 - Math.exp(-2 * Math.PI * (220 + 700 * hard) / RATE);
		}

		private double life(int partial, int at) {
			double seconds = (double) at / RATE;
			return level[partial] * (quick * Math.exp(fast[partial] * seconds) + (1 - quick) * Math.exp(slow[partial] * seconds));
		}

		@Override
		void render(float[] left, float[] right, int from, int to, float curve) {
			int count = to - from;
			java.util.Arrays.fill(one, 0, count, 0);
			java.util.Arrays.fill(two, 0, count, 0);
			boolean alive = false;
			for (int p = 0; p < partials; p++) {
				if (level[p] == 0) {
					continue;
				}
				float start = age == 0 ? (float) life(p, 0) : now[p];
				float end = (float) life(p, age + count);
				now[p] = end;
				if (end < 1e-5F && fast[p] * age < -3 * RATE) {
					level[p] = 0;
					continue;
				}
				alive = true;
				float step = (end - start) / count;
				float loud = start;
				double c0 = turn[p * 2];
				double c1 = turn[p * 2 + 1];
				double a = last[p * 2];
				double b = previous[p * 2];
				double c = last[p * 2 + 1];
				double d = previous[p * 2 + 1];
				for (int i = 0; i < count; i++) {
					double x = c0 * a - b;
					double y = c1 * c - d;
					b = a;
					a = x;
					d = c;
					c = y;
					one[i] += (float) x * loud;
					two[i] += (float) y * loud;
					loud += step;
				}
				last[p * 2] = a;
				previous[p * 2] = b;
				last[p * 2 + 1] = c;
				previous[p * 2 + 1] = d;
			}
			if (hammer > 1e-6) {
				double fades = Math.exp(-1.0 / (RATE * 0.022));
				for (int i = 0; i < count; i++) {
					grain = shuffle(grain);
					hammerSmooth += (noise(grain) * hammer - hammerSmooth) * hammerTone;
					hammerSmoother += (hammerSmooth - hammerSmoother) * hammerTone;
					hammer *= fades;
					one[i] += (float) hammerSmoother;
					two[i] += (float) hammerSmoother;
				}
			}
			float fade = (float) Math.exp(-count * damper);
			float until = age + count > gate ? damped * fade : damped;
			float step = (until - damped) / count;
			float held = damped;
			for (int i = 0; i < count; i++) {
				float loud = held * curve;
				if (age + i < attack) {
					loud *= smooth((double) (age + i) / attack);
				}
				float l = one[i] * loud;
				float r = two[i] * loud;
				left[from + i] += l + 0.35F * r;
				right[from + i] += r + 0.35F * l;
				held += step;
			}
			damped = until;
			age += count;
			done = !alive && hammer < 1e-6 || damped < 1e-4F;
		}
	}

	/** Several bows, or several singers, or a horn: a few saw waves that never quite agree, behind a filter that opens with the breath. */
	static final class Bowed extends Voice {
		private static final double[] CENTS = {-5.5, 6.5, 2.5, -8.5};
		private final int count;
		private final double[] phase;
		private final double[] rate;
		private final double[] drift;
		private final double[] step;
		private final double width;
		private final double sway;
		private final double swayAfter;
		private final double attack;
		private final double release;
		private final double base;
		private final double open;
		private final double track;
		private final double fall;
		private final float rise;
		private final float loud;
		private float level;
		private float shape = -1;
		private float lowLeft;
		private float bandLeft;
		private float lowRight;
		private float bandRight;
		private final float[] odd = new float[Synth.BLOCK];
		private final float[] even = new float[Synth.BLOCK];

		Bowed(Score.Note note, boolean light) {
			super(note);
			SplittableRandom random = new SplittableRandom(note.seed());
			String kind = note.track().instrument;
			count = light || kind.equals("bass") || kind.equals("spiccato") ? 2 : 4;
			phase = new double[count];
			rate = new double[count];
			drift = new double[count];
			step = new double[count];
			for (int i = 0; i < count; i++) {
				phase[i] = random.nextDouble();
				rate[i] = 4.7 + random.nextDouble() * 1.1;
				drift[i] = random.nextDouble() * 6.28;
			}
			double[] of = switch (kind) {
				// width, vibrato, its delay, attack, release, filter at rest, with the pitch, fully open, fall
				case "spiccato" -> new double[] {0.8, 2, 1, 0.01, 0.09, 220, 1.8, 7_500, 0.2};
				case "choir" -> new double[] {1.3, 13, 0.7, 0.8, 1.1, 600, 1, 6_000, 0};
				case "horn" -> new double[] {0.5, 4, 0.9, 0.09, 0.4, 140, 1.4, 5_200, 0};
				case "bass" -> new double[] {0.6, 3, 0.5, 0.05, 0.25, 130, 1.6, 2_600, 0};
				default -> new double[] {1, 7, 0.45, 0.45, 0.8, 240, 1.6, 7_800, 0};
			};
			width = of[0];
			sway = of[1];
			swayAfter = of[2];
			attack = note.track().value("attack", (float) of[3]);
			release = note.track().value("release", (float) of[4]);
			base = of[5];
			track = of[6];
			open = of[7] * note.track().value("bright", 1);
			fall = note.track().value("fall", (float) of[8]);
			rise = note.track().value("rise", 0);
			// High notes are thinner than low ones: they are played a little louder.
			loud = (float) (0.17 / Math.sqrt(count) * 2 * Math.pow(note.velocity(), 1.25) * (kind.equals("spiccato") ? 1.5 : 1));
		}

		/** A saw wave whose corners are rounded just enough not to fold back into sounds that nobody asked for. */
		private void saw(float[] out, int which, int n) {
			float at = (float) phase[which];
			float step = (float) this.step[which];
			float inverse = 1 / step;
			float edge = 1 - step;
			for (int i = 0; i < n; i++) {
				float saw = at + at - 1;
				if (at < step) {
					float x = at * inverse;
					saw -= x + x - x * x - 1;
				} else if (at > edge) {
					float x = (at - 1) * inverse;
					saw -= x * x + x + x + 1;
				}
				out[i] += saw;
				at += step;
				if (at >= 1) {
					at -= 1;
				}
			}
			phase[which] = at;
		}

		private double envelope(int at) {
			double seconds = (double) at / RATE;
			double held = smooth(seconds / attack);
			if (rise > 0) {
				held *= Math.pow(Math.min(1, (double) at / gate), rise);
			}
			if (fall > 0) {
				held *= Math.exp(-Math.max(0, seconds - attack) / fall);
			}
			if (at > gate) {
				double gone = (double) (at - gate) / (release * RATE);
				held *= gone >= 1 ? 0 : (1 - gone) * (1 - gone);
			}
			return held;
		}

		@Override
		void render(float[] left, float[] right, int from, int to, float curve) {
			int n = to - from;
			double seconds = (double) age / RATE;
			double part = Math.min(1, (double) age / Math.max(1, gate));
			double pitch = note.pitch() + (note.slide() - note.pitch()) * smooth(part);
			double frequency = hertz(pitch);
			double swaying = sway * smooth((seconds - swayAfter) / 0.9);
			for (int i = 0; i < count; i++) {
				double cents = CENTS[i] * width + swaying * Math.sin(6.2832 * rate[i] * seconds + drift[i]) + 3 * Math.sin(1.7 * seconds * (0.7 + 0.2 * i) + drift[i] * 2);
				step[i] = frequency * Math.pow(2, cents / 1200) / RATE;
			}
			float target = (float) envelope(age + n);
			float bright = target * (0.35F + 0.65F * note.velocity()) * (0.3F + 0.7F * curve);
			double cut = Math.min(RATE * 0.3, base + track * frequency + open * Math.pow(bright, 1.6));
			float g = (float) Math.tan(Math.PI * cut / RATE);
			float k = 1.35F;
			float a1 = 1 / (1 + g * (g + k));
			float a2 = g * a1;
			float a3 = g * a2;
			float until = target * curve * loud;
			if (shape < 0) {
				shape = curve;
				level = (float) envelope(age) * curve * loud;
			}
			float ramp = (until - level) / n;
			float now = level;
			java.util.Arrays.fill(odd, 0, n, 0);
			java.util.Arrays.fill(even, 0, n, 0);
			for (int v = 0; v < count; v++) {
				saw((v & 1) == 0 ? odd : even, v, n);
			}
			for (int i = 0; i < n; i++) {
				float l = odd[i] + 0.45F * even[i];
				float r = even[i] + 0.45F * odd[i];
				float v3 = l * now - lowLeft;
				float v1 = a1 * bandLeft + a2 * v3;
				float v2 = lowLeft + a2 * bandLeft + a3 * v3;
				bandLeft = 2 * v1 - bandLeft;
				lowLeft = 2 * v2 - lowLeft;
				left[from + i] += v2;
				v3 = r * now - lowRight;
				v1 = a1 * bandRight + a2 * v3;
				v2 = lowRight + a2 * bandRight + a3 * v3;
				bandRight = 2 * v1 - bandRight;
				lowRight = 2 * v2 - lowRight;
				right[from + i] += v2;
				now += ramp;
			}
			level = until;
			age += n;
			done = age > gate + release * RATE + RATE / 50 || fall > 0 && target < 1e-4 && seconds > attack;
		}
	}

	/** The very low note under everything, and a breath of flute: a few pure sounds that stay as long as they are held. */
	static final class Blown extends Voice {
		private final boolean flute;
		private final double attack;
		private final double release;
		private final double offset;
		private int grain;
		private double phase;
		private float level;
		private float low;
		private float band;

		Blown(Score.Note note) {
			super(note);
			flute = note.track().instrument.equals("flute");
			attack = note.track().value("attack", flute ? 0.11F : 0.25F);
			release = note.track().value("release", flute ? 0.28F : 0.6F);
			grain = grain(note);
			offset = new SplittableRandom(note.seed()).nextDouble() * 6.28;
		}

		@Override
		void render(float[] left, float[] right, int from, int to, float curve) {
			int n = to - from;
			double seconds = (double) (age + n) / RATE;
			double pitch = note.pitch() + (note.slide() - note.pitch()) * smooth(Math.min(1, (double) age / Math.max(1, gate)));
			double wave = Math.sin(6.2832 * 4.9 * seconds + offset) * smooth((seconds - 0.5) / 1.2);
			double step = hertz(pitch + (flute ? 0.09 * wave : 0)) / RATE;
			double held = smooth(seconds / attack);
			if (age + n > gate) {
				double gone = (age + n - gate) / (release * RATE);
				held *= gone >= 1 ? 0 : (1 - gone) * (1 - gone);
			}
			float hard = note.velocity();
			float until = (float) (held * curve * Math.pow(hard, 1.3) * (flute ? 0.26 * (1 + 0.07 * wave) : 0.42));
			float ramp = (until - level) / n;
			float now = level;
			// The harmonics that let small speakers hear a very low note, or that give the flute its body.
			float second = flute ? 0.1F + 0.22F * hard : 0.24F;
			float third = flute ? 0.05F + 0.08F * hard : 0.09F;
			float breath = flute ? 0.05F : 0;
			float g = (float) Math.tan(Math.PI * Math.min(0.4, step * 2));
			float a1 = 1 / (1 + g * (g + 0.5F));
			for (int i = 0; i < n; i++) {
				float s = wave(phase);
				float c = wave(phase + 0.25);
				// sin 2x and sin 3x without another call.
				float value = s + second * 2 * s * c + third * s * (4 * c * c - 1);
				phase += step;
				phase -= (int) phase;
				if (breath > 0) {
					grain = shuffle(grain);
					float high = noise(grain) - low - (g + 0.5F) * band;
					high *= a1;
					float b = g * high + band;
					band = g * high + b;
					float l = g * b + low;
					low = g * b + l;
					value += b * breath * 3;
				}
				left[from + i] += value * now;
				right[from + i] += value * now;
				now += ramp;
			}
			level = until;
			age += n;
			done = age > gate + release * RATE + 64;
		}
	}

	/** Skins: a great drum far away, and a heart. */
	static final class Struck extends Voice {
		private static final double[] RATIO = {1, 1.59, 2.14, 2.65};
		private static final double[] LEVEL = {1, 0.45, 0.28, 0.16};
		private static final double[] HEART = {1, 2, 3, 4.1};
		private static final double[] HEART_LEVEL = {1, 0.5, 0.2, 0.06};
		private final double base;
		private final double body;
		private final double drop;
		private final double fall;
		private final double attack;
		private final double click;
		private final double tone;
		private final double[] ratio;
		private final double[] level;
		private final double[] phase = new double[4];
		private final double loud;
		private int grain;
		private float smooth;
		private float smoother;

		Struck(Score.Note note) {
			super(note);
			boolean heart = note.track().instrument.equals("heart");
			float hard = note.velocity();
			base = note.pitch() > 0 ? hertz(note.pitch()) : heart ? 52 : 65;
			body = note.track().value("body", heart ? 0.12F : 0.4F);
			drop = heart ? 0.7 : 0.5;
			fall = heart ? 0.035 : 0.04;
			attack = heart ? 0.008 : 0.0025;
			click = heart ? 0.9 : 1.5;
			tone = 1 - Math.exp(-6.2832 * (heart ? 210 : 420 + 2_400 * hard) / RATE);
			ratio = heart ? HEART : RATIO;
			level = heart ? HEART_LEVEL : LEVEL;
			loud = Math.pow(hard, 1.4) * (heart ? 0.6 : 0.5);
			grain = grain(note);
		}

		@Override
		void render(float[] left, float[] right, int from, int to, float curve) {
			double seconds = (double) age / RATE;
			double bend = Math.exp(-seconds / fall);
			double bending = Math.exp(-1 / (fall * RATE));
			double snap = Math.exp(-seconds / 0.03) * click;
			double snapping = Math.exp(-1 / (0.03 * RATE));
			double[] now = new double[4];
			double[] dying = new double[4];
			for (int m = 0; m < 4; m++) {
				now[m] = level[m] * Math.exp(-seconds * (1 + m) / body);
				dying[m] = Math.exp(-(1.0 + m) / (body * RATE));
			}
			for (int i = from; i < to; i++) {
				double fallen = base * (1 + drop * bend) / RATE;
				bend *= bending;
				double value = 0;
				for (int m = 0; m < 4; m++) {
					phase[m] += fallen * ratio[m];
					if (now[m] > 1e-4) {
						value += now[m] * wave(phase[m]);
						now[m] *= dying[m];
					}
				}
				if (snap > 1e-4) {
					grain = shuffle(grain);
					smooth += (float) ((noise(grain) * snap - smooth) * tone);
					snap *= snapping;
				} else {
					smooth -= smooth * tone;
				}
				smoother += (float) ((smooth - smoother) * tone);
				float out = (float) ((value + smoother) * loud * curve * (age < attack * RATE ? smooth(age / attack / RATE) : 1));
				age++;
				left[i] += out;
				right[i] += out;
			}
			done = age > RATE * body * 9 + 64;
		}
	}

	/** Wind: noise through a narrow door. With "rise" it swells until the very end of the note, then stops. */
	static final class Air extends Voice {
		private int grain;
		private final float rise;
		private final double attack;
		private final double release;
		private final float[] low = new float[2];
		private final float[] band = new float[2];
		private float level;

		Air(Score.Note note) {
			super(note);
			grain = grain(note);
			rise = note.track().value("rise", 0);
			attack = note.track().value("attack", 1.5F);
			release = note.track().value("release", 1.5F);
		}

		@Override
		void render(float[] left, float[] right, int from, int to, float curve) {
			int n = to - from;
			double part = Math.min(1, (double) (age + n) / gate);
			double held = smooth((double) (age + n) / RATE / attack);
			if (rise > 0) {
				held *= Math.pow(part, rise);
			}
			if (age + n > gate) {
				double gone = (age + n - gate) / (release * RATE);
				held *= gone >= 1 ? 0 : (1 - gone) * (1 - gone);
			}
			float until = (float) (held * curve * Math.pow(note.velocity(), 1.3) * 0.5);
			float ramp = (until - level) / n;
			double center = hertz(note.pitch() + (note.slide() - note.pitch()) * part);
			float g = (float) Math.tan(Math.PI * Math.min(0.42, center / RATE));
			float k = 0.55F;
			float a1 = 1 / (1 + g * (g + k));
			for (int ear = 0; ear < 2; ear++) {
				float[] out = ear == 0 ? left : right;
				float now = level;
				float l = low[ear];
				float b = band[ear];
				for (int i = from; i < to; i++) {
					grain = shuffle(grain);
					float v3 = noise(grain) - l;
					float v1 = a1 * (b + g * v3);
					float v2 = l + g * v1;
					b = 2 * v1 - b;
					l = 2 * v2 - l;
					out[i] += v1 * k * now;
					now += ramp;
				}
				low[ear] = l;
				band[ear] = b;
			}
			level = until;
			age += n;
			done = age > gate + release * RATE;
		}
	}
}
