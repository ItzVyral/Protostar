import fr.vyral.protostar.client.music.Score;
import fr.vyral.protostar.client.music.ScoreCheck;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Turns the scores of the mod into WAV files in tools/out, to listen to them without the game, and describes how they sound.
 * After a build: java -cp build/classes/java/client tools/MusicRender.java [-v | -t] [piece...]
 * -v says how it changes every eight seconds, -t how loud each of its tracks is by itself.
 */
public final class MusicRender {
	private static final Path SCORES = Path.of("src/client/resources/assets/protostar/music");
	private static final Path OUT = Path.of("tools/out");
	private static final int WINDOW = 4_096;
	/** The parts of a sound: rumble, bass, warmth, voice, presence, air. */
	private static final double[] EDGES = {20, 80, 250, 600, 2_000, 6_000, 16_000};

	public static void main(String[] args) throws IOException {
		boolean verbose = args.length > 0 && args[0].equals("-v");
		boolean tracks = args.length > 0 && args[0].equals("-t");
		List<String> wanted = Arrays.asList(args).subList(verbose || tracks ? 1 : 0, args.length);
		Files.createDirectories(OUT);
		try (Stream<Path> files = Files.list(SCORES)) {
			for (Path file : files.sorted().toList()) {
				String name = file.getFileName().toString().replace(".score", "");
				if (!wanted.isEmpty() && !wanted.contains(name)) {
					continue;
				}
				Score score = Score.parse(Files.readString(file));
				ScoreCheck.Played played = ScoreCheck.play(score, false);
				write(OUT.resolve(name + ".wav"), played);
				describe(name, score, played, verbose);
				if (tracks) {
					tracks(Files.readString(file));
				}
			}
		}
	}

	/** The same piece once per track, with all the others silent. */
	private static void tracks(String text) {
		String[] lines = text.split("\\R");
		String section = "";
		for (int i = 0; i < lines.length; i++) {
			if (lines[i].startsWith("section ")) {
				section = lines[i].substring(8);
			}
			if (!lines[i].startsWith("track ")) {
				continue;
			}
			StringBuilder alone = new StringBuilder();
			for (int j = 0; j < lines.length; j++) {
				alone.append(j != i && lines[j].startsWith("track ") ? lines[j].replaceAll(" gain=\\S+", "") + " gain=0" : lines[j]).append('\n');
			}
			ScoreCheck.Played played = ScoreCheck.play(Score.parse(alone.toString()), true);
			// Only while it plays: a track that rests most of the time is not a soft one.
			double power = 0;
			int heard = 0;
			for (int from = 0; from + 8_000 <= played.left().length; from += 8_000) {
				double here = 0;
				for (int j = from; j < from + 8_000; j++) {
					here += (played.left()[j] * played.left()[j] + played.right()[j] * played.right()[j]) / 16_000;
				}
				if (here > 1e-6) {
					power += here;
					heard++;
				}
			}
			System.out.printf("   %-10s %-14s %6.1f dB%n", section, lines[i].split(" ")[1], decibels(power / Math.max(1, heard)));
		}
	}

	private static void write(Path file, ScoreCheck.Played played) throws IOException {
		int frames = played.left().length;
		ByteBuffer out = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN);
		out.put("RIFF".getBytes()).putInt(36 + frames * 4).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2);
		out.putInt(Score.RATE).putInt(Score.RATE * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(frames * 4);
		for (int i = 0; i < frames; i++) {
			out.putShort((short) Math.round(played.left()[i] * 32_767)).putShort((short) Math.round(played.right()[i] * 32_767));
		}
		Files.write(file, out.array());
	}

	private static void describe(String name, Score score, ScoreCheck.Played played, boolean verbose) {
		float peak = 0;
		double power = 0;
		double alike = 0;
		double one = 1e-9;
		double two = 1e-9;
		for (int i = 0; i < played.left().length; i++) {
			float a = played.left()[i];
			float b = played.right()[i];
			peak = Math.max(peak, Math.max(Math.abs(a), Math.abs(b)));
			power += (a * a + b * b) / 2;
			alike += a * b;
			one += a * a;
			two += b * b;
		}
		System.out.printf("%s: %.1f s, peak %.1f dB, mean %.1f dB, left and right alike %.2f, balance %.1f dB, %.0f times faster than time%n", name, played.seconds(), decibels(peak * peak),
				decibels(power / played.left().length), alike / Math.sqrt(one * two), decibels(one / two), played.faster());
		ScoreCheck.faults(name, score, played).forEach(fault -> System.out.println("  WRONG: " + fault));
		if (verbose) {
			System.out.println("     s   loud |  20-80  80-250 250-600  600-2k   2k-6k     6k+ | middle");
			int step = Score.RATE * 8;
			for (int at = 0; at + step <= played.left().length; at += step) {
				slice(played, at, step);
			}
		}
	}

	/** Loudness, share of each part of the sound in decibels, and its centre of gravity. */
	private static void slice(ScoreCheck.Played played, int from, int count) {
		double[] parts = new double[EDGES.length - 1];
		double total = 1e-12;
		double weighted = 0;
		for (int at = from; at + WINDOW <= from + count; at += WINDOW) {
			double[] re = new double[WINDOW];
			double[] im = new double[WINDOW];
			for (int i = 0; i < WINDOW; i++) {
				double hann = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / WINDOW);
				re[i] = (played.left()[at + i] + played.right()[at + i]) / 2 * hann;
			}
			fourier(re, im);
			for (int i = 1; i < WINDOW / 2; i++) {
				double frequency = (double) i * Score.RATE / WINDOW;
				double energy = re[i] * re[i] + im[i] * im[i];
				for (int part = 0; part < parts.length; part++) {
					if (frequency >= EDGES[part] && frequency < EDGES[part + 1]) {
						parts[part] += energy;
					}
				}
				total += energy;
				weighted += energy * frequency;
			}
		}
		double power = 0;
		for (int i = from; i < from + count; i++) {
			power += (played.left()[i] * played.left()[i] + played.right()[i] * played.right()[i]) / 2;
		}
		StringBuilder line = new StringBuilder("  %4d %6.1f |".formatted(from / Score.RATE, decibels(power / count)));
		for (double part : parts) {
			line.append(" %7.1f".formatted(decibels(part / total)));
		}
		System.out.println(line.append(" | %5.0f Hz".formatted(weighted / total)));
	}

	private static double decibels(double power) {
		return 10 * Math.log10(power + 1e-12);
	}

	private static void fourier(double[] re, double[] im) {
		int n = re.length;
		for (int i = 1, j = 0; i < n; i++) {
			int bit = n >> 1;
			for (; (j & bit) != 0; bit >>= 1) {
				j ^= bit;
			}
			j ^= bit;
			if (i < j) {
				double swap = re[i];
				re[i] = re[j];
				re[j] = swap;
			}
		}
		for (int size = 2; size <= n; size <<= 1) {
			for (int k = 0; k < size / 2; k++) {
				double angle = -2 * Math.PI * k / size;
				double c = Math.cos(angle);
				double s = Math.sin(angle);
				for (int i = k; i < n; i += size) {
					int o = i + size / 2;
					double x = re[o] * c - im[o] * s;
					double y = re[o] * s + im[o] * c;
					re[o] = re[i] - x;
					im[o] = im[i] - y;
					re[i] += x;
					im[i] += y;
				}
			}
		}
	}
}
