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
 * Colours shared by the whole mod live in palette.txt ("key #RRGGBB" or "key #RRGGBBAA").
 * A grid file may add or override colours with "color key #...", and set "output" and "scale".
 * Every other non-empty line after "grid" is a row of pixels. '_' is always transparent.
 * Enlarged previews, alone and tiled, go to tools/out (not versioned).
 */
public final class TextureGen {
	private static final Path SOURCES = Path.of("tools/textures");
	private static final Path ASSETS = Path.of("src/client/resources/assets/protostar");
	private static final Path PREVIEWS = Path.of("tools/out");

	public static void main(String[] args) throws IOException {
		Map<Character, Integer> shared = new HashMap<>();
		for (String line : Files.readAllLines(SOURCES.resolve("palette.txt"))) {
			if (!line.isBlank() && !line.startsWith("//")) {
				putColor(shared, line.trim(), "palette.txt");
			}
		}
		List<Path> grids;
		try (Stream<Path> files = Files.walk(SOURCES)) {
			grids = files.filter(p -> p.toString().endsWith(".grid")).sorted().toList();
		}
		for (Path grid : grids) {
			generate(grid, shared);
		}
		System.out.println(grids.size() + " texture(s) generated");
	}

	private static void generate(Path file, Map<Character, Integer> shared) throws IOException {
		String name = SOURCES.relativize(file).toString().replace('\\', '/').replace(".grid", "");
		String output = "textures/" + name + ".png";
		int scale = 1;
		Map<Character, Integer> colors = new HashMap<>(shared);
		List<String> rows = new ArrayList<>();
		boolean inGrid = false;
		for (String raw : Files.readAllLines(file)) {
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("//")) {
				continue;
			}
			if (inGrid) {
				rows.add(line);
			} else if (line.equals("grid")) {
				inGrid = true;
			} else if (line.startsWith("output ")) {
				output = line.substring(7).strip();
			} else if (line.startsWith("scale ")) {
				scale = Integer.parseInt(line.substring(6).strip());
			} else if (line.startsWith("color ")) {
				putColor(colors, line.substring(6).strip(), name);
			} else {
				throw new IllegalArgumentException(name + ": unknown line '" + line + "'");
			}
		}

		int width = rows.getFirst().length();
		BufferedImage image = new BufferedImage(width, rows.size(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < rows.size(); y++) {
			String row = rows.get(y);
			if (row.length() != width) {
				throw new IllegalArgumentException(name + ": row " + y + " has " + row.length() + " pixels, expected " + width);
			}
			for (int x = 0; x < width; x++) {
				char key = row.charAt(x);
				if (key == '_') {
					continue;
				}
				Integer color = colors.get(key);
				if (color == null) {
					throw new IllegalArgumentException(name + ": no colour for '" + key + "' at " + x + "," + y);
				}
				image.setRGB(x, y, color);
			}
		}
		write(scale == 1 ? image : enlarge(image, scale), ASSETS.resolve(output));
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
