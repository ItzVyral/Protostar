import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/**
 * Turns the hand-drawn pixel grids of tools/textures into PNG files.
 * Usage, from the project root: java tools/TextureGen.java
 *
 * Colours shared by the whole mod live in palette.txt ("key #RRGGBB" or "key #RRGGBBAA"). '_' is always transparent.
 * A grid file is a list of directives, then "grid" and the rows of pixels:
 *   color K #...           adds or replaces a colour
 *   output path            writes somewhere else than textures/(same path).png
 *   scale N                enlarges the final image
 *   like other/file        takes the pixels of another grid, to draw it with other colours
 *   scroll FRAMES TIME     animates by rolling the rows upwards, a full turn in FRAMES frames of TIME ticks
 *   frames COUNT TIME      the rows hold COUNT frames, one above the other
 *   nineslice BORDER       interface sprite whose borders keep their size when it is stretched
 * The only picture without a grid is the sheet of numbers behind the folds of the smoke: nobody ever sees it as it is.
 * Enlarged previews, alone and tiled, go to tools/out (not versioned).
 */
public final class TextureGen {
	private static final Path SOURCES = Path.of("tools/textures");
	private static final Path ASSETS = Path.of("src/client/resources/assets/protostar");
	private static final Path PREVIEWS = Path.of("tools/out");

	private static final class Grid {
		final Map<Character, Integer> colors;
		List<String> rows = new ArrayList<>();
		String output;
		int scale = 1;
		int scrollFrames;
		int frames = 1;
		int frameTime;
		int border;

		Grid(Map<Character, Integer> shared, String name) {
			colors = new HashMap<>(shared);
			output = "textures/" + name + ".png";
		}
	}

	public static void main(String[] args) throws IOException {
		Map<Character, Integer> shared = new HashMap<>();
		for (String line : Files.readAllLines(SOURCES.resolve("palette.txt"))) {
			if (!line.isBlank() && !line.startsWith("//")) {
				putColor(shared, line.trim(), "palette.txt");
			}
		}
		List<Path> files;
		try (Stream<Path> walk = Files.walk(SOURCES)) {
			files = walk.filter(p -> p.toString().endsWith(".grid")).sorted().toList();
		}
		for (Path file : files) {
			String name = SOURCES.relativize(file).toString().replace('\\', '/').replace(".grid", "");
			generate(name, read(name, shared));
		}
		smoke();
		System.out.println(files.size() + " texture(s) generated");
	}

	/** For puff.glsl. Each point holds its own number, and that of the floor above, which is the same sheet moved by 37 and 17 points. */
	private static void smoke() throws IOException {
		int side = 128;
		int[] numbers = new java.util.Random(20_261_223).ints(side * side, 0, 256).toArray();
		BufferedImage sheet = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < side; x++) {
			for (int y = 0; y < side; y++) {
				sheet.setRGB(x, y, 0xFF000000 | numbers[x + y * side] << 16 | numbers[(x + 37) % side + (y + 17) % side * side] << 8);
			}
		}
		write(sheet, ASSETS.resolve("textures/effect/puff_noise.png"));
	}

	private static Grid read(String name, Map<Character, Integer> shared) throws IOException {
		Grid grid = new Grid(shared, name);
		boolean inGrid = false;
		for (String raw : Files.readAllLines(SOURCES.resolve(name + ".grid"))) {
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("//")) {
				continue;
			}
			if (inGrid) {
				grid.rows.add(line);
				continue;
			}
			String[] words = line.split("\\s+");
			switch (words[0]) {
				case "grid" -> inGrid = true;
				case "output" -> grid.output = words[1];
				case "scale" -> grid.scale = Integer.parseInt(words[1]);
				case "color" -> putColor(grid.colors, line.substring(6).strip(), name);
				case "like" -> grid.rows = read(words[1], shared).rows;
				case "scroll" -> {
					grid.scrollFrames = Integer.parseInt(words[1]);
					grid.frameTime = Integer.parseInt(words[2]);
				}
				case "frames" -> {
					grid.frames = Integer.parseInt(words[1]);
					grid.frameTime = Integer.parseInt(words[2]);
				}
				case "nineslice" -> grid.border = Integer.parseInt(words[1]);
				default -> throw new IllegalArgumentException(name + ": unknown line '" + line + "'");
			}
		}
		if (grid.rows.isEmpty()) {
			throw new IllegalArgumentException(name + ": no pixels");
		}
		return grid;
	}

	private static void generate(String name, Grid grid) throws IOException {
		int width = grid.rows.getFirst().length();
		int height = grid.rows.size();
		if (height % grid.frames != 0) {
			throw new IllegalArgumentException(name + ": " + height + " rows cannot hold " + grid.frames + " frames");
		}
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++) {
			String row = grid.rows.get(y);
			if (row.length() != width) {
				throw new IllegalArgumentException(name + ": row " + y + " has " + row.length() + " pixels, expected " + width);
			}
			for (int x = 0; x < width; x++) {
				char key = row.charAt(x);
				if (key == '_') {
					continue;
				}
				Integer color = grid.colors.get(key);
				if (color == null) {
					throw new IllegalArgumentException(name + ": no colour for '" + key + "' at " + x + "," + y);
				}
				image.setRGB(x, y, color);
			}
		}
		BufferedImage result = image;
		if (grid.scrollFrames > 0) {
			result = new BufferedImage(width, height * grid.scrollFrames, BufferedImage.TYPE_INT_ARGB);
			for (int frame = 0; frame < grid.scrollFrames; frame++) {
				int shift = frame * height / grid.scrollFrames;
				for (int y = 0; y < height; y++) {
					for (int x = 0; x < width; x++) {
						result.setRGB(x, frame * height + y, image.getRGB(x, (y + shift) % height));
					}
				}
			}
		}
		Path output = ASSETS.resolve(grid.output);
		write(grid.scale == 1 ? result : enlarge(result, grid.scale), output);
		Path metadata = output.resolveSibling(output.getFileName() + ".mcmeta");
		if (grid.frameTime > 0) {
			Files.writeString(metadata, "{\n\t\"animation\": {\n\t\t\"frametime\": " + grid.frameTime + "\n\t}\n}\n");
		} else if (grid.border > 0) {
			Files.writeString(metadata, "{\n\t\"gui\": {\n\t\t\"scaling\": {\n\t\t\t\"type\": \"nine_slice\",\n\t\t\t\"width\": " + width + ",\n\t\t\t\"height\": " + height
					+ ",\n\t\t\t\"border\": " + grid.border + "\n\t\t}\n\t}\n}\n");
		} else {
			Files.deleteIfExists(metadata);
		}
		write(preview(image), PREVIEWS.resolve(name.replace('/', '_') + ".png"));
	}

	private static void putColor(Map<Character, Integer> colors, String definition, String source) {
		String[] parts = definition.split("\\s+");
		if (parts.length < 2 || parts[0].length() != 1 || !parts[1].matches("#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?")) {
			throw new IllegalArgumentException(source + ": bad colour '" + definition + "'");
		}
		String hex = parts[1].substring(1);
		int rgb = Integer.parseInt(hex.substring(0, 6), 16);
		int alpha = hex.length() == 8 ? Integer.parseInt(hex.substring(6), 16) : 255;
		colors.put(parts[0].charAt(0), alpha << 24 | rgb);
	}

	private static BufferedImage enlarge(BufferedImage image, int scale) {
		BufferedImage result = new BufferedImage(image.getWidth() * scale, image.getHeight() * scale, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = result.createGraphics();
		graphics.drawImage(image, 0, 0, result.getWidth(), result.getHeight(), null);
		graphics.dispose();
		return result;
	}

	/** The texture enlarged, next to a 3x3 tiling that reveals seams. */
	private static BufferedImage preview(BufferedImage image) {
		int big = Math.max(1, 384 / image.getWidth());
		int small = Math.max(1, big / 3);
		int w = image.getWidth();
		int h = image.getHeight();
		BufferedImage result = new BufferedImage(w * big + 24 + w * small * 3, Math.max(h * big, h * small * 3), BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = result.createGraphics();
		graphics.setColor(new Color(0x7A8B6F));
		graphics.fillRect(0, 0, result.getWidth(), result.getHeight());
		graphics.drawImage(image, 0, 0, w * big, h * big, null);
		for (int i = 0; i < 9; i++) {
			graphics.drawImage(image, w * big + 24 + i % 3 * w * small, i / 3 * h * small, w * small, h * small, null);
		}
		graphics.dispose();
		return result;
	}

	private static void write(BufferedImage image, Path path) throws IOException {
		Files.createDirectories(path.getParent());
		File file = path.toFile();
		if (!ImageIO.write(image, "png", file)) {
			throw new IOException("No PNG writer for " + file);
		}
	}
}
