package fr.vyral.protostar.client.render;

import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * The plasma of a chamber: a ring of fire around the column, made of a white thread, a body, loose flames, and
 * filaments that wind around it. Only geometry here, in blocks, around the middle of the core.
 */
public final class PlasmaShape {
	/** From the middle of the core to the middle of the ring. */
	public static final float RADIUS = 1;
	/** Half the thickness of a well fed ring. */
	private static final float TUBE = 0.29F;
	/** The ring leans a little, and the side that leans turns slowly. Seen from a window, its far side shows above the near one. */
	private static final float LEAN = 0.085F;
	private static final float TURN = Mth.TWO_PI;
	/** Mixing two colours well is slow, and a tube has hundreds of corners: they share this many shades. */
	private static final int SHADES = 32;

	/** Receives the corners four by four. Texture coordinates go from 0 to 16. */
	public interface Sink {
		void corner(float x, float y, float z, float u, float v, int color);
	}

	/**
	 * @param time   in ticks, with the fraction of the current one
	 * @param heat   between 0 and 1, as for {@link HeatColor}
	 * @param strain how close the accident is, between 0 and 1
	 * @param fine   whether to draw all the details
	 */
	public record Look(float time, float heat, float strain, boolean fine) {
		/** Nothing below 6 % of the heat, then a thread that thickens. Just before the accident, a thread again. */
		public float thickness() {
			float born = Math.clamp((heat - 0.06F) / 0.42F, 0F, 1F);
			float pinched = strain < 0.85F ? 1 : Math.max(0.16F, 1 - (strain - 0.85F) * 9);
			return (0.12F + 0.88F * born) * pinched;
		}

		/** The colour of the outer layers: cooler than the middle. Close to the limit only half as much, so that the edges stay gold around a white middle. */
		private float rim(float cooler) {
			return heat - cooler * (1 - 0.5F * Math.clamp((heat - 0.78F) / 0.14F, 0F, 1F));
		}

		public boolean visible() {
			return heat > 0.06F;
		}

		private int along() {
			return fine ? 32 : 16;
		}

		private int around() {
			return fine ? 12 : 6;
		}

		/** The middle of the ring at an angle. It dances when the magnets lose their grip. */
		private float lift(float angle) {
			float calm = 0.02F * Mth.sin(angle * 2 + time * 0.05F) + LEAN * Mth.sin(angle - time * 0.017F);
			return calm + strain * 0.1F * Mth.sin(angle * 3 - time * 0.55F) * Mth.sin(time * 0.21F);
		}

		private float radius(float angle) {
			return RADIUS + strain * 0.07F * Mth.sin(angle * 4 + time * 0.7F);
		}
	}

	private PlasmaShape() {
	}

	/** The white-hot middle, opaque. */
	public static void thread(Look look, Sink sink) {
		int color = ARGB.opaque(HeatColor.of(look.heat + 0.2F));
		tube(look, sink, 0.42F * look.thickness(), 0.2F, 0.045F, 2, ARGB.opaque(HeatColor.of(look.heat - 0.04F)), color);
	}

	/** The body of the ring, a little transparent. */
	public static void body(Look look, Sink sink) {
		int dark = ARGB.color(0.3F, HeatColor.of(look.rim(0.3F)));
		int bright = ARGB.color(0.5F, HeatColor.of(look.rim(0.1F)));
		tube(look, sink, look.thickness(), 0.12F, 0.045F, 3, dark, bright);
	}

	/** Loose flames around it, turning the other way. */
	public static void veil(Look look, Sink sink) {
		float alpha = 0.6F * Math.clamp(look.heat * 2.5F, 0F, 1F);
		int color = ARGB.color(alpha, HeatColor.of(look.rim(0.22F)));
		tube(look, sink, look.thickness() * 1.22F, 0.12F, -0.03F, -2, color, ARGB.color(alpha * 0.5F, HeatColor.of(look.rim(0.4F))));
	}

	/**
	 * A tube bent into a ring. Its surface swells here and there, and its colour with it.
	 *
	 * @param turns how many times it is wound around itself, like a rope: the texture follows. A whole number, so that the ends meet
	 */
	private static void tube(Look look, Sink sink, float thickness, float swell, float speed, int turns, int dark, int bright) {
		int along = look.along();
		int around = look.around();
		float drift = look.time * speed;
		int[] shades = new int[SHADES + 1];
		for (int shade = 0; shade <= SHADES; shade++) {
			shades[shade] = ARGB.linearLerp((float) shade / SHADES, dark, bright);
		}
		int[] colors = new int[(along + 1) * (around + 1)];
		float[] points = new float[colors.length * 3];
		for (int i = 0; i <= along; i++) {
			float angle = TURN * i / along + drift;
			float cos = Mth.cos(angle);
			float sin = Mth.sin(angle);
			float middle = look.radius(angle);
			float height = look.lift(angle);
			for (int j = 0; j <= around; j++) {
				float side = TURN * (j % around) / around + turns * (TURN * i / along + look.time * 0.03F);
				float wave = Mth.sin(3 * angle + side * 2 - look.time * 0.11F) + 0.6F * Mth.sin(5 * angle - side + look.time * 0.07F);
				float radius = TUBE * thickness * (1 + swell * wave);
				float out = middle + radius * Mth.cos(side);
				int at = i * (around + 1) + j;
				points[at * 3] = cos * out;
				points[at * 3 + 1] = height + radius * Mth.sin(side);
				points[at * 3 + 2] = sin * out;
				colors[at] = shades[Math.clamp(Math.round((0.5F + wave * 0.35F) * SHADES), 0, SHADES)];
			}
		}
		// Eight tiles along the ring and two around it, so that the texture never stretches: its columns follow the ring.
		float step = 128F / along;
		for (int i = 0; i < along; i++) {
			float v = i * step % 16;
			for (int j = 0; j < around; j++) {
				float u = j * 32F / around % 16;
				float width = 32F / around;
				int a = i * (around + 1) + j;
				corner(sink, points, a, u, v, colors[a]);
				corner(sink, points, a + 1, u + width, v, colors[a + 1]);
				corner(sink, points, a + around + 2, u + width, v + step, colors[a + around + 2]);
				corner(sink, points, a + around + 1, u, v + step, colors[a + around + 1]);
			}
		}
	}

	private static void corner(Sink sink, float[] points, int at, float u, float v, int color) {
		sink.corner(points[at * 3], points[at * 3 + 1], points[at * 3 + 2], Math.min(u, 16), Math.min(v, 16), color);
	}

	/** Two bright lines wound around the ring, as the magnetic field would draw them. */
	public static void filaments(Look look, Sink sink) {
		int color = ARGB.color(0.95F, HeatColor.of(look.heat + 0.3F));
		int count = look.fine ? 3 : 0;
		int steps = 72;
		for (int filament = 0; filament < count; filament++) {
			float phase = TURN * filament / count;
			float[] before = null;
			for (int i = 0; i <= steps; i++) {
				float angle = TURN * i / steps;
				float side = angle * 5 + phase + look.time * 0.09F;
				float radius = TUBE * look.thickness() * (1.12F + 0.1F * Mth.sin(angle * 7 + phase + look.time * 0.17F));
				float out = look.radius(angle) + radius * Mth.cos(side);
				float[] point = {Mth.cos(angle) * out, look.lift(angle) + radius * Mth.sin(side), Mth.sin(angle) * out};
				if (before != null) {
					wire(sink, before, point, 0.011F + 0.012F * look.thickness(), color);
				}
				before = point;
			}
		}
	}

	/** Lightning from the ring to the column or to the glass: one jagged path, different every few ticks. */
	public static void arc(Look look, Sink sink, int seed, float angle, boolean outwards) {
		int frame = (int) (look.time / 3);
		float reach = outwards ? 1.42F : 0.3F;
		float start = look.radius(angle) + (outwards ? 1 : -1) * TUBE * look.thickness();
		float[] before = null;
		int steps = 6;
		int color = ARGB.color(0.95F, HeatColor.of(1));
		for (int i = 0; i <= steps; i++) {
			float t = (float) i / steps;
			float shake = i == 0 || i == steps ? 0 : 0.11F;
			float out = start + (reach - start) * t;
			float turned = angle + shake * noise(seed, frame, i);
			float y = look.lift(angle) + 0.3F * t * noise(seed, frame, 40) + shake * noise(seed, frame, i + 20);
			float[] point = {Mth.cos(turned) * out, y, Mth.sin(turned) * out};
			if (before != null) {
				wire(sink, before, point, 0.014F, color);
			}
			before = point;
		}
	}

	/** Between -1 and 1, always the same for the same numbers. */
	private static float noise(int seed, int frame, int index) {
		int hash = seed * 734_287 + frame * 912_931 + index * 438_289;
		hash = (hash ^ hash >>> 13) * 1_274_126_177;
		return ((hash ^ hash >>> 16) & 0xFFFF) / 32_767.5F - 1;
	}

	/** A thin line in relief: a crossed pair of bands, visible from everywhere. */
	private static void wire(Sink sink, float[] from, float[] to, float half, int color) {
		sink.corner(from[0], from[1] - half, from[2], 0, 0, color);
		sink.corner(from[0], from[1] + half, from[2], 0, 16, color);
		sink.corner(to[0], to[1] + half, to[2], 16, 16, color);
		sink.corner(to[0], to[1] - half, to[2], 16, 0, color);
		float dx = to[0] - from[0];
		float dz = to[2] - from[2];
		float length = Math.max(0.0001F, Mth.sqrt(dx * dx + dz * dz));
		float sx = -dz / length * half;
		float sz = dx / length * half;
		sink.corner(from[0] - sx, from[1], from[2] - sz, 0, 0, color);
		sink.corner(from[0] + sx, from[1], from[2] + sz, 0, 16, color);
		sink.corner(to[0] + sx, to[1], to[2] + sz, 16, 16, color);
		sink.corner(to[0] - sx, to[1], to[2] - sz, 16, 0, color);
	}
}
