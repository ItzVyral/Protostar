package fr.vyral.protostar.rail;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Owns the parcels gliding over it: they are saved with it, and fall out when it breaks. Never ticks: see {@link RailNetwork}. */
public class RailBlockEntity extends BlockEntity {
	/** What the player chose for a side. By default, a rail links to rails and fills chests. */
	public enum Setting {
		AUTO, TAKE, CLOSED;

		private static final Setting[] VALUES = values();
	}

	/** Shows on the client the parcels found in a chunk that has just arrived. */
	public static BiConsumer<BlockPos, List<ParcelView>> clientParcels = (pos, parcels) -> {
	};

	private final List<Parcel> parcels = new ArrayList<>();
	/** Two bits per side. */
	private int settings;
	private final Entrance[] entrances = new Entrance[6];

	public RailBlockEntity(BlockPos pos, BlockState state) {
		this(ModBlockEntities.MAGNETIC_RAIL, pos, state);
	}

	protected RailBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
		for (Direction side : Direction.values()) {
			entrances[side.ordinal()] = new Entrance(side);
		}
	}

	// ---- Sides

	public final RailSide side(Direction side) {
		return getBlockState().getValue(RailBlock.SIDES.get(side));
	}

	public final Setting setting(Direction side) {
		return Setting.VALUES[Math.min(settings >> side.ordinal() * 2 & 3, Setting.VALUES.length - 1)];
	}

	final void setSetting(Direction side, Setting setting) {
		settings = settings & ~(3 << side.ordinal() * 2) | setting.ordinal() << side.ordinal() * 2;
		setChanged();
	}

	/** Whether this rail lets an item into the container it touches. Only sorters are picky. */
	public boolean accepts(ItemVariant item, Storage<ItemVariant> container) {
		return true;
	}

	/** The same as {@link #accepts}, but quick: it may be a second late. */
	boolean seemsToAccept(ItemVariant item, Direction side, Storage<ItemVariant> container, long clock) {
		return true;
	}

	/** To be called when an item was refused in spite of {@link #seemsToAccept}. */
	void listenAgain(Direction side) {
	}

	/** Whether this rail takes an item out of the container it touches. */
	public boolean mayTake(ItemVariant item) {
		return true;
	}

	// ---- Parcels

	public final List<Parcel> parcels() {
		return parcels;
	}

	final void hold(Parcel parcel) {
		parcels.add(parcel);
		markUnsaved();
		RailNetwork network = network();
		if (network != null) {
			network.wake(this);
		}
	}

	final void release(Parcel parcel) {
		parcels.remove(parcel);
		markUnsaved();
	}

	/** Cheaper than setChanged: parcels come and go all the time and must not wake the neighbours. */
	final void markUnsaved() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	private @Nullable RailNetwork network() {
		return level instanceof ServerLevel serverLevel ? RailNetworks.of(serverLevel).networkAt(worldPosition) : null;
	}

	/** Gives the parcels passing here to a player who reaches for them. */
	final boolean giveParcels(Player player) {
		if (parcels.isEmpty() || !(level instanceof ServerLevel serverLevel)) {
			return false;
		}
		RailNetwork network = network();
		for (Parcel parcel : List.copyOf(parcels)) {
			if (network != null) {
				network.abandon(parcel);
			}
			release(parcel);
			ParcelView gone = ParcelView.gone(parcel, worldPosition);
			for (ServerPlayer viewer : PlayerLookup.tracking(serverLevel, worldPosition)) {
				ServerPlayNetworking.send(viewer, gone);
			}
			player.getInventory().placeItemBackInInventory(parcel.stack, Prediction.SERVER_ONLY);
		}
		return true;
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level != null) {
			for (Parcel parcel : parcels) {
				Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), parcel.stack);
			}
			parcels.clear();
		}
	}

	public final @Nullable Storage<ItemVariant> entrance(@Nullable Direction side) {
		return side == null ? null : entrances[side.ordinal()];
	}

	/** What a machine or a hopper sees: a place to push items, open only while something wants them. */
	private final class Entrance extends SnapshotParticipant<Entrance.Pending> implements InsertionOnlyStorage<ItemVariant> {
		private record Pending(ItemVariant item, RailNetwork.@Nullable Destination destination) {
			static final Pending NONE = new Pending(ItemVariant.blank(), null);
		}

		private final Direction side;
		private Pending pending = Pending.NONE;
		private long readyAt;
		/** What nothing wanted, not to be searched again on each tick for a hopper that never gives up. */
		private final Set<ItemVariant> refused = new HashSet<>();
		private long refusedUntil;

		private Entrance(Direction side) {
			this.side = side;
		}

		@Override
		public long insert(ItemVariant item, long maxAmount, TransactionContext transaction) {
			RailNetwork network = network();
			if (network == null || isRemoved() || maxAmount <= 0 || pending != Pending.NONE || network.clock() < readyAt || setting(side) == Setting.CLOSED) {
				return 0;
			}
			if (network.clock() >= refusedUntil) {
				refused.clear();
			} else if (refused.contains(item)) {
				return 0;
			}
			int wanted = (int) Math.min(maxAmount, Math.min(RailNetwork.PARCEL_SIZE, item.toStack().getMaxStackSize()));
			RailNetwork.Destination destination = network.choose(item, wanted, RailBlockEntity.this, worldPosition.relative(side), transaction);
			if (destination == null) {
				if (!network.postponed()) {
					refusedUntil = refused.isEmpty() ? network.clock() + RailNetwork.IDLE_INTERVAL : refusedUntil;
					refused.add(item);
				}
				return 0;
			}
			updateSnapshots(transaction);
			pending = new Pending(item, destination);
			return destination.room();
		}

		@Override
		protected Pending createSnapshot() {
			return pending;
		}

		@Override
		protected void readSnapshot(Pending snapshot) {
			pending = snapshot;
		}

		@Override
		protected void onFinalCommit() {
			Pending received = pending;
			pending = Pending.NONE;
			if (received != Pending.NONE) {
				RailNetwork network = received.destination.port().network;
				readyAt = network.clock() + RailNetwork.PULL_INTERVAL - 1;
				network.receive(RailBlockEntity.this, side, received.item, received.destination);
			}
		}
	}

	// ---- Saving

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("version", 1);
		output.putInt("sides", settings);
		if (!parcels.isEmpty()) {
			output.store("parcels", Parcel.Saved.LIST_CODEC, parcels.stream().map(Parcel::save).toList());
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		var shown = input.read("shown", ParcelView.LIST_CODEC);
		if (shown.isPresent()) {
			clientParcels.accept(worldPosition, shown.get());
			return;
		}
		settings = input.getIntOr("sides", 0);
		RailNetwork network = network();
		if (network != null) {
			parcels.forEach(network::abandon);
		}
		parcels.clear();
		input.read("parcels", Parcel.Saved.LIST_CODEC).orElse(List.of()).forEach(saved -> hold(Parcel.load(saved)));
	}

	/** Sent with the chunk: the parcels here, with the way they are going. */
	protected void saveShown(ValueOutput output) {
		if (level != null && !parcels.isEmpty()) {
			output.store("shown", ParcelView.LIST_CODEC, parcels.stream().map(parcel -> ParcelView.of(parcel, worldPosition, level.registryAccess())).toList());
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(problemPath(), Protostar.LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			saveShown(output);
			return output.buildResult();
		}
	}
}
