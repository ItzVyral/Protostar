package fr.vyral.protostar.network;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * The networks of one kind in a dimension. Built from the loaded blocks only, and only touched when
 * a block appears or vanishes: a tick never walks through the cables or the pipes.
 */
public final class NetworkManager<N extends Cluster> {
	private final Function<ServerLevel, N> factory;
	private final ServerLevel level;
	private final Long2ObjectMap<N> networkByMember = new Long2ObjectOpenHashMap<>();
	private final Set<N> networks = new LinkedHashSet<>();
	/** Loaded blocks that do not belong to a network yet. */
	private final LongSet orphans = new LongOpenHashSet();
	private final Long2ObjectMap<BlockEntity> blockEntities = new Long2ObjectOpenHashMap<>();

	private NetworkManager(ServerLevel level, Function<ServerLevel, N> factory) {
		this.level = level;
		this.factory = factory;
	}

	/** One kind of network, in every dimension. */
	public static final class Kind<N extends Cluster> {
		private final Map<ServerLevel, NetworkManager<N>> byLevel = new IdentityHashMap<>();
		private final Class<? extends BlockEntity> memberType;
		private final Function<ServerLevel, N> factory;

		public Kind(Class<? extends BlockEntity> memberType, Function<ServerLevel, N> factory) {
			this.memberType = memberType;
			this.factory = factory;
		}

		public NetworkManager<N> of(ServerLevel level) {
			return byLevel.computeIfAbsent(level, key -> new NetworkManager<>(key, factory));
		}

		public void listen() {
			ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> of(level).appeared(blockEntity, memberType.isInstance(blockEntity)));
			ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> of(level).left(blockEntity, memberType.isInstance(blockEntity)));
			// A chunk can stay in memory without being fully loaded. The game no longer saves what changes there, so it must be left alone.
			ServerChunkEvents.FULL_CHUNK_STATUS_CHANGE.register((level, chunk, before, now) -> {
				boolean awake = now.isOrAfter(FullChunkStatus.FULL);
				if (chunk == null || awake == before.isOrAfter(FullChunkStatus.FULL)) {
					return;
				}
				for (BlockEntity blockEntity : List.copyOf(chunk.getBlockEntities().values())) {
					if (awake) {
						of(level).appeared(blockEntity, memberType.isInstance(blockEntity));
					} else {
						of(level).left(blockEntity, memberType.isInstance(blockEntity));
					}
				}
			});
			ServerTickEvents.END_LEVEL_TICK.register(level -> {
				NetworkManager<N> manager = byLevel.get(level);
				if (manager != null) {
					manager.tick();
				}
			});
			ServerLevelEvents.UNLOAD.register((server, level) -> byLevel.remove(level));
		}
	}

	private void appeared(BlockEntity blockEntity, boolean isMember) {
		long pos = blockEntity.getBlockPos().asLong();
		if (isMember) {
			added(pos, blockEntity);
		} else {
			machineAppearedOrLeft(pos);
		}
	}

	private void left(BlockEntity blockEntity, boolean isMember) {
		long pos = blockEntity.getBlockPos().asLong();
		if (isMember) {
			removed(pos, blockEntity);
		} else {
			machineAppearedOrLeft(pos);
		}
	}

	private void added(long member, BlockEntity blockEntity) {
		if (blockEntities.put(member, blockEntity) == blockEntity) {
			return;
		}
		N network = networkByMember.get(member);
		if (network == null) {
			orphans.add(member);
		} else {
			network.add(member, blockEntity);
		}
	}

	private void removed(long member, BlockEntity blockEntity) {
		if (!blockEntities.remove(member, blockEntity)) {
			return;
		}
		orphans.remove(member);
		N network = networkByMember.remove(member);
		if (network != null) {
			network.members().remove(member);
			networks.remove(network);
			for (LongIterator iterator = network.members().iterator(); iterator.hasNext(); ) {
				long left = iterator.nextLong();
				networkByMember.remove(left);
				orphans.add(left);
			}
		}
	}

	/** Chunks load one after the other: a cable at the edge must notice the machines that arrive after it. */
	private void machineAppearedOrLeft(long pos) {
		if (networkByMember.isEmpty()) {
			return;
		}
		for (Direction side : Direction.values()) {
			long member = BlockPos.offset(pos, side);
			N network = networkByMember.get(member);
			if (network != null) {
				network.neighbourChanged(member);
			}
		}
	}

	public void neighbourChanged(BlockPos pos) {
		N network = networkByMember.get(pos.asLong());
		if (network != null) {
			network.neighbourChanged(pos.asLong());
		}
	}

	public @Nullable N networkAt(BlockPos pos) {
		return networkByMember.get(pos.asLong());
	}

	private void tick() {
		adoptOrphans();
		for (N network : networks) {
			network.tick();
		}
	}

	/** Groups the orphans that touch each other, and joins them to the biggest network they touch, if any. */
	public void adoptOrphans() {
		while (!orphans.isEmpty()) {
			long start = orphans.iterator().nextLong();
			LongArrayList group = new LongArrayList();
			Set<N> touched = new LinkedHashSet<>();
			orphans.remove(start);
			group.add(start);
			for (int index = 0; index < group.size(); index++) {
				long member = group.getLong(index);
				for (Direction side : Direction.values()) {
					long next = BlockPos.offset(member, side);
					if (orphans.remove(next)) {
						group.add(next);
					} else {
						N network = networkByMember.get(next);
						if (network != null) {
							touched.add(network);
						}
					}
				}
			}
			N home = null;
			for (N network : touched) {
				if (home == null || network.members().size() > home.members().size()) {
					home = network;
				}
			}
			if (home == null) {
				home = factory.apply(level);
				networks.add(home);
			}
			for (N network : touched) {
				if (network != home) {
					networks.remove(network);
					group.addAll(network.members());
				}
			}
			for (int index = 0; index < group.size(); index++) {
				networkByMember.put(group.getLong(index), home);
				home.add(group.getLong(index), blockEntities.get(group.getLong(index)));
			}
		}
	}
}
