package fr.vyral.protostar.client.music;

import fr.vyral.protostar.Protostar;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;
import org.jspecify.annotations.Nullable;

/**
 * What the sound engine of the game reads in the place of a file. A thread of its own computes the music one second ahead;
 * the thread of the sounds only takes what is ready. The engine keeps four of these pieces in advance: short ones, so that a change is heard within two seconds.
 */
public final class MusicStream implements AudioStream {
	/** Half a second. */
	private static final int PIECE = 125 * Synth.BLOCK;
	private static final int AHEAD = 2;
	/** What the engine keeps in advance: it starts once it has them all. */
	private static final int ENGINE_AHEAD = 4;
	/** Late this many times, the music is made simpler for good. */
	private static final int PATIENCE = 2;
	private static final AudioFormat FORMAT = new AudioFormat(Score.RATE, 16, 2, true, false);
	private final Synth synth;
	private final BlockingQueue<ByteBuffer> ready = new ArrayBlockingQueue<>(AHEAD);
	private final Queue<Consumer<Synth>> orders = new ConcurrentLinkedQueue<>();
	private final Thread player;
	private volatile boolean closed;
	private volatile boolean over;
	private int late;
	private int taken;
	/** When the engine had enough to start, or 0. */
	private volatile long heardSince;

	public MusicStream(Score score, Consumer<Synth> opening) {
		synth = new Synth(score, false);
		opening.accept(synth);
		player = Thread.ofPlatform().name("Protostar music").daemon().priority(Thread.MIN_PRIORITY).start(this::play);
	}

	/** Changes the music from the next piece on: a layer, a section. From any thread. */
	public void order(Consumer<Synth> order) {
		orders.add(order);
	}

	private void play() {
		float[] left = new float[PIECE];
		float[] right = new float[PIECE];
		int quiet = 0;
		try {
			while (!closed) {
				for (Consumer<Synth> order = orders.poll(); order != null; order = orders.poll()) {
					order.accept(synth);
				}
				synth.render(left, right, 0, PIECE);
				boolean silent = true;
				// The engine wants memory outside of Java's own.
				ByteBuffer piece = ByteBuffer.allocateDirect(PIECE * 4).order(ByteOrder.LITTLE_ENDIAN);
				for (int i = 0; i < PIECE; i++) {
					short a = (short) Math.round(left[i] * Short.MAX_VALUE);
					short b = (short) Math.round(right[i] * Short.MAX_VALUE);
					silent &= Math.abs(a) < 8 && Math.abs(b) < 8;
					piece.putShort(a).putShort(b);
				}
				ready.put(piece.flip());
				quiet = silent ? quiet + 1 : 0;
				if (synth.finished() && quiet > 1) {
					break;
				}
			}
		} catch (InterruptedException e) {
			// Closed while it was waiting for somebody to listen.
		} catch (RuntimeException e) {
			Protostar.LOGGER.error("The music stopped", e);
		}
		over = true;
	}

	@Override
	public AudioFormat getFormat() {
		return FORMAT;
	}

	/** Never waits for long: a moment of silence is better than a sound engine that stops. Null once the last echo is gone. */
	@Override
	public @Nullable ByteBuffer read(int expectedSize) {
		try {
			return next();
		} finally {
			if (++taken == ENGINE_AHEAD) {
				heardSince = System.nanoTime();
			}
		}
	}

	public boolean isHeard() {
		return heardSince != 0;
	}

	/** In seconds, since the first sound came out. */
	public float heardFor() {
		return isHeard() ? (System.nanoTime() - heardSince) / 1.0E9F : 0;
	}

	private @Nullable ByteBuffer next() {
		ByteBuffer piece = ready.poll();
		if (piece == null && !over) {
			try {
				piece = ready.poll(200, TimeUnit.MILLISECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			if (piece == null) {
				if (++late == PATIENCE) {
					order(Synth::lighten);
				}
				return ByteBuffer.allocateDirect(Synth.BLOCK * 4 * 8);
			}
		}
		return piece == null ? ready.poll() : piece;
	}

	@Override
	public void close() {
		closed = true;
		player.interrupt();
	}
}
