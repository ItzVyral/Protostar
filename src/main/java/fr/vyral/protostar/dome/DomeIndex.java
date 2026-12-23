package fr.vyral.protostar.dome;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * The domes of a level, so that they are still seen when nobody is near them, and the walkways that must be taken back: a part of
 * them may sleep when their dome goes, and nothing may stay in the sky without it.
 */
public final class DomeIndex extends SavedData {
	/** The walkways around one rib that is not there any more. */
	private static final class Leftover {
		static final Codec<Leftover> CODEC = RecordCodecBuilder.create(fields -> fields.group(BlockPos.CODEC.fieldOf("anchor").forGetter(left -> left.anchor), Codec.INT.fieldOf("side").forGetter(left -> left.side)).apply(fields, Leftover::new));
		final BlockPos anchor;
		final int side;
		/** Those that were already looked at. After a stop, they are looked at again. */
		final BitSet done = new BitSet();
		int next;

		Leftover(BlockPos anchor, int side) {
			this.anchor = anchor;
			this.side = Math.floorMod(side, DomeShape.SIDES);
		}
	}

	private static final Codec<DomeIndex> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			DomeView.CODEC.listOf().optionalFieldOf("domes", List.of()).forGetter(index -> List.copyOf(index.domes.values())),
			Leftover.CODEC.listOf().optionalFieldOf("leftovers", List.of()).forGetter(index -> List.copyOf(index.leftovers))).apply(fields, DomeIndex::new));
	private static final SavedDataType<DomeIndex> TYPE = new SavedDataType<>(Protostar.id("domes"), DomeIndex::new, CODEC, null);
	private static final int ORPHAN_INTERVAL = 40;
	/** Blocks taken back in one tick. */
	private static final int TAKEN = 24;

	private final Map<BlockPos, DomeView> domes = new LinkedHashMap<>();
	private final List<Leftover> leftovers = new ArrayList<>();

	public DomeIndex() {
	}

	private DomeIndex(List<DomeView> saved, List<Leftover> leftovers) {
		saved.forEach(dome -> domes.put(dome.anchor(), dome.sleeping()));
		this.leftovers.addAll(leftovers);
	}

	public static DomeIndex of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public static void initialize() {
		// Half a second of maths, that nobody should wait for in the middle of a game.
		Thread.ofPlatform().daemon().name("Protostar walkways").start(() -> DomeWalk.places(0));
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> greet(listener.player));
		ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> greet(after));
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) -> greet(player));
		ServerLevelEvents.LOAD.register((server, level) -> {
			DomeIndex index = level.getDataStorage().get(TYPE);
			if (index != null) {
				index.tellBlocks(level);
			}
		});
		ServerLevelEvents.UNLOAD.register((server, level) -> Domes.know(level, List.of()));
		ServerTickEvents.END_LEVEL_TICK.register(DomeIndex::tick);
	}

	private static void greet(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, DomePayloads.All.TYPE)) {
			ServerPlayNetworking.send(player, new DomePayloads.All(List.copyOf(of(player.level()).domes.values())));
		}
	}

	public Collection<DomeView> domes() {
		return domes.values();
	}

	public @Nullable DomeView at(BlockPos anchor) {
		return domes.get(anchor);
	}

	/** What is on its way out still has its shape. */
	private void tellBlocks(ServerLevel level) {
		List<BlockPos> anchors = new ArrayList<>(domes.keySet());
		leftovers.stream().map(left -> left.anchor).filter(anchor -> !anchors.contains(anchor)).distinct().toList().forEach(anchors::add);
		Domes.know(level, anchors);
	}

	public static void put(ServerLevel level, DomeView dome) {
		DomeIndex index = of(level);
		DomeView before = index.domes.put(dome.anchor(), dome);
		if (!dome.equals(before)) {
			index.setDirty();
			tell(level, new DomePayloads.Changed(dome));
		}
		if (before == null) {
			index.tellBlocks(level);
		}
	}

	/** The dome is gone, and all its walkways with it. */
	public static void remove(ServerLevel level, BlockPos anchor) {
		DomeIndex index = of(level);
		if (index.domes.remove(anchor) != null) {
			for (int side = 0; side < DomeShape.SIDES; side++) {
				index.leave(anchor, side);
			}
			index.setDirty();
			index.tellBlocks(level);
			tell(level, new DomePayloads.Gone(anchor));
		}
	}

	/** One rib is gone: its part of the walkways goes too. */
	static void takeBack(ServerLevel level, BlockPos anchor, int side) {
		DomeIndex index = of(level);
		index.leave(anchor, side);
		index.setDirty();
	}

	/** The rib is back before its walkways were all gone. */
	static void keep(ServerLevel level, BlockPos anchor, int side) {
		DomeIndex index = of(level);
		if (index.leftovers.removeIf(left -> left.anchor.equals(anchor) && left.side == side)) {
			index.setDirty();
		}
	}

	private void leave(BlockPos anchor, int side) {
		if (leftovers.stream().noneMatch(left -> left.anchor.equals(anchor) && left.side == side)) {
			leftovers.add(new Leftover(anchor, side));
		}
	}

	/** How many ribs of this dome still have walkways to take back. */
	public int leftovers(BlockPos anchor) {
		return (int) leftovers.stream().filter(left -> left.anchor.equals(anchor)).count();
	}

	private static void tick(ServerLevel level) {
		DomeIndex index = level.getDataStorage().get(TYPE);
		if (index == null) {
			return;
		}
		if (level.getGameTime() % ORPHAN_INTERVAL == 0) {
			for (BlockPos anchor : List.copyOf(index.domes.keySet())) {
				if (Cluster.isPresent(level, anchor) && !level.getBlockState(anchor.above()).is(ModBlocks.DOME_CORE)) {
					remove(level, anchor);
				}
			}
		}
		if (!index.leftovers.isEmpty()) {
			index.clean(level);
		}
	}

	private void clean(ServerLevel level) {
		boolean over = false;
		int most = TAKEN;
		for (Iterator<Leftover> all = leftovers.iterator(); all.hasNext();) {
			Leftover left = all.next();
			List<BlockPos> places = DomeWalk.places(left.side);
			// From the furthest one, back to the rib.
			for (int looked = 0; looked < places.size() / 8 + 1 && most > 0; looked++) {
				int place = places.size() - 1 - left.next;
				left.next = (left.next + 1) % places.size();
				BlockPos pos = left.anchor.offset(places.get(place));
				if (left.done.get(place) || !Cluster.isPresent(level, pos)) {
					continue;
				}
				left.done.set(place);
				if (level.getBlockState(pos).is(ModBlocks.WALKWAY)) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					most--;
				}
			}
			if (left.done.cardinality() == places.size()) {
				all.remove();
				over = true;
			}
		}
		if (over) {
			setDirty();
			tellBlocks(level);
		}
	}

	private static void tell(ServerLevel level, CustomPacketPayload payload) {
		for (ServerPlayer player : PlayerLookup.level(level)) {
			if (ServerPlayNetworking.canSend(player, payload.type())) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
