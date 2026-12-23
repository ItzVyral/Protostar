package fr.vyral.protostar.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.gate.Panorama;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;

/**
 * One moment: when, where, one true number, who was there, and what the land looked like.
 *
 * @param day     counted from 1
 * @param number  what it means depends on the moment: blocks above the ground for a flight
 * @param picture see {@link #pack}. Empty when there was no time to draw it
 */
public record Memory(long day, String dimension, BlockPos place, int number, List<Figure> figures, byte[] picture, int sky, int fog, int star) {
	/** No picture is bigger than this in the saves. */
	static final int MOST_BYTES = 3_072;
	private static final int PIXELS = Panorama.WIDTH * Panorama.HEIGHT;
	private static final Codec<byte[]> BYTES = Codec.BYTE_BUFFER.xmap(buffer -> {
		byte[] bytes = new byte[buffer.remaining()];
		buffer.duplicate().get(bytes);
		return bytes;
	}, ByteBuffer::wrap);

	/** Somebody who was there. The place is counted from the one who remembers. */
	public record Figure(UUID id, String name, float x, float y, float z, float turn, String pose) {
		static final Codec<Figure> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				UUIDUtil.CODEC.fieldOf("id").forGetter(Figure::id),
				Codec.STRING.fieldOf("name").forGetter(Figure::name),
				Codec.FLOAT.fieldOf("x").forGetter(Figure::x),
				Codec.FLOAT.fieldOf("y").forGetter(Figure::y),
				Codec.FLOAT.fieldOf("z").forGetter(Figure::z),
				Codec.FLOAT.fieldOf("turn").forGetter(Figure::turn),
				Codec.STRING.fieldOf("pose").forGetter(Figure::pose)
		).apply(fields, Figure::new));
	}

	static final Codec<Memory> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.LONG.fieldOf("day").forGetter(Memory::day),
			Codec.STRING.fieldOf("dimension").forGetter(Memory::dimension),
			BlockPos.CODEC.fieldOf("place").forGetter(Memory::place),
			Codec.INT.optionalFieldOf("number", 0).forGetter(Memory::number),
			Figure.CODEC.listOf().optionalFieldOf("figures", List.of()).forGetter(Memory::figures),
			BYTES.optionalFieldOf("picture", new byte[0]).forGetter(Memory::picture),
			Codec.INT.optionalFieldOf("sky", 0).forGetter(Memory::sky),
			Codec.INT.optionalFieldOf("fog", 0).forGetter(Memory::fog),
			Codec.INT.optionalFieldOf("star", 0).forGetter(Memory::star)
	).apply(fields, Memory::new));

	Memory withNumber(int counted) {
		return new Memory(day, dimension, place, counted, figures, picture, sky, fog, star);
	}

	Memory withPicture(Panorama drawn) {
		return new Memory(day, dimension, place, number, figures, pack(drawn.picture()), drawn.sky(), drawn.fog(), drawn.star());
	}

	/** The colours of the picture, {@link Panorama#WIDTH} by {@link Panorama#HEIGHT}, or nothing when there is none. */
	public byte[] unpacked() {
		return unpack(picture);
	}

	/** Compressed. A land with too many details for its place loses some of them, a little more each time, until it fits. */
	static byte[] pack(byte[] picture) {
		byte[] kept = picture.clone();
		byte[] packed = deflate(kept);
		for (int step = 2; packed.length > MOST_BYTES && step <= 16; step *= 2) {
			for (int pixel = 0; pixel < kept.length; pixel++) {
				int column = pixel % Panorama.WIDTH;
				int row = pixel / Panorama.WIDTH;
				kept[pixel] = picture[(row - row % (step / 2)) * Panorama.WIDTH + column - column % step];
			}
			packed = deflate(kept);
		}
		return packed;
	}

	static byte[] unpack(byte[] packed) {
		if (packed.length == 0) {
			return packed;
		}
		byte[] picture = new byte[PIXELS];
		try (Inflater inflater = new Inflater()) {
			inflater.setInput(packed);
			return inflater.inflate(picture) == PIXELS ? picture : new byte[0];
		} catch (DataFormatException e) {
			return new byte[0];
		}
	}

	private static byte[] deflate(byte[] bytes) {
		try (Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION)) {
			deflater.setInput(bytes);
			deflater.finish();
			byte[] room = new byte[bytes.length + 64];
			return Arrays.copyOf(room, deflater.deflate(room));
		}
	}
}
