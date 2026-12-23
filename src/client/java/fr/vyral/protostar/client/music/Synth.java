package fr.vyral.protostar.client.music;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Plays a {@link Score}: every sound is computed here, there is no recording. One block after another, in the order of time.
 * A section starts again when it ends, unless another one is queued, and it can be left at any bar. Not for several threads.
 */
public final class Synth {
	static final int BLOCK = 128;
	/** No peak goes over this, with room to spare for the conversion. */
	private static final float CEILING = 0.8F;
	/** How fast a layer comes and goes: most of the way in 0.9 s. */
	private static final float LAYER_PACE = (float) BLOCK / (0.45F * Score.RATE);

	private static final class Channel {
		final Score.Track track;
		final List<Voice> voices = new ArrayList<>();
		final Body[] bodies;
		final float left;
		final float right;
		final float send;
		/** Blocks since its last voice ended: its filters still ring a little. */
		int quiet = 1_000;

		Channel(Score.Track track) {
			this.track = track;
			float gain = track.value("gain", 1);
			float pan = track.value("pan", 0);
			left = gain * (float) Math.min(1, Math.cos((pan + 1) * Math.PI / 4) * Math.sqrt(2));
			right = gain * (float) Math.min(1, Math.sin((pan + 1) * Math.PI / 4) * Math.sqrt(2));
			send = track.value("send", 0.3F);
			bodies = new Body[] {Body.of(track.instrument), Body.of(track.instrument)};
		}
	}

	private static final class Layer {
		float now;
		float target;
	}

	private final Score score;
	private @Nullable Room room;
	private final float roomGain;
	private final float gain;
	private boolean light;
	private final Map<Score.Track, Channel> channels = new HashMap<>();
	private final Map<String, Layer> layers = new HashMap<>();
	private final float[] trackLeft = new float[BLOCK];
	private final float[] trackRight = new float[BLOCK];
	private final float[] sendLeft = new float[BLOCK];
	private final float[] sendRight = new float[BLOCK];
	private final float[] mixLeft = new float[BLOCK];
	private final float[] mixRight = new float[BLOCK];
	private final float[] heldLeft = new float[BLOCK];
	private final float[] heldRight = new float[BLOCK];
	private final float[] low = new float[2];
	private float squeeze = 1;
	private float open = 1;
	private Score.@Nullable Section section;
	private Score.@Nullable Section queued;
	private int queuedBar;
	/** What comes after the section that waits. */
	private @Nullable String then;
	private int leaveAt;
	private int position;
	private int next;
	private boolean ends;

	/** {@code light}: half the voices and no hall, for a machine that cannot keep up. */
	public Synth(Score score, boolean light) {
		this.score = score;
		this.light = light;
		gain = score.room.getOrDefault("gain", 1F);
		roomGain = score.room.getOrDefault("level", 1F);
		room = light ? null : new Room(score.room.getOrDefault("decay", 4F), score.room.getOrDefault("size", 1F), score.room.getOrDefault("damp", 0.35F), score.room.getOrDefault("wait", 25F));
	}

	/** The same decision, taken while it plays. */
	public void lighten() {
		light = true;
		room = null;
	}

	/** Starts a section at once, at one of its bars counted from 0. What still rings goes on ringing. */
	public void start(String name, int bar) {
		enter(score.section(name), bar);
	}

	/** Starts a section somewhere in the middle, for somebody who arrives late. */
	public void startAt(String name, int sample) {
		section = score.section(name);
		position = Math.clamp(sample, 0, section.length() - 1);
		next = 0;
		while (next < section.notes().size() && section.notes().get(next).start() < position) {
			next++;
		}
	}

	private void enter(Score.Section entered, int bar) {
		section = entered;
		queued = null;
		position = entered.bars()[bar];
		next = 0;
		// A note played a hair before its bar still belongs to it.
		while (next < entered.notes().size() && entered.notes().get(next).start() < position - Score.RATE / 25) {
			next++;
		}
		if (then != null) {
			String following = then;
			then = null;
			queue(following, 0, entered.length());
		}
	}

	/** Once the section that waits is over, this one. */
	public void queueAfter(String name) {
		then = name;
	}

	/** Goes to another section at the next bar, or once this one is over. */
	public void queue(String name, boolean atNextBar) {
		if (section == null) {
			start(name, 0);
		} else {
			int[] bars = section.bars();
			int bar = section.bar(position);
			queue(name, 0, atNextBar ? bars[bar] >= position ? bars[bar] : bars[bar + 1] : section.length());
		}
	}

	/** The same, at a chosen moment of the current section, towards a chosen bar. */
	void queue(String name, int bar, int at) {
		then = null;
		queued = score.section(name);
		queuedBar = bar;
		leaveAt = at;
	}

	/** Lets the current section be the last one: what rings dies away. */
	public void finish() {
		ends = true;
	}

	public boolean finished() {
		return section == null;
	}

	public void layer(String name, float level) {
		Layer layer = layers.computeIfAbsent(name, key -> new Layer());
		layer.target = level;
		if (section == null) {
			layer.now = level;
		}
	}

	/** Lets go of every note, so that a silence is one. */
	public void hush() {
		channels.values().forEach(channel -> channel.voices.forEach(Voice::release));
	}

	/** Where the current section is, in samples. */
	public int position() {
		return position;
	}

	/** The next {@code count} samples, a multiple of {@link #BLOCK}, between -1 and 1. */
	public void render(float[] left, float[] right, int offset, int count) {
		for (int done = 0; done < count; done += BLOCK) {
			block(left, right, offset + done);
		}
	}

	private void block(float[] left, float[] right, int offset) {
		for (Layer layer : layers.values()) {
			layer.now += (layer.target - layer.now) * LAYER_PACE;
			if (Math.abs(layer.target - layer.now) < 1e-4F) {
				layer.now = layer.target;
			}
		}
		if (section != null) {
			schedule(BLOCK, 0);
			position += BLOCK;
			int end = queued != null ? leaveAt : section.length();
			if (position >= end) {
				int over = position - end;
				if (queued != null) {
					boolean early = leaveAt < section.length();
					if (early) {
						hush();
					}
					enter(queued, queuedBar);
				} else if (ends) {
					section = null;
				} else {
					enter(section, 0);
				}
				if (section != null) {
					schedule(over, BLOCK - over);
					position += over;
				}
			}
		}
		java.util.Arrays.fill(mixLeft, 0);
		java.util.Arrays.fill(mixRight, 0);
		java.util.Arrays.fill(sendLeft, 0);
		java.util.Arrays.fill(sendRight, 0);
		for (Channel channel : channels.values()) {
			mix(channel);
		}
		if (room != null) {
			for (int i = 0; i < BLOCK; i++) {
				sendLeft[i] *= roomGain;
				sendRight[i] *= roomGain;
			}
			room.render(sendLeft, sendRight, mixLeft, mixRight);
		}
		hold();
		master(left, right, offset);
	}

	/** In a bar of silence everything fades in a third of a second, the echo too, and nothing of it comes back. */
	private void hold() {
		boolean quiet = section != null && section.quiet()[section.bar(position)];
		if (!quiet && open == 1) {
			return;
		}
		float reached = quiet ? Math.max(0, open - (float) BLOCK / (0.35F * Score.RATE)) : 1;
		if (quiet && open > 0 && reached == 0) {
			channels.values().forEach(channel -> channel.voices.removeIf(voice -> voice.age > 0));
			if (room != null) {
				room.empty();
			}
		}
		// The way back is at once: what was cut is gone, and the first note starts by itself.
		float now = quiet ? open : 1;
		float step = quiet ? (reached - open) / BLOCK : 0;
		for (int i = 0; i < BLOCK; i++) {
			mixLeft[i] *= now * now;
			mixRight[i] *= now * now;
			now += step;
		}
		open = reached;
	}

	/** Wakes up the notes of the next {@code count} samples of the section, which are heard from {@code offset} on in this block. */
	private void schedule(int count, int offset) {
		List<Score.Note> notes = section.notes();
		int end = position + count;
		if (queued != null) {
			end = Math.min(end, leaveAt);
		}
		while (next < notes.size() && notes.get(next).start() < end) {
			Score.Note note = notes.get(next++);
			Layer layer = layers.get(note.track().layer);
			if (!note.track().layer.isEmpty() && (layer == null || layer.target == 0 && layer.now < 0.02F)) {
				continue;
			}
			Voice voice = Voice.of(note, light);
			voice.age = -Math.max(0, note.start() - position + offset);
			channels.computeIfAbsent(note.track(), Channel::new).voices.add(voice);
		}
	}

	private void mix(Channel channel) {
		List<Voice> voices = channel.voices;
		if (voices.isEmpty() && ++channel.quiet > 60) {
			return;
		}
		java.util.Arrays.fill(trackLeft, 0);
		java.util.Arrays.fill(trackRight, 0);
		float curve = channel.track.curve(position);
		for (int i = voices.size() - 1; i >= 0; i--) {
			Voice voice = voices.get(i);
			int from = -voice.age;
			if (from > 0) {
				voice.age = 0;
			}
			voice.render(trackLeft, trackRight, Math.max(0, from), BLOCK, curve);
			if (voice.done) {
				voices.remove(i);
			}
		}
		if (!voices.isEmpty()) {
			channel.quiet = 0;
		}
		channel.bodies[0].render(trackLeft, curve);
		channel.bodies[1].render(trackRight, curve);
		Layer layer = layers.get(channel.track.layer);
		float level = channel.track.layer.isEmpty() ? 1 : layer == null ? 0 : layer.now;
		float l = channel.left * level;
		float r = channel.right * level;
		float send = channel.send;
		for (int i = 0; i < BLOCK; i++) {
			float a = trackLeft[i] * l;
			float b = trackRight[i] * r;
			mixLeft[i] += a;
			mixRight[i] += b;
			sendLeft[i] += a * send;
			sendRight[i] += b * send;
		}
	}

	/** Removes what no speaker can play, and leans on the peaks a block before they come out, so that nothing ever clips. */
	private void master(float[] left, float[] right, int offset) {
		float peak = 1e-9F;
		for (int i = 0; i < BLOCK; i++) {
			low[0] += (mixLeft[i] - low[0]) * 0.0045F;
			low[1] += (mixRight[i] - low[1]) * 0.0045F;
			mixLeft[i] = (mixLeft[i] - low[0]) * gain;
			mixRight[i] = (mixRight[i] - low[1]) * gain;
			peak = Math.max(peak, Math.max(Math.abs(mixLeft[i]), Math.abs(mixRight[i])));
		}
		float allowed = Math.min(1, CEILING / peak);
		float reached = allowed < squeeze ? allowed : Math.min(allowed, squeeze + (1 - squeeze) * 0.012F);
		// The block that comes out now was measured one block ago: it must not pass its own limit either.
		float step = (reached - squeeze) / BLOCK;
		float now = squeeze;
		for (int i = 0; i < BLOCK; i++) {
			left[offset + i] = Math.clamp(heldLeft[i] * now, -CEILING, CEILING);
			right[offset + i] = Math.clamp(heldRight[i] * now, -CEILING, CEILING);
			now += step;
		}
		squeeze = reached;
		System.arraycopy(mixLeft, 0, heldLeft, 0, BLOCK);
		System.arraycopy(mixRight, 0, heldRight, 0, BLOCK);
	}

	/** What the wood of an instrument, or a throat, does to everything that goes through it. */
	private interface Body {
		void render(float[] sound, float curve);

		static Body of(String instrument) {
			return switch (instrument) {
				case "strings", "spiccato", "bass" -> new Wood(new Peak(290, 1.6, 0.9), new Peak(1_050, 1.5, 1.1), new Peak(2_900, -2.5, 0.7), new Peak(7_500, -5, 0.6));
				case "horn" -> new Wood(new Peak(430, 3.5, 0.9), new Peak(1_300, -2, 0.9), new Peak(4_500, -5, 0.6));
				case "choir" -> new Throat();
				default -> (sound, curve) -> {
				};
			};
		}
	}

	private static final class Wood implements Body {
		private final Peak[] peaks;

		Wood(Peak... peaks) {
			this.peaks = peaks;
		}

		@Override
		public void render(float[] sound, float curve) {
			for (Peak peak : peaks) {
				peak.render(sound);
			}
		}
	}

	/** A bump or a dip around one frequency. */
	private static final class Peak {
		private final float b0;
		private final float b1;
		private final float b2;
		private final float a2;
		private float x1;
		private float x2;
		private float y1;
		private float y2;

		Peak(double frequency, double decibels, double narrow) {
			double a = Math.pow(10, decibels / 40);
			double w = 2 * Math.PI * frequency / Score.RATE;
			double alpha = Math.sin(w) / (2 * narrow);
			double a0 = 1 + alpha / a;
			b0 = (float) ((1 + alpha * a) / a0);
			b1 = (float) (-2 * Math.cos(w) / a0);
			b2 = (float) ((1 - alpha * a) / a0);
			a2 = (float) ((1 - alpha / a) / a0);
		}

		void render(float[] sound) {
			for (int i = 0; i < BLOCK; i++) {
				float x = sound[i];
				float y = b0 * x + b1 * x1 + b2 * x2 - b1 * y1 - a2 * y2;
				x2 = x1;
				x1 = x;
				y2 = y1;
				y1 = y;
				sound[i] = y;
			}
		}
	}

	/** Four resonances: closed lips when the choir is soft, an open "ah" when it is loud. */
	private static final class Throat implements Body {
		private static final float[] CLOSED = {340, 760, 2_300, 3_200};
		private static final float[] OPEN = {640, 1_080, 2_550, 3_400};
		private static final float[] NARROW = {0.22F, 0.17F, 0.09F, 0.08F};
		private final float[] low = new float[4];
		private final float[] band = new float[4];
		private float warm;

		@Override
		public void render(float[] sound, float curve) {
			float open = Math.clamp(curve * 1.15F - 0.2F, 0, 1);
			float[] g = new float[4];
			float[] a = new float[4];
			for (int f = 0; f < 4; f++) {
				g[f] = (float) Math.tan(Math.PI * (CLOSED[f] + (OPEN[f] - CLOSED[f]) * open) / Score.RATE);
				a[f] = 1 / (1 + g[f] * (g[f] + NARROW[f]));
			}
			float second = 0.55F + 0.25F * open;
			float third = 0.1F + 0.16F * open;
			for (int i = 0; i < BLOCK; i++) {
				float in = sound[i];
				warm += (in - warm) * 0.075F;
				float out = warm * 0.55F;
				for (int f = 0; f < 4; f++) {
					float v3 = in - low[f];
					float v1 = a[f] * (band[f] + g[f] * v3);
					float v2 = low[f] + g[f] * v1;
					band[f] = 2 * v1 - band[f];
					low[f] = 2 * v2 - low[f];
					out += v1 * NARROW[f] * (f == 0 ? 1.7F : f == 1 ? second * 1.7F : third);
				}
				sound[i] = out * 0.65F;
			}
		}
	}
}
