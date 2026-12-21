package fr.vyral.protostar.cable;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * The cable networks of a dimension. Built from the loaded cables only, and only touched when a cable
 * appears or vanishes: a tick never walks through the cables.
 */
public final class CableNetworks {
	private static final Map<ServerLevel, CableNetworks> BY_LEVEL = new IdentityHashMap<>();

	private final ServerLevel level;
	private final Long2ObjectMap<CableNetwork> networkByCable = new Long2ObjectOpenHashMap<>();
	private final Set<CableNetwork> networks = new LinkedHashSet<>();
	/** Loaded cables that do not belong to a network yet. */
	private final LongSet orphans = new LongOpenHashSet();

	private CableNetworks(ServerLevel level) {
		this.level = level;
	}

	public static CableNetworks of(ServerLevel level) {
		return BY_LEVEL.computeIfAbsent(level, CableNetworks::new);
	}

	public static void initialize() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof CableBlockEntity) {
				of(level).added(blockEntity.getBlockPos().asLong());
			} else {
				of(level).machineAppearedOrLeft(blockEntity.getBlockPos().asLong());
			}
		});
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof CableBlockEntity) {
				of(level).removed(blockEntity.getBlockPos().asLong());
			} else {
				of(level).machineAppearedOrLeft(blockEntity.getBlockPos().asLong());
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			CableNetworks networks = BY_LEVEL.get(level);
			if (networks != null) {
				networks.tick();
			}
		});
		ServerLevelEvents.UNLOAD.register((server, level) -> BY_LEVEL.remove(level));
	}

	private void added(long cable) {
		if (!networkByCable.containsKey(cable)) {
			orphans.add(cable);
		}
	}

	private void removed(long cable) {
		orphans.remove(cable);
		CableNetwork network = networkByCable.remove(cable);
		if (network != null) {
			network.cables().remove(cable);
			dissolve(network);
		}
	}

	private void dissolve(CableNetwork network) {
		networks.remove(network);
		for (LongIterator iterator = network.cables().iterator(); iterator.hasNext(); ) {
			long cable = iterator.nextLong();
			networkByCable.remove(cable);
			orphans.add(cable);
		}
	}

	/** Chunks load one after the other: a cable at the edge must notice the machines that arrive after it. */
	private void machineAppearedOrLeft(long pos) {
		if (networkByCable.isEmpty()) {
			return;
		}
		for (Direction side : Direction.values()) {
			long cable = BlockPos.offset(pos, side);
			CableNetwork network = networkByCable.get(cable);
			if (network != null) {
				network.neighbourChanged(cable);
			}
		}
	}

	void neighbourChanged(BlockPos pos) {
		CableNetwork network = networkByCable.get(pos.asLong());
		if (network != null) {
			network.neighbourChanged(pos.asLong());
		}
	}

	public @Nullable CableNetwork networkAt(BlockPos pos) {
		return networkByCable.get(pos.asLong());
	}

	public int networkCount() {
		return networks.size();
	}

	void tick() {
		if (!orphans.isEmpty()) {
			adoptOrphans();
		}
		for (CableNetwork network : networks) {
			network.tick();
		}
	}

	/** Groups the orphans that touch each other, and joins them to the biggest network they touch, if any. */
	void adoptOrphans() {
		while (!orphans.isEmpty()) {
			long start = orphans.iterator().nextLong();
			LongArrayList group = new LongArrayList();
			Set<CableNetwork> touched = new LinkedHashSet<>();
			orphans.remove(start);
			group.add(start);
			for (int index = 0; index < group.size(); index++) {
				long cable = group.getLong(index);
				for (Direction side : Direction.values()) {
					long next = BlockPos.offset(cable, side);
					if (orphans.remove(next)) {
						group.add(next);
					} else {
						CableNetwork network = networkByCable.get(next);
						if (network != null) {
							touched.add(network);
						}
					}
				}
			}
			CableNetwork home = null;
			for (CableNetwork network : touched) {
				if (home == null || network.cables().size() > home.cables().size()) {
					home = network;
				}
			}
			if (home == null) {
				home = new CableNetwork(level);
				networks.add(home);
			}
			for (CableNetwork network : touched) {
				if (network != home) {
					networks.remove(network);
					group.addAll(network.cables());
				}
			}
			for (int index = 0; index < group.size(); index++) {
				long cable = group.getLong(index);
				networkByCable.put(cable, home);
				home.add(cable);
			}
		}
	}
}
