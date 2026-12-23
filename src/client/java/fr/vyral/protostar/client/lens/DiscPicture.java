package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.jspecify.annotations.Nullable;

/**
 * The streaks of the disc of a black hole, unrolled: one column for each square of a turn, one row for each ring. They are
 * drawn once and for all, because a graphics card reads much faster than it counts.
 */
final class DiscPicture {
	/** The same numbers as in hole.glsl. The second half is the pattern that takes over from the first. */
	private static final int CELLS = 256;
	private static final int ROWS = 36;
	private static final int[] SPOTS = {13, 40, 128};
	private static final double[] HIGH = {0.33, 0.8, 1};
	private static final double[] STRENGTH = {0.5, 0.3, 0.2};

	private static @Nullable GpuTextureView view;

	private DiscPicture() {
	}

	static GpuTextureView view() {
		if (view == null) {
			GpuTexture texture = RenderSystem.getDevice().createTexture(() -> "Protostar disc", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, CELLS, 2 * ROWS, 1, 1);
			try (NativeImage image = new NativeImage(CELLS, 2 * ROWS, false)) {
				for (int row = 0; row < 2 * ROWS; row++) {
					for (int cell = 0; cell < CELLS; cell++) {
						int grain = (int) Math.round(255 * grain(cell, row % ROWS, row / ROWS * 13));
						image.setPixel(cell, row, 0xFF000000 | grain << 16 | grain << 8 | grain);
					}
				}
				image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture);
			}
			view = RenderSystem.getDevice().createTextureView(texture);
		}
		return view;
	}

	private static double grain(int cell, int row, int seed) {
		double sum = 0;
		for (int octave = 0; octave < SPOTS.length; octave++) {
			sum += STRENGTH[octave] * soft((cell + 0.5) / CELLS * SPOTS[octave], row * HIGH[octave], SPOTS[octave], seed + 40 * octave);
		}
		return Math.clamp(sum, 0, 1);
	}

	/** Every turn has the same number of spots, so nothing breaks where it closes. */
	private static double soft(double along, double high, int spots, int seed) {
		int x = (int) Math.floor(along);
		int y = (int) Math.floor(high);
		double inX = ease(along - x);
		double inY = ease(high - y);
		double lower = random(x % spots, y, seed) * (1 - inX) + random((x + 1) % spots, y, seed) * inX;
		double upper = random(x % spots, y + 1, seed) * (1 - inX) + random((x + 1) % spots, y + 1, seed) * inX;
		return lower * (1 - inY) + upper * inY;
	}

	private static double ease(double t) {
		return t * t * (3 - 2 * t);
	}

	private static double random(int x, int y, int seed) {
		int hash = x * 734_287 ^ y * 912_271 ^ (seed + 7) * 438_289;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		hash = (hash ^ hash >>> 15) * 912_271;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 65_535.0;
	}
}
