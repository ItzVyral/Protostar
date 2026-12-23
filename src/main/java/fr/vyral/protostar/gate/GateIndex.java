package fr.vyral.protostar.gate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.network.Cluster;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * Every gate of the world, whatever its dimension: where it stands, and which one it is tied to. The gates sleep most of
 * the time, so each one looks for the other here. The name of a gate travels with its core: it may be moved.
 */
public final class GateIndex extends SavedData {
	/** @param place empty while its core is in a bag */
	public record Gate(UUID id, Optional<GlobalPos> place, Optional<UUID> partner) {
		static final Codec<Gate> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				UUIDUtil.CODEC.fieldOf("id").forGetter(Gate::id),
				GlobalPos.CODEC.optionalFieldOf("place").forGetter(Gate::place),
				UUIDUtil.CODEC.optionalFieldOf("partner").forGetter(Gate::partner)
		).apply(fields, Gate::new));
	}

	private static final int VERSION = 1;
	private static final Codec<GateIndex> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.optionalFieldOf("version", VERSION).forGetter(index -> VERSION),
			Gate.CODEC.listOf().optionalFieldOf("gates", List.of()).forGetter(index -> List.copyOf(index.gates.values()))
	).apply(fields, (version, gates) -> new GateIndex(gates)));
	private static final SavedDataType<GateIndex> TYPE = new SavedDataType<>(Protostar.id("gates"), GateIndex::new, CODEC, null);

	private final Map<UUID, Gate> gates = new LinkedHashMap<>();

	public GateIndex() {
	}

	private GateIndex(List<Gate> saved) {
		saved.forEach(gate -> gates.put(gate.id, gate));
	}

	public static GateIndex of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public @Nullable Gate get(@Nullable UUID id) {
		return id == null ? null : gates.get(id);
	}

	/** The one at the other end of its thread, or null. */
	public @Nullable Gate partner(UUID id) {
		Gate gate = gates.get(id);
		return gate == null ? null : get(gate.partner.orElse(null));
	}

	/**
	 * A core has just been put down, or has woken up.
	 *
	 * @return its name from now on. A copy of a gate that still stands somewhere else gets a new one
	 */
	public UUID settle(MinecraftServer server, @Nullable UUID id, GlobalPos here) {
		Gate known = get(id);
		if (id == null || known != null && known.place.isPresent() && !known.place.get().equals(here) && stands(server, known)) {
			UUID fresh = UUID.randomUUID();
			put(new Gate(fresh, Optional.of(here), Optional.empty()));
			return fresh;
		}
		if (known == null || !known.place.equals(Optional.of(here))) {
			put(new Gate(id, Optional.of(here), known == null ? Optional.empty() : known.partner));
		}
		return id;
	}

	/** Whether a gate is still where it was last seen. One that sleeps is believed. */
	private static boolean stands(MinecraftServer server, Gate gate) {
		ServerLevel level = server.getLevel(gate.place.orElseThrow().dimension());
		return level != null && (!Cluster.isPresent(level, gate.place.get().pos()) || level.getBlockEntity(gate.place.get().pos()) instanceof GateCoreBlockEntity core && gate.id.equals(core.id()));
	}

	/** Its core has been taken away. It keeps its thread, unless it had none. */
	public void lift(UUID id, GlobalPos from) {
		Gate gate = get(id);
		if (gate == null || !gate.place.equals(Optional.of(from))) {
			return;
		}
		if (gate.partner.isEmpty()) {
			gates.remove(id);
			setDirty();
		} else {
			put(new Gate(id, Optional.empty(), gate.partner));
		}
	}

	/** Both must be free: a thread is never lost under another one. */
	public boolean tie(UUID one, UUID other) {
		Gate first = get(one);
		Gate second = get(other);
		if (first == null || second == null || one.equals(other) || first.partner.isPresent() || second.partner.isPresent()) {
			return false;
		}
		put(new Gate(one, first.place, Optional.of(other)));
		put(new Gate(other, second.place, Optional.of(one)));
		return true;
	}

	/** @return whether there was a thread to cut */
	public boolean cut(UUID id) {
		Gate gate = get(id);
		if (gate == null || gate.partner.isEmpty()) {
			return false;
		}
		Gate other = get(gate.partner.get());
		put(new Gate(id, gate.place, Optional.empty()));
		if (other != null) {
			put(new Gate(other.id, other.place, Optional.empty()));
		}
		return true;
	}

	private void put(Gate gate) {
		gates.put(gate.id, gate);
		setDirty();
	}
}
