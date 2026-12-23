package fr.vyral.protostar.client.music;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Listens to every piece in the place of an ear, at each build: how long it is, how loud, whether it clips, clicks, stops by mistake
 * or leaves its key, and how fast it is computed. Run by the task checkMusic.
 */
public final class ScoreCheck {
	/** The D major scale: every note of the mod belongs to it, whatever the mood. */
	private static final int KEY = 1 << 2 | 1 << 4 | 1 << 6 | 1 << 7 | 1 << 9 | 1 << 11 | 1 << 1;
	private static final double LOUDEST = Math.pow(10, -1 / 20.0);
	/** A click: a step between two samples this big, and this many times bigger than the ones around it. */
	private static final double JUMP = 0.2;
	private static final double SUDDEN = 9;
	/** The star is born this long after the first pylon. */
	private static final int IGNITION = 28 * Score.RATE;
	private static final int FASTER = 50;

	private ScoreCheck() {
	}

	/** What a piece sounds like, from its first sample to the last echo. */
	public record Played(float[] left, float[] right, double seconds, double cost) {
		public double faster() {
			return seconds / cost;
		}
	}

	/** Plays the "play" lines of a score one after the other, or each of its sections once. */
	public static Played play(Score score, boolean light) {
		List<Score.Step> steps = new ArrayList<>(score.steps);
		if (steps.isEmpty()) {
			score.sections.values().forEach(section -> steps.add(new Score.Step(section, 1, section.bars().length - 1, List.of())));
		}
		long total = 0;
		for (Score.Step step : steps) {
			total += step.section().bars()[step.last()] - step.section().bars()[step.first() - 1];
		}
		int room = (int) total + 14 * Score.RATE;
		room -= room % Synth.BLOCK;
		float[] left = new float[room];
		float[] right = new float[room];
		long before = busy();
		Synth synth = new Synth(score, light);
		layers(synth, steps.getFirst());
		synth.start(steps.getFirst().section().name(), steps.getFirst().first() - 1);
		int at = 0;
		long end = 0;
		for (int i = 0; i < steps.size(); i++) {
			Score.Step step = steps.get(i);
			int[] bars = step.section().bars();
			end += bars[step.last()] - bars[step.first() - 1];
			layers(synth, step);
			if (i + 1 < steps.size()) {
				Score.Step after = steps.get(i + 1);
				if (after.section() != step.section() || after.first() != step.last() + 1) {
					synth.queue(after.section().name(), after.first() - 1, bars[step.last()]);
				}
			} else {
				synth.finish();
			}
			while (at < end) {
				synth.render(left, right, at, Synth.BLOCK);
				at += Synth.BLOCK;
			}
		}
		// Until the last echo is gone.
		int quiet = 0;
		while (at < room && quiet < Score.RATE / 2) {
			synth.render(left, right, at, Synth.BLOCK);
			quiet = Math.abs(left[at]) + Math.abs(right[at]) < 2e-4 ? quiet + Synth.BLOCK : 0;
			at += Synth.BLOCK;
		}
		int fade = Score.RATE;
		for (int i = Math.max(0, at - fade); i < at; i++) {
			left[i] *= (float) (at - i) / fade;
			right[i] *= (float) (at - i) / fade;
		}
		return new Played(java.util.Arrays.copyOf(left, at), java.util.Arrays.copyOf(right, at), (double) at / Score.RATE, (busy() - before) / 1e9);
	}

	/** Nanoseconds this thread really worked: another program may be using the machine. */
	private static long busy() {
		return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	/** Whether a note starts or stops in the middle of a wave, which is heard as a click. */
	private static boolean clicks(Score.Note note) {
		Voice voice = Voice.of(note, false);
		float[] left = new float[Synth.BLOCK];
		float[] right = new float[Synth.BLOCK];
		float first = 0;
		float last = 0;
		boolean started = false;
		while (!voice.done) {
			java.util.Arrays.fill(left, 0);
			java.util.Arrays.fill(right, 0);
			voice.render(left, right, 0, Synth.BLOCK, 1);
			for (int i = 0; !started && i < 6; i++) {
				first = Math.max(first, Math.abs(left[i]));
			}
			started = true;
			last = Math.max(Math.abs(left[Synth.BLOCK - 1]), Math.abs(right[Synth.BLOCK - 1]));
		}
		return first > 0.03 || last > 0.002;
	}

	private static void layers(Synth synth, Score.Step step) {
		for (Score.Track track : step.section().tracks()) {
			if (!track.layer.isEmpty()) {
				synth.layer(track.layer, step.layers().isEmpty() || step.layers().contains(track.layer) ? 1 : 0);
			}
		}
	}

	/** Everything that is wrong with a piece, in words. Empty when it may be played. */
	public static List<String> faults(String name, Score score, Played played) {
		List<String> faults = new ArrayList<>();
		for (Score.Section section : score.sections.values()) {
			for (Score.Track track : section.tracks()) {
				if (section.notes().stream().filter(note -> note.track() == track).limit(3).anyMatch(ScoreCheck::clicks)) {
					faults.add("the notes of " + track.name + " in " + section.name() + " start or stop with a click");
				}
			}
			for (Score.Note note : section.notes()) {
				if (Voice.pitched(note.track().instrument) && ((KEY >> Math.floorMod((int) note.pitch(), 12) & 1) == 0 || (KEY >> Math.floorMod((int) note.slide(), 12) & 1) == 0)) {
					faults.add("a note of " + note.track().name + " in " + section.name() + " is out of key: " + note.pitch());
				}
			}
		}
		float peak = 0;
		double around = 1e-9;
		int silent = 0;
		int longest = 0;
		for (int i = 0; i < played.left().length; i++) {
			float a = played.left()[i];
			float b = played.right()[i];
			peak = Math.max(peak, Math.max(Math.abs(a), Math.abs(b)));
			if (i > 0) {
				double step = Math.max(Math.abs(a - played.left()[i - 1]), Math.abs(b - played.right()[i - 1]));
				if (step > JUMP && step * step > SUDDEN * SUDDEN * around && faults.size() < 8) {
					faults.add("a click of %.2f at %.2f s".formatted(step, (double) i / Score.RATE));
				}
				around += (step * step - around) * 0.01;
			}
			silent = Math.abs(a) + Math.abs(b) < 1e-4 ? silent + 1 : 0;
			longest = Math.max(longest, silent);
		}
		if (!(peak < LOUDEST)) {
			faults.add("it clips: " + peak);
		}
		if (peak < 0.1) {
			faults.add("it can hardly be heard: " + peak);
		}
		double allowed = 0.6 + score.sections.values().stream().mapToDouble(ScoreCheck::silence).max().orElse(0) + score.room.getOrDefault("rest", 0F);
		if ((double) longest / Score.RATE > allowed) {
			faults.add("a silence of %.1f s that nobody wrote".formatted((double) longest / Score.RATE));
		}
		if (name.equals("ignition")) {
			Score.Section section = score.section("ignition");
			if (java.util.Arrays.stream(section.bars()).noneMatch(bar -> bar == IGNITION)) {
				faults.add("no bar starts at 28 s");
			}
			// Total silence for the second before the birth, then the loudest moment of all.
			for (int i = IGNITION - 2 * Score.RATE; i < IGNITION; i++) {
				if (Math.abs(played.left()[i]) > 1e-4) {
					faults.add("the birth is not at 28 s: something sounds at " + (double) i / Score.RATE);
					break;
				}
			}
		}
		return faults;
	}

	/** The longest run of written silence, in seconds. */
	private static double silence(Score.Section section) {
		int longest = 0;
		int run = 0;
		for (int bar = 0; bar < section.quiet().length; bar++) {
			run = section.quiet()[bar] ? run + section.bars()[bar + 1] - section.bars()[bar] : 0;
			longest = Math.max(longest, run);
		}
		return (double) longest / Score.RATE;
	}

	/** The first argument is the folder of the scores. */
	public static void main(String[] args) throws IOException {
		boolean wrong = false;
		List<Path> files;
		try (Stream<Path> all = Files.list(Path.of(args[0]))) {
			files = all.filter(file -> file.toString().endsWith(".score")).sorted().toList();
		}
		for (Path file : files) {
			String name = file.getFileName().toString().replace(".score", "");
			Score score = Score.parse(Files.readString(file));
			Played played = play(score, false);
			// The first seconds of all are spent warming up: a slow answer is asked again.
			if (played.faster() < FASTER) {
				played = play(score, false);
			}
			List<String> faults = faults(name, score, played);
			if (played.faster() < FASTER) {
				faults.add("only %.0f times faster than time".formatted(played.faster()));
			}
			System.out.printf("%-12s %6.1f s, computed %4.0f times faster than it is heard%s%n", name, played.seconds(), played.faster(), faults.isEmpty() ? "" : "  WRONG: " + String.join("; ", faults));
			wrong |= !faults.isEmpty();
		}
		if (wrong || files.isEmpty()) {
			System.exit(1);
		}
	}
}
