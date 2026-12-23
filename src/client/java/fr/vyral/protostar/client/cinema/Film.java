package fr.vyral.protostar.client.cinema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A cinematic, as it is written in {@code assets/protostar/cinema}. One line for each shot, then under it the paths that the
 * camera may follow, the best one first, and what is written on the screen. Nothing is in blocks of the world: places are
 * counted from what is filmed, so that everybody sees their own base.
 *
 * <pre>
 * shot 60 200 frame=star look=pylon fov=48
 *  path 17 1.2 22 | 6 2.5 24 | -8 4 23
 *  say cinema.protostar.ignition.born 20 90
 * </pre>
 */
public record Film(List<Shot> shots) {
	/** Where the places are counted from. x goes to the right and y up. z goes from what is filmed towards the player, and on behind them. */
	public enum Frame {
		STAR, PLAYER
	}

	/** What the camera looks at. For a place, {@code spot} says which one, in the frame of the shot. */
	public enum Target {
		STAR, PYLON, PLAYER, SPOT
	}

	public record Look(Target target, Vec3 spot) {
	}

	/** One line of text, from one tick of the shot to another. */
	public record Words(String key, int from, int to) {
	}

	/**
	 * @param from  the first tick, counted by what is filmed, and not by the film: the picture is always in step with it
	 * @param then  what the camera ends up looking at
	 * @param soft  whether it starts and stops gently
	 * @param dark  how many ticks it takes to come out of the dark, or 0 for a cut
	 * @param shake how much the picture trembles, at most 1
	 * @param paths each of them is a line of places that a smooth curve goes through
	 */
	public record Shot(int from, int to, Frame frame, Look look, Look then, float fov, float fovThen, boolean soft, int dark, float shake, List<List<Vec3>> paths, List<Words> words) {
		/** Between 0 and 1, how far the camera is on its way. */
		public float along(float tick) {
			float part = Math.clamp((tick - from) / (to - from), 0F, 1F);
			return soft ? Mth.smoothstep(part) : part;
		}
	}

	public int start() {
		return shots.getFirst().from;
	}

	public int end() {
		return shots.getLast().to;
	}

	/** @return the shot of this tick, or the last one */
	public int shotAt(float tick) {
		for (int index = 0; index < shots.size(); index++) {
			if (tick < shots.get(index).to) {
				return index;
			}
		}
		return shots.size() - 1;
	}

	/** A curve that goes through every place, without a corner. */
	public static Vec3 along(List<Vec3> path, float part) {
		if (path.size() == 1) {
			return path.getFirst();
		}
		float place = Math.clamp(part, 0F, 1F) * (path.size() - 1);
		int index = Math.min((int) place, path.size() - 2);
		float t = place - index;
		Vec3 b = path.get(index);
		Vec3 c = path.get(index + 1);
		// Past its ends, the curve goes on straight: it neither slows down nor turns there.
		Vec3 a = index > 0 ? path.get(index - 1) : b.scale(2).subtract(c);
		Vec3 d = index + 2 < path.size() ? path.get(index + 2) : c.scale(2).subtract(b);
		return b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t * t)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t * t * t)).scale(0.5);
	}

	// ---- Reading

	public static Film parse(List<String> lines) {
		List<Shot> shots = new ArrayList<>();
		for (int number = 0; number < lines.size(); number++) {
			String line = lines.get(number).strip();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			try {
				String[] words = line.split("\\s+");
				switch (words[0]) {
					case "shot" -> shots.add(shot(words));
					case "path" -> shots.getLast().paths.add(path(line.substring(4)));
					case "say" -> shots.getLast().words.add(new Words(words[1], Integer.parseInt(words[2]), Integer.parseInt(words[3])));
					default -> throw new IllegalArgumentException("unknown word " + words[0]);
				}
			} catch (RuntimeException wrong) {
				throw new IllegalArgumentException("line " + (number + 1) + ": " + line, wrong);
			}
		}
		check(shots);
		return new Film(List.copyOf(shots));
	}

	private static void check(List<Shot> shots) {
		if (shots.isEmpty()) {
			throw new IllegalArgumentException("a film needs a shot");
		}
		int before = shots.getFirst().from;
		for (Shot shot : shots) {
			if (shot.from != before || shot.to <= shot.from || shot.paths.isEmpty()) {
				throw new IllegalArgumentException("the shot at " + shot.from + " must start where the last one ends, last a while, and have a path");
			}
			before = shot.to;
		}
	}

	private static Shot shot(String[] words) {
		Map<String, String> with = new HashMap<>();
		for (int index = 3; index < words.length; index++) {
			String[] pair = words[index].split("=", 2);
			with.put(pair[0], pair[1]);
		}
		String[] looks = with.getOrDefault("look", "star").split(">");
		String[] fovs = with.getOrDefault("fov", "60").split(">");
		Shot shot = new Shot(Integer.parseInt(words[1]), Integer.parseInt(words[2]), Frame.valueOf(with.getOrDefault("frame", "star").toUpperCase(java.util.Locale.ROOT)), look(looks[0]), look(looks[looks.length - 1]),
				Float.parseFloat(fovs[0]), Float.parseFloat(fovs[fovs.length - 1]), !with.getOrDefault("ease", "soft").equals("even"), Integer.parseInt(with.getOrDefault("dark", "0")),
				Float.parseFloat(with.getOrDefault("shake", "0")), new ArrayList<>(), new ArrayList<>());
		with.keySet().removeAll(java.util.Set.of("look", "fov", "frame", "ease", "dark", "shake"));
		if (!with.isEmpty()) {
			throw new IllegalArgumentException("unknown " + with.keySet());
		}
		return shot;
	}

	private static Look look(String word) {
		if (word.contains(",")) {
			String[] numbers = word.split(",");
			return new Look(Target.SPOT, new Vec3(Double.parseDouble(numbers[0]), Double.parseDouble(numbers[1]), Double.parseDouble(numbers[2])));
		}
		return new Look(Target.valueOf(word.toUpperCase(java.util.Locale.ROOT)), Vec3.ZERO);
	}

	private static List<Vec3> path(String text) {
		List<Vec3> path = new ArrayList<>();
		for (String place : text.split("\\|")) {
			String[] numbers = place.strip().split("\\s+");
			path.add(new Vec3(Double.parseDouble(numbers[0]), Double.parseDouble(numbers[1]), Double.parseDouble(numbers[2])));
		}
		return List.copyOf(path);
	}
}
