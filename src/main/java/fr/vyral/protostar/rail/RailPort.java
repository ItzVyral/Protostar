package fr.vyral.protostar.rail;

import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.network.Cluster;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

/** Where a rail touches a chest or a machine. Knows what is already on its way there, so that nothing leaves without a place to go. */
final class RailPort {
	private final ServerLevel level;
	final RailNetwork network;
	final RailBlockEntity rail;
	final Direction side;
	/** The chest or the machine. */
	final BlockPos pos;
	final RailSide mode;
	private final BlockApiCache<Storage<ItemVariant>, Direction> cache;
	private final Object ledger;
	private final Object2IntMap<ItemVariant> onTheWay;
	/** Where to resume the search in a big chest. */
	int cursor;
	/** How many stacks are left to look at before the whole chest has been seen, or 0 to start again. */
	int unseen;
	long nextPull;

	RailPort(ServerLevel level, RailNetwork network, RailBlockEntity rail, Direction side, RailSide mode, Map<Object, Object2IntMap<ItemVariant>> ledgers) {
		this.level = level;
		this.network = network;
		this.rail = rail;
		this.side = side;
		this.pos = rail.getBlockPos().relative(side);
		this.mode = mode;
		this.cache = BlockApiCache.create(ItemStorage.SIDED, level, pos);
		this.ledger = ledgerKey();
		this.onTheWay = ledgers.computeIfAbsent(ledger, key -> new Object2IntLinkedOpenHashMap<>());
	}

	/** Whether this is the right port for a side of a rail that was looked at again. */
	boolean isStill(RailBlockEntity rail, Direction side, RailSide mode) {
		return this.rail == rail && this.side == side && this.mode == mode && ledgerKey().equals(ledger);
	}

	/** Never reaches into a chunk that is not loaded: what would change there might not be saved. */
	@Nullable Storage<ItemVariant> storage() {
		return Cluster.isPresent(level, pos) ? cache.find(side.getOpposite()) : null;
	}

	/** Machines and hoppers push by themselves. Chests must be emptied. */
	boolean pushesByItself() {
		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof HopperBlock || state.getBlock() instanceof DropperBlock || MachineAccess.through(cache.getBlockEntity(), side.getOpposite()) != null;
	}

	/** A sorter that recognises the items comes first, then the machines, and the chests get what is left. */
	int rank() {
		if (rail instanceof SorterBlockEntity) {
			return 0;
		}
		BlockEntity blockEntity = Cluster.isPresent(level, pos) ? cache.getBlockEntity() : null;
		return MachineAccess.through(blockEntity, side.getOpposite()) != null || blockEntity instanceof AbstractFurnaceBlockEntity || blockEntity instanceof BrewingStandBlockEntity ? 1 : 2;
	}

	/** How many of these items would still fit, once everything on its way has arrived. */
	int room(Storage<ItemVariant> storage, ItemVariant item, int wanted, @Nullable TransactionContext transaction) {
		try (Transaction simulation = Transaction.openNested(transaction)) {
			for (Object2IntMap.Entry<ItemVariant> entry : onTheWay.object2IntEntrySet()) {
				if (storage.insert(entry.getKey(), entry.getIntValue(), simulation) < entry.getIntValue()) {
					return 0;
				}
			}
			return (int) storage.insert(item, wanted, simulation);
		}
	}

	void expect(ItemVariant item, int count) {
		onTheWay.mergeInt(item, count, Integer::sum);
	}

	void forget(ItemVariant item, int count) {
		int left = onTheWay.getInt(item) - count;
		if (left > 0) {
			onTheWay.put(item, left);
		} else {
			onTheWay.removeInt(item);
		}
	}

	/** Two rails feeding the same chest must share their promises. Machines and furnaces have different slots on each side. */
	private Object ledgerKey() {
		if (!Cluster.isPresent(level, pos)) {
			return pos;
		}
		return level.getBlockEntity(pos) instanceof WorldlyContainer ? List.of(pos, side) : container(level, pos);
	}

	/** Both halves of a big chest count as one. */
	private static BlockPos container(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
			return other.asLong() < pos.asLong() ? other : pos;
		}
		return pos;
	}

	/** Whether this port leads back into the container that the items come from. */
	boolean leadsInto(@Nullable BlockPos origin) {
		return origin != null && (pos.equals(origin) || Cluster.isPresent(level, origin) && container(level, pos).equals(container(level, origin)));
	}
}
