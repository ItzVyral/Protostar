package fr.vyral.protostar.client.music;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * A piece of music, read from a small text file: assets/protostar/music/*.score.
 *
 * <pre>
 * room decay=5 size=1 damp=0.4      the hall it is played in
 * section NAME                      a stretch that can be looped, or left at any bar
 * tempo 60 9~48 13=60               beats per minute; "~" slides there until bar 9, "=" jumps there at bar 13
 * meter 4 7=3                       beats in a bar
 * silence 8                         bars where even the echo stops
 * track NAME INSTRUMENT key=value   gain, pan, send (to the hall), layer, attack, release, pedal (beats), human (ms), roll (ms), rise
 * curve 1=0.2 5=0.9                 how loud and how bright, from bar to bar
 * voice                             another line of notes on the same track, from its first bar
 * | p &lt; A3:1 D4:1 f F#4:2 | . | % |  bars; "." is an empty one, "%" the one before again
 * play SECTION 1-8 layer layer      what the listening tool plays, in this order
 * </pre>
 *
 * A note is PITCH:BEATS, a chord D3+A3+F#4:4, a slide D2~C#2:8, a rest .:2, a drum x:1. After it: "&amp;" ties it to the next one,
 * "!" stresses it, "?" softens it, "'" shortens it. n pp p mp mf f ff set how hard, "&lt;" slides from one to the next, "*" lifts the pedal.
 * No Minecraft class here: the listening tool and the checks use the same code as the game.
 */
public final class Score {
	public static final int RATE = 32_000;
	private static final Map<String, Float> DYNAMICS = Map.of("n", 0.08F, "pp", 0.18F, "p", 0.3F, "mp", 0.43F, "mf", 0.57F, "f", 0.75F, "ff", 0.95F);
	private static final int[] STEPS = {9, 11, 0, 2, 4, 5, 7};

	/** Times in samples from the start of the section. {@code gate} is how long it is held. */
	public record Note(Track track, int start, int gate, float pitch, float slide, float velocity, long seed) {
	}

	public static final class Track {
		public final String name;
		public final String instrument;
		public final String layer;
		private final Map<String, Float> values;
		private int[] curveAt = {0};
		private float[] curveValue = {1};

		private Track(String name, String instrument, String layer, Map<String, Float> values) {
			this.name = name;
			this.instrument = instrument;
			this.layer = layer;
			this.values = values;
		}

		public float value(String key, float otherwise) {
			return values.getOrDefault(key, otherwise);
		}

		/** The curve of the track at this sample of its section. */
		public float curve(int at) {
			int next = 0;
			while (next < curveAt.length && curveAt[next] <= at) {
				next++;
			}
			if (next == 0 || next == curveAt.length) {
				return curveValue[Math.max(0, next - 1)];
			}
			float part = (float) (at - curveAt[next - 1]) / (curveAt[next] - curveAt[next - 1]);
			part = part * part * (3 - 2 * part);
			return curveValue[next - 1] + (curveValue[next] - curveValue[next - 1]) * part;
		}
	}

	/** {@code bars}: the sample at which each bar starts, and the end of the last one. {@code quiet}: the bars of total silence. */
	public record Section(String name, int[] bars, boolean[] quiet, List<Track> tracks, List<Note> notes) {
		/** The bar being played at this sample, counted from 0. */
		public int bar(int at) {
			int bar = 0;
			while (bar < bars.length - 2 && bars[bar + 1] <= at) {
				bar++;
			}
			return bar;
		}

		public int length() {
			return bars[bars.length - 1];
		}
	}

	/** One line of the listening tool: bars from the first to the last, both included and counted from 1, with these layers. */
	public record Step(Section section, int first, int last, List<String> layers) {
	}

	public final String title;
	public final Map<String, Float> room;
	public final Map<String, Section> sections;
	public final List<Step> steps;

	private Score(String title, Map<String, Float> room, Map<String, Section> sections, List<Step> steps) {
		this.title = title;
		this.room = room;
		this.sections = sections;
		this.steps = steps;
	}

	public Section section(String name) {
		Section section = sections.get(name);
		if (section == null) {
			throw new IllegalArgumentException("No section " + name);
		}
		return section;
	}

	public static Score parse(String text) {
		String title = "";
		Map<String, Float> room = new HashMap<>();
		Map<String, Section> sections = new LinkedHashMap<>();
		List<Step> steps = new ArrayList<>();
		Builder builder = null;
		int number = 0;
		for (String raw : text.lines().toList()) {
			number++;
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("# ") || line.equals("#")) {
				continue;
			}
			try {
				String[] words = line.split("\\s+");
				if (builder != null && (words[0].equals("section") || words[0].equals("play"))) {
					Section done = builder.build();
					sections.put(done.name(), done);
					builder = null;
				}
				switch (words[0]) {
					case "title" -> title = line.substring(6);
					case "room" -> room.putAll(values(words, 1));
					case "section" -> builder = new Builder(words[1]);
					case "play" -> steps.add(step(sections, words));
					default -> builder.line(line, words);
				}
			} catch (RuntimeException e) {
				throw new IllegalArgumentException("Line " + number + ": " + line, e);
			}
		}
		if (builder != null) {
			Section done = builder.build();
			sections.put(done.name(), done);
		}
		return new Score(title, room, sections, steps);
	}

	private static Step step(Map<String, Section> sections, String[] words) {
		Section section = sections.get(words[1]);
		int first = 1;
		int last = section.bars().length - 1;
		int from = 2;
		if (words.length > 2 && Character.isDigit(words[2].charAt(0))) {
			String[] range = words[2].split("-");
			first = Integer.parseInt(range[0]);
			last = Integer.parseInt(range[1]);
			from = 3;
		}
		return new Step(section, first, last, List.of(Arrays.copyOfRange(words, from, words.length)));
	}

	private static Map<String, Float> values(String[] words, int from) {
		Map<String, Float> values = new HashMap<>();
		for (int i = from; i < words.length; i++) {
			int equals = words[i].indexOf('=');
			values.put(words[i].substring(0, equals), Float.parseFloat(words[i].substring(equals + 1)));
		}
		return values;
	}

	private static double number(String text) {
		int slash = text.indexOf('/');
		return slash < 0 ? Double.parseDouble(text) : Double.parseDouble(text.substring(0, slash)) / Double.parseDouble(text.substring(slash + 1));
	}

	/** 69 is the A of a tuning fork. */
	static float pitch(String text) {
		int step = STEPS[text.charAt(0) - 'A'];
		int at = 1;
		while (text.charAt(at) == '#' || text.charAt(at) == 'b') {
			step += text.charAt(at++) == '#' ? 1 : -1;
		}
		return step + 12 * (Integer.parseInt(text.substring(at)) + 1);
	}

	/** A note while it is still counted in beats. */
	private static final class Raw {
		Track track;
		double start;
		double length;
		float pitch;
		float slide;
		float velocity;
		int rank;
		boolean tied;
	}

	private static final class Builder {
		private final String name;
		private final List<Track> tracks = new ArrayList<>();
		private final List<Raw> notes = new ArrayList<>();
		private final Map<Track, String[]> curves = new HashMap<>();
		private final Map<Track, List<Double>> lifts = new HashMap<>();
		private String[] tempo = {"tempo", "60"};
		private String[] meter = {"meter", "4"};
		private String[] silence = {"silence"};
		private Track track;
		private int bars;
		private int bar;
		private double beat;
		private List<String> before = List.of();
		private float velocity;
		private List<Raw> waiting;
		private double waitingFrom;
		private boolean sliding;

		Builder(String name) {
			this.name = name;
		}

		void line(String line, String[] words) {
			switch (words[0]) {
				case "tempo" -> tempo = words;
				case "meter" -> meter = words;
				case "silence" -> silence = words;
				case "track" -> {
					String layer = "";
					List<String> kept = new ArrayList<>();
					for (int i = 3; i < words.length; i++) {
						if (words[i].startsWith("layer=")) {
							layer = words[i].substring(6);
						} else {
							kept.add(words[i]);
						}
					}
					track = new Track(words[1], words[2], layer, values(kept.toArray(String[]::new), 0));
					tracks.add(track);
					lifts.put(track, new ArrayList<>());
					rewind();
				}
				case "curve" -> curves.put(track, words);
				case "voice" -> rewind();
				default -> {
					if (!words[0].startsWith("|")) {
						throw new IllegalArgumentException("Unknown word " + words[0]);
					}
					for (String part : line.substring(1).split("\\|")) {
						if (!part.isBlank()) {
							bar(part.strip());
						}
					}
				}
			}
		}

		private void rewind() {
			slid();
			bar = 0;
			beat = 0;
			velocity = DYNAMICS.get("mp");
			before = List.of();
		}

		private double beats(int bar) {
			double beats = number(meter[1]);
			for (int i = 2; i < meter.length; i++) {
				String[] change = meter[i].split("=");
				if (bar + 1 >= Integer.parseInt(change[0])) {
					beats = number(change[1]);
				}
			}
			return beats;
		}

		private void bar(String text) {
			List<String> words = text.equals("%") ? before : List.of(text.split("\\s+"));
			before = words;
			double start = beat;
			double end = beat + beats(bar);
			for (String word : words) {
				if (word.equals(".")) {
					beat = end;
				} else if (word.equals("*")) {
					lifts.get(track).add(beat);
				} else if (word.equals("<")) {
					sliding = true;
					waiting = new ArrayList<>();
					waitingFrom = beat;
				} else if (DYNAMICS.containsKey(word)) {
					float reached = DYNAMICS.get(word);
					if (waiting != null) {
						for (Raw note : waiting) {
							note.velocity += (reached - velocity) * (float) ((note.start - waitingFrom) / Math.max(1e-6, beat - waitingFrom));
						}
						slid();
					}
					velocity = reached;
				} else {
					note(word);
				}
			}
			if (Math.abs(beat - end) > 1e-6) {
				throw new IllegalArgumentException("Bar " + (bar + 1) + " of " + track.name + " has " + (beat - start) + " beats: " + text);
			}
			beat = end;
			bar++;
			bars = Math.max(bars, bar);
		}

		private void slid() {
			sliding = false;
			waiting = null;
		}

		private void note(String word) {
			int colon = word.indexOf(':');
			String length = word.substring(colon + 1);
			float stress = 1;
			boolean tied = false;
			boolean cut = false;
			while (!Character.isDigit(length.charAt(length.length() - 1))) {
				switch (length.charAt(length.length() - 1)) {
					case '!' -> stress *= 1.3F;
					case '?' -> stress *= 0.7F;
					case '&' -> tied = true;
					case '\'' -> cut = true;
					default -> throw new IllegalArgumentException(word);
				}
				length = length.substring(0, length.length() - 1);
			}
			double beats = number(length);
			String pitches = word.substring(0, colon);
			if (!pitches.equals(".")) {
				int rank = 0;
				for (String one : pitches.split("\\+")) {
					String[] slide = one.split("~");
					float from = one.equals("x") ? 0 : pitch(slide[0]);
					Raw held = held(from);
					if (held != null) {
						held.length += beats;
						held.tied = tied;
						held.slide = slide.length > 1 ? pitch(slide[1]) : held.slide;
						continue;
					}
					Raw note = new Raw();
					note.track = track;
					note.start = beat;
					note.length = cut ? beats * 0.5 : beats;
					note.pitch = from;
					note.slide = slide.length > 1 ? pitch(slide[1]) : from;
					note.velocity = velocity * stress;
					note.rank = rank++;
					note.tied = tied;
					notes.add(note);
					if (sliding) {
						waiting.add(note);
					}
				}
			}
			beat += beats;
		}

		/** The tied note that this one goes on with. */
		private Raw held(float pitch) {
			for (int i = notes.size() - 1; i >= 0 && notes.get(i).track == track; i--) {
				Raw note = notes.get(i);
				if (note.tied && note.slide == pitch && Math.abs(note.start + note.length - beat) < 1e-6) {
					return note;
				}
			}
			return null;
		}

		Section build() {
			double[] starts = new double[bars + 1];
			for (int i = 0; i < bars; i++) {
				starts[i + 1] = starts[i] + beats(i);
			}
			Clock clock = new Clock(starts, tempo);
			int[] at = new int[bars + 1];
			for (int i = 0; i <= bars; i++) {
				at[i] = clock.sample(starts[i]);
			}
			for (Map.Entry<Track, String[]> curve : curves.entrySet()) {
				String[] words = curve.getValue();
				Track shaped = curve.getKey();
				shaped.curveAt = new int[words.length - 1];
				shaped.curveValue = new float[words.length - 1];
				for (int i = 1; i < words.length; i++) {
					String[] point = words[i].split("=");
					double where = Double.parseDouble(point[0]) - 1;
					int whole = Math.min(bars - 1, (int) where);
					shaped.curveAt[i - 1] = clock.sample(starts[whole] + (where - whole) * (starts[whole + 1] - starts[whole]));
					shaped.curveValue[i - 1] = Float.parseFloat(point[1]);
				}
			}
			List<Note> done = new ArrayList<>();
			SplittableRandom random = new SplittableRandom(name.hashCode() * 31L + bars);
			for (Raw raw : notes) {
				Track of = raw.track;
				double end = raw.start + raw.length;
				float pedal = of.value("pedal", 0);
				if (pedal > 0) {
					end = Math.max(end, (Math.floor(raw.start / pedal + 1e-6) + 1) * pedal);
				}
				List<Double> lifted = lifts.get(of);
				if (!lifted.isEmpty()) {
					double from = raw.start;
					end = Math.max(end, lifted.stream().filter(lift -> lift > from + 1e-6).findFirst().orElse(starts[bars]));
				}
				float loose = of.value("human", 0) * (float) (random.nextDouble() * 2 - 1);
				float late = raw.rank * of.value("roll", 0) + loose;
				int start = Math.max(0, clock.sample(raw.start) + (int) (late * RATE / 1000));
				// The damper falls just after the next note is struck, as a foot does.
				int stop = clock.sample(end) + (pedal > 0 || !lifted.isEmpty() ? RATE / 12 : 0);
				float velocity = Math.clamp(raw.velocity * (1 + (of.value("human", 0) > 0 ? 0.08F : 0.02F) * (float) (random.nextDouble() * 2 - 1)), 0.01F, 1);
				done.add(new Note(of, start, Math.max(RATE / 50, stop - start), raw.pitch, raw.slide, velocity, random.nextLong()));
			}
			done.sort(Comparator.comparingInt(Note::start));
			boolean[] quiet = new boolean[bars];
			for (int i = 1; i < silence.length; i++) {
				quiet[Integer.parseInt(silence[i]) - 1] = true;
			}
			return new Section(name, at, quiet, List.copyOf(tracks), done);
		}
	}

	/** From beats to samples, through every change of tempo. */
	private static final class Clock {
		private static final int GRAIN = 32;
		private final double[] seconds;

		Clock(double[] starts, String[] tempo) {
			int grains = (int) Math.ceil(starts[starts.length - 1] * GRAIN) + 1;
			seconds = new double[grains + 1];
			for (int i = 0; i < grains; i++) {
				seconds[i + 1] = seconds[i] + 60 / tempo((i + 0.5) / GRAIN, starts, tempo) / GRAIN;
			}
		}

		private static double tempo(double beat, double[] starts, String[] words) {
			double now = Double.parseDouble(words[1]);
			double since = 0;
			for (int i = 2; i < words.length; i++) {
				boolean slides = words[i].indexOf('~') > 0;
				String[] change = words[i].split("[~=]");
				double at = starts[Math.min(starts.length - 1, Integer.parseInt(change[0]) - 1)];
				double reached = Double.parseDouble(change[1]);
				if (beat < at) {
					return slides ? now + (reached - now) * (beat - since) / (at - since) : now;
				}
				now = reached;
				since = at;
			}
			return now;
		}

		int sample(double beat) {
			double at = beat * GRAIN;
			int whole = Math.min(seconds.length - 2, (int) at);
			return (int) Math.round((seconds[whole] + (at - whole) * (seconds[whole + 1] - seconds[whole])) * RATE);
		}
	}
}
