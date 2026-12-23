package fr.vyral.protostar.hole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The ways into Aphélie: the white holes that hang over its Wound, one for each black hole, in a slot of its own, and the scars that
 * the black holes left where they went out.
 */
public final class Aphelia extends SavedData {
	/** The plain under the white holes, in blocks around the middle: nothing is built there. */
	public static final int RADIUS = 100;
	private static final int NEAR_SLOTS = 6;
	private static final double NEAR_RING = 58;
	private static final int FAR_SLOTS = 12;
	/** Above the ground of the middle. */
	private static final int HEIGHT = 40;
	private static final int VERSION = 1;

	/**
	 * A white hole.
	 *
	 * @param opened when, in the time of the game
	 * @param alone  since when its black hole has gone, or -1
	 * @param origin where its black hole was, to tell when it has gone, and to show the way home
	 * @param cursor how far the mountains that it builds have come, see {@link Ramparts}
	 */
	public record Mouth(UUID hole, int slot, int seed, long opened, long alone, int cursor, Optional<GlobalPos> origin) {
		static final Codec<Mouth> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				UUIDUtil.CODEC.fieldOf("hole").forGetter(Mouth::hole),
				Codec.INT.fieldOf("slot").forGetter(Mouth::slot),
				Codec.INT.fieldOf("seed").forGetter(Mouth::seed),
				Codec.LONG.fieldOf("opened").forGetter(Mouth::opened),
				Codec.LONG.optionalFieldOf("alone", -1L).forGetter(Mouth::alone),
				Codec.INT.optionalFieldOf("cursor", 0).forGetter(Mouth::cursor),
				GlobalPos.CODEC.optionalFieldOf("origin").forGetter(Mouth::origin)).apply(fields, Mouth::new));

		Mouth left(long now) {
			return new Mouth(hole, slot, seed, opened, now, cursor, origin);
		}

		Mouth further() {
			return new Mouth(hole, slot, seed, opened, alone, cursor + 1, origin);
		}
	}

	/**
	 * A thin crack that stays where a black hole got loose and went out. It leads to the Wound for good, or until somebody sews it.
	 *
	 * @param foot   the block that it stands on, or rather just above
	 * @param opened when, in the time of the game
	 */
	public record Scar(UUID hole, GlobalPos foot, long opened) {
		static final Codec<Scar> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				UUIDUtil.CODEC.fieldOf("hole").forGetter(Scar::hole),
				GlobalPos.CODEC.fieldOf("foot").forGetter(Scar::foot),
				Codec.LONG.fieldOf("opened").forGetter(Scar::opened)).apply(fields, Scar::new));
	}

	private static final Codec<Aphelia> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.optionalFieldOf("version", VERSION).forGetter(aphelia -> VERSION),
			Mouth.CODEC.listOf().optionalFieldOf("mouths", List.of()).forGetter(Aphelia::mouths),
			Scar.CODEC.listOf().optionalFieldOf("scars", List.of()).forGetter(Aphelia::scars)
	).apply(fields, (version, mouths, scars) -> new Aphelia(mouths, scars)));
	private static final SavedDataType<Aphelia> TYPE = new SavedDataType<>(Protostar.id("aphelia"), Aphelia::new, CODEC, null);

	private final List<Mouth> mouths = new ArrayList<>();
	private final List<Scar> scars = new ArrayList<>();

	public Aphelia() {
	}

	private Aphelia(List<Mouth> mouths, List<Scar> scars) {
		this.mouths.addAll(mouths);
		this.scars.addAll(scars);
	}

	public static Aphelia of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	// ---- White holes

	public List<Mouth> mouths() {
		return List.copyOf(mouths);
	}

	public @Nullable Mouth mouth(UUID hole) {
		return mouths.stream().filter(mouth -> mouth.hole.equals(hole)).findFirst().orElse(null);
	}

	/** The white hole of a black one: the one it has, or a new one in the first free slot. */
	public Mouth open(MinecraftServer server, UUID hole, int seed, @Nullable GlobalPos origin) {
		Mouth known = mouth(hole);
		if (known != null) {
			return known;
		}
		int slot = 0;
		while (isTaken(slot)) {
			slot++;
		}
		Mouth mouth = new Mouth(hole, slot, seed, server.overworld().getGameTime(), -1, 0, Optional.ofNullable(origin));
		mouths.add(mouth);
		setDirty();
		return mouth;
	}

	private boolean isTaken(int slot) {
		return mouths.stream().anyMatch(mouth -> mouth.slot == slot);
	}

	void put(Mouth next) {
		mouths.replaceAll(mouth -> mouth.hole.equals(next.hole) ? next : mouth);
		setDirty();
	}

	void close(Mouth mouth) {
		mouths.remove(mouth);
		setDirty();
	}

	/** Which way a slot looks from the middle. The first six share the turn, the others stand between them, further out. */
	static double angle(int slot) {
		return slot < NEAR_SLOTS ? Mth.TWO_PI * slot / NEAR_SLOTS : Mth.TWO_PI * (slot - NEAR_SLOTS + 0.5) / FAR_SLOTS;
	}

	/** Where a white hole hangs. The middle stays free, and all of them hang over the Wound, however many there are. */
	public static Vec3 exit(int slot) {
		double out = slot < NEAR_SLOTS ? NEAR_RING : RADIUS + (slot - NEAR_SLOTS) / FAR_SLOTS % 3 * 22;
		return Vec3.atCenterOf(Aphelion.MIDDLE).add(Math.cos(angle(slot)) * out, HEIGHT, Math.sin(angle(slot)) * out);
	}

	// ---- Scars

	public List<Scar> scars() {
		return List.copyOf(scars);
	}

	void cut(Scar scar) {
		scars.removeIf(old -> old.hole.equals(scar.hole) || old.foot.equals(scar.foot));
		scars.add(scar);
		setDirty();
	}

	void sew(Scar scar) {
		scars.remove(scar);
		setDirty();
	}
}
