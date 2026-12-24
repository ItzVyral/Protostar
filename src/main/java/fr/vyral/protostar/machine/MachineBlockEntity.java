package fr.vyral.protostar.machine;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.item.ModuleItem;
import fr.vyral.protostar.machine.menu.MachineMenu;
import fr.vyral.protostar.machine.menu.MachineView;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.remote.MachineLink;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.FilteringStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

/**
 * Shared by every machine: energy, items, sides, modules, saving, and what is shown to the players.
 * A machine only has to implement its own work, and say which work values must be remembered.
 */
public abstract class MachineBlockEntity extends BlockEntity implements WorldlyContainer, ExtendedMenuProvider<MachineMenu.OpenData> {
	private static final int SAVE_VERSION = 1;
	private static final int SYNC_INTERVAL = 4;
	/** A new state must last this long before the lamp changes, so that it never flickers. */
	private static final int STATUS_DELAY = 8;
	private static final int EJECT_INTERVAL = 8;
	private static final double EVENT_RANGE = 24;

	private final MachineKind kind;
	private final NonNullList<ItemStack> items;
	private final SimpleContainer modules = new SimpleContainer(MachineKind.UPGRADE_SLOTS) {
		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public boolean canPlaceItem(int slot, ItemStack stack) {
			return stack.getItem() instanceof ModuleItem module && kind.supports(module.type());
		}

		@Override
		public boolean stillValid(Player player) {
			return MachineBlockEntity.this.stillValid(player);
		}

		@Override
		public void setChanged() {
			super.setChanged();
			applyModules();
			MachineBlockEntity.this.setChanged();
		}
	};
	protected final MachineEnergy energy;
	protected final List<MachineTank> tanks;
	private final Banks.Membership membership = new Banks.Membership();
	private final EnergyStorage[] sideEnergy = new EnergyStorage[6];
	@SuppressWarnings("unchecked")
	private final Storage<FluidVariant>[] sideFluids = new Storage[6];
	private FaceLayout faces = FaceLayout.OPEN;
	protected Modifiers modifiers = Modifiers.NONE;

	private MachineStatus status = MachineStatus.WAITING_INPUT;
	private int statusValue;
	private MachineStatus candidateStatus = MachineStatus.WAITING_INPUT;
	private int candidateAge;
	private Visual sentVisual = Visual.NONE;
	private long lastGlance;
	private int comparatorSignal = -1;
	private int age;
	@SuppressWarnings("unchecked")
	private final BlockApiCache<EnergyStorage, Direction>[] energyNeighbours = new BlockApiCache[6];

	/** Only used by the client: what the server last sent, then smoothed for the animations. */
	private Visual visual = Visual.NONE;
	private float shownIntensity;
	private float lastShownIntensity;
	private float shownFill;
	private float lastShownFill;
	private float spin;
	private float lastSpin;
	private float shownDetail;
	private float lastShownDetail;

	protected MachineBlockEntity(BlockEntityType<?> type, MachineKind kind, BlockPos pos, BlockState state) {
		super(type, pos, state);
		this.kind = kind;
		this.items = NonNullList.withSize(kind.slots().size(), ItemStack.EMPTY);
		this.energy = new MachineEnergy(kind.capacity(), this::markUnsaved);
		this.tanks = kind.tanks().stream().map(spec -> new MachineTank(spec, this::markUnsaved)).toList();
		for (Direction side : Direction.values()) {
			sideEnergy[side.ordinal()] = new SideEnergy(side);
			sideFluids[side.ordinal()] = sideFluids(side);
		}
	}

	// ---- Those that join their neighbours

	/** Only for tanks and batteries: which group it belongs to. */
	final Banks.Membership membership() {
		return membership;
	}

	/** The group that it works with, or null when it stands alone. */
	protected final @Nullable Bank bank() {
		return membership.bank;
	}

	/** All those that share what they hold with this one, itself included. */
	public List<MachineBlockEntity> sharing() {
		return membership.bank == null ? List.of(this) : List.copyOf(membership.bank.members);
	}

	/** Its share was made equal to those of its neighbours. */
	final void shareChanged() {
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	final boolean hasShare() {
		return energy.amount() > 0 || !tanks.isEmpty() && tanks.getFirst().amount > 0;
	}

	/** Whether what both hold can be mixed. */
	public boolean mayShareWith(MachineBlockEntity other) {
		return Banks.mayMix(this, other);
	}

	/** Forgets who it was with, so that it looks at its neighbours as if it had just been placed. */
	public void meetAgain() {
		membership.settled = false;
		Banks.changed(this);
	}

	// ---- What each machine defines

	/** One tick of work. Returns the state the machine is in, through {@link #report}. */
	protected abstract void work(ServerLevel level);

	/** Whether an item is useful in an input slot. */
	protected abstract boolean accepts(int slot, ItemStack stack);

	/** Heat, speed or charge between 0 and 1: drives animations, sounds and gauges. */
	protected abstract float intensity();

	/** Progress of each lane, between 0 and 1. */
	protected abstract float[] progress();

	/** Energy used or produced during the last tick. */
	protected abstract int energyRate();

	/** Work in progress that must survive saving and breaking. */
	protected abstract float[] saveWork();

	protected abstract void loadWork(float[] work);

	/** Whether what lies in a slot is busy, and may not be taken for now. */
	public boolean locked(int slot) {
		return false;
	}

	/** The items shown inside the machine by its animation. */
	protected List<ItemStack> displayedItems() {
		return List.of();
	}

	/** One more thing the animation must know, such as the length of a hose. */
	protected float detail() {
		return 0;
	}

	/** Extra gauge of the interface, between 0 and 1. For instance the fuel left in a generator. */
	protected float secondaryGauge() {
		return 0;
	}

	/** More numbers for the interface of this machine alone, in an order that it chooses. */
	protected int[] dials() {
		return new int[0];
	}

	/** Whether its inputs take any fluid at all for now. */
	protected boolean takesFluids() {
		return true;
	}

	/** A button that only this machine has, numbered from 0. Returns whether it did something. */
	public boolean pressButton(ServerPlayer player, int button) {
		return false;
	}

	/** The block whose side is a side of this machine: itself, or a part of its wall. Null when there is none. */
	protected @Nullable BlockPos facePos(Direction side) {
		return worldPosition;
	}

	/** Tells the cables, the pipes and the rails that what may cross the sides has changed. */
	protected void sidesChanged(Level level) {
		level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
	}

	// ---- Tick

	public final void serverTick(ServerLevel level) {
		age++;
		work(level);
		if (age % EJECT_INTERVAL == 0) {
			ejectItems(level);
		}
		pushEnergy(level);
		if (age % SYNC_INTERVAL == 0) {
			syncVisual(level);
			updateComparator(level);
		}
	}

	protected final void report(MachineStatus newStatus, int value) {
		if (newStatus != candidateStatus) {
			candidateStatus = newStatus;
			candidateAge = 0;
		} else {
			candidateAge++;
		}
		if (candidateAge >= STATUS_DELAY || newStatus == status) {
			statusValue = value;
		}
		if (newStatus != status && candidateAge >= STATUS_DELAY) {
			status = newStatus;
			BlockState state = getBlockState();
			if (level != null && state.getValue(MachineBlock.SIGNAL) != status.signal()) {
				level.setBlock(worldPosition, state.setValue(MachineBlock.SIGNAL, status.signal()), Block.UPDATE_CLIENTS);
			}
		}
	}

	/** For what players must see at the very moment it happens, without the usual delay of the lamp. */
	protected final void reportNow(ServerLevel level, MachineStatus newStatus, int value) {
		candidateStatus = newStatus;
		candidateAge = STATUS_DELAY;
		report(newStatus, value);
		syncVisual(level);
	}

	private void ejectItems(ServerLevel level) {
		if (items.isEmpty()) {
			return;
		}
		for (Direction side : Direction.values()) {
			BlockPos wall = facePos(side);
			if (wall != null && kind != MachineKind.BATTERY && face(side) == FaceMode.OUTPUT && hasOutput()) {
				Storage<ItemVariant> own = ItemStorage.SIDED.find(level, worldPosition, getBlockState(), this, side);
				Storage<ItemVariant> target = Cluster.isPresent(level, wall.relative(side)) ? ItemStorage.SIDED.find(level, wall.relative(side), side.getOpposite()) : null;
				if (own != null && target != null) {
					StorageUtil.move(own, target, variant -> true, 16, null);
				}
			}
		}
	}

	private boolean hasOutput() {
		for (int slot = 0; slot < items.size(); slot++) {
			if (kind.slots().get(slot).role() == SlotSpec.Role.OUTPUT && !items.get(slot).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Feeds the machines touching this one. Cables are left out: they come and take energy by themselves. */
	private void pushEnergy(ServerLevel level) {
		if (maxExtract() == 0 || energy.amount() == 0 || membership.exposed == 0) {
			return;
		}
		for (Direction side : Direction.values()) {
			if ((membership.exposed & 1 << side.ordinal()) == 0) {
				continue;
			}
			FaceMode mode = faces.packed() == FaceLayout.OPEN.packed() ? FaceMode.OPEN : face(side);
			if (!givesEnergy(mode)) {
				continue;
			}
			BlockApiCache<EnergyStorage, Direction> cache = energyNeighbours[side.ordinal()];
			if (cache == null) {
				cache = BlockApiCache.create(EnergyStorage.SIDED, level, worldPosition.relative(side));
				energyNeighbours[side.ordinal()] = cache;
			}
			EnergyStorage target = cache.find(side.getOpposite());
			if (target == null || !target.supportsInsertion() || level.getBlockState(cache.getPos()).is(ModBlocks.ENERGY_CABLE)) {
				continue;
			}
			// Two storages must not play ping-pong: pushing into one needs an explicit output side.
			if (target.supportsExtraction() && kind == MachineKind.BATTERY && mode != FaceMode.OUTPUT) {
				continue;
			}
			EnergyStorageUtil.move(sideEnergy[side.ordinal()], target, maxExtract(), null);
		}
	}

	private void updateComparator(ServerLevel level) {
		int signal = comparatorSignal();
		if (signal != comparatorSignal) {
			comparatorSignal = signal;
			comparatorChanged(level);
		}
	}

	protected void comparatorChanged(ServerLevel level) {
		level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
	}

	public int comparatorSignal() {
		if (membership.bank != null) {
			return membership.bank.amount() == 0 ? 0 : 1 + (int) (membership.bank.ratio() * 14);
		}
		if (kind == MachineKind.FLUID_TANK) {
			return tanks.getFirst().amount == 0 ? 0 : 1 + (int) (tanks.getFirst().ratio() * 14);
		}
		if (items.isEmpty() && kind.maxExtract() == 0) {
			return 0;
		}
		if (kind == MachineKind.BATTERY || kind == MachineKind.FIREBOX_GENERATOR) {
			return energy.amount() == 0 ? 0 : 1 + (int) (energy.ratio() * 14);
		}
		return AbstractContainerMenu.getRedstoneSignalFromContainer(this);
	}

	/** Lights a star of the Observatory for the players who can see the machine. */
	protected final void celebrate(ServerLevel level, String event) {
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(worldPosition, EVENT_RANGE)) {
				ModCriteria.MACHINE_EVENT.trigger(player, event);
			}
		}
	}

	// ---- Modules

	/** How the installed modules change the machine. */
	public record Modifiers(float speed, float energyUse, boolean silent) {
		static final Modifiers NONE = new Modifiers(1, 1, false);
	}

	private int count(UpgradeType type) {
		int count = 0;
		for (ItemStack stack : modules) {
			if (stack.getItem() instanceof ModuleItem module && module.type() == type) {
				count++;
			}
		}
		return count;
	}

	private void applyModules() {
		int speed = count(UpgradeType.SPEED);
		modifiers = new Modifiers(1 + 0.5F * speed, (1 + 0.8F * speed) * (float) Math.pow(0.8, count(UpgradeType.EFFICIENCY)), count(UpgradeType.SILENCE) > 0);
		energy.setCapacity(kind.capacity() * (1 + count(UpgradeType.CAPACITY)));
		tanks.forEach(tank -> tank.setMultiplier(1 + count(UpgradeType.CAPACITY)));
		if (membership.bank != null) {
			membership.bank.changed = true;
		}
	}

	// ---- Sides

	public FaceLayout faces() {
		return faces;
	}

	public FaceMode face(Direction side) {
		return faces.get(RelativeSide.of(getBlockState().getValue(MachineBlock.FACING), side));
	}

	/** The same as asking for the mode of a side, but free for those that nobody ever tuned: a big group asks thousands of times. */
	final boolean isOpen(Direction side) {
		return faces.packed() == FaceLayout.OPEN.packed() || face(side) == FaceMode.OPEN;
	}

	public void setFaces(FaceLayout layout) {
		FaceLayout adapted = layout.adaptedTo(kind);
		if (!adapted.equals(faces)) {
			faces = adapted;
			setChanged();
			if (level != null) {
				Banks.changed(this);
				sidesChanged(level);
			}
		}
	}

	private boolean takesEnergy(FaceMode mode) {
		return kind.maxInsert() > 0 && (mode.energy() || kind == MachineKind.BATTERY && mode == FaceMode.INPUT);
	}

	/** What each side may give in a tick. */
	protected long maxExtract() {
		return kind.maxExtract();
	}

	private boolean givesEnergy(FaceMode mode) {
		return maxExtract() > 0 && (mode.energy() || kind == MachineKind.BATTERY && mode == FaceMode.OUTPUT);
	}

	/** The energy seen from a side, or null when this side has nothing to do with energy. */
	public @Nullable EnergyStorage energyFrom(@Nullable Direction side) {
		if (side == null) {
			return null;
		}
		FaceMode mode = face(side);
		return takesEnergy(mode) || givesEnergy(mode) ? sideEnergy[side.ordinal()] : null;
	}

	private final class SideEnergy implements EnergyStorage {
		private final Direction side;

		private SideEnergy(Direction side) {
			this.side = side;
		}

		@Override
		public boolean supportsInsertion() {
			return !isRemoved() && takesEnergy(face(side));
		}

		@Override
		public long insert(long maxAmount, TransactionContext transaction) {
			if (!supportsInsertion()) {
				return 0;
			}
			return membership.bank == null ? energy.insert(maxAmount, kind.maxInsert(), transaction) : membership.bank.insertEnergy(Math.min(maxAmount, kind.maxInsert()), transaction);
		}

		@Override
		public boolean supportsExtraction() {
			return !isRemoved() && givesEnergy(face(side));
		}

		@Override
		public long extract(long maxAmount, TransactionContext transaction) {
			if (!supportsExtraction()) {
				return 0;
			}
			return membership.bank == null ? energy.extract(maxAmount, maxExtract(), transaction) : membership.bank.extractEnergy(Math.min(maxAmount, maxExtract()), transaction);
		}

		@Override
		public long getAmount() {
			return membership.bank == null ? energy.amount() : membership.bank.amountNow();
		}

		@Override
		public long getCapacity() {
			return membership.bank == null ? energy.capacity() : membership.bank.capacityNow();
		}
	}

	// ---- Fluids

	/** The tanks seen from a side: what may enter goes to the inputs, what may leave comes from the outputs. */
	public @Nullable Storage<FluidVariant> fluidsFrom(@Nullable Direction side) {
		if (side == null || tanks.isEmpty()) {
			return null;
		}
		FaceMode mode = face(side);
		return mode.insertsFluids() || mode.extractsFluids() ? sideFluids[side.ordinal()] : null;
	}

	private Storage<FluidVariant> sideFluids(Direction side) {
		List<Storage<FluidVariant>> parts = new ArrayList<>();
		for (MachineTank tank : tanks) {
			TankSpec.Role role = tank.spec().role();
			parts.add(new FilteringStorage<>(kind == MachineKind.FLUID_TANK ? new Bank.Tank(this, tank) : tank) {
				@Override
				protected boolean canInsert(FluidVariant fluid) {
					return !isRemoved() && role != TankSpec.Role.OUTPUT && face(side).insertsFluids() && takesFluids();
				}

				@Override
				protected boolean canExtract(FluidVariant fluid) {
					return !isRemoved() && role != TankSpec.Role.INPUT && face(side).extractsFluids();
				}

				@Override
				public boolean supportsInsertion() {
					return canInsert(FluidVariant.blank());
				}

				@Override
				public boolean supportsExtraction() {
					return canExtract(FluidVariant.blank());
				}
			});
		}
		return new CombinedStorage<>(parts);
	}

	public List<MachineTank> tanks() {
		return tanks;
	}

	// ---- Items

	/** Shares a stack with the empty lanes, so that a hopper on one side is enough to feed them all. Lanes are the first slots. */
	protected final void spreadInputs(int lanes) {
		for (int empty = 0; empty < lanes; empty++) {
			if (!getItem(empty).isEmpty()) {
				continue;
			}
			int fullest = -1;
			for (int slot = 0; slot < lanes; slot++) {
				if (getItem(slot).getCount() > 1 && (fullest < 0 || getItem(slot).getCount() > getItem(fullest).getCount())) {
					fullest = slot;
				}
			}
			if (fullest >= 0) {
				setItem(empty, getItem(fullest).split(getItem(fullest).getCount() / 2));
			}
		}
	}

	protected final boolean canFit(ItemStack result, int slot) {
		ItemStack current = items.get(slot);
		return current.isEmpty() || ItemStack.isSameItemSameComponents(current, result) && current.getCount() + result.getCount() <= getMaxStackSize(current);
	}

	protected final void addTo(int slot, ItemStack result) {
		ItemStack current = items.get(slot);
		if (current.isEmpty()) {
			items.set(slot, result.copy());
		} else {
			current.grow(result.getCount());
		}
	}

	@Override
	public int getContainerSize() {
		return items.size();
	}

	@Override
	public boolean isEmpty() {
		return items.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack removed = ContainerHelper.removeItem(items, slot, count);
		if (!removed.isEmpty()) {
			setChanged();
		}
		return removed;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		items.set(slot, stack);
		stack.limitSize(getMaxStackSize(stack));
		setChanged();
	}

	@Override
	public void clearContent() {
		items.clear();
		setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return kind.slots().get(slot).role() != SlotSpec.Role.OUTPUT && accepts(slot, stack);
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		FaceMode mode = face(side);
		int[] slots = new int[items.size()];
		int count = 0;
		for (int slot = 0; slot < slots.length; slot++) {
			if (kind.slots().get(slot).role() == SlotSpec.Role.OUTPUT ? mode.extractsItems() : mode.insertsItems() || mode.extractsItems()) {
				slots[count++] = slot;
			}
		}
		return java.util.Arrays.copyOf(slots, count);
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return (side == null || face(side).insertsItems()) && canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		if (!face(side).extractsItems()) {
			return false;
		}
		// An empty bucket left by lava is no longer fuel: it may leave like a finished item.
		SlotSpec.Role role = kind.slots().get(slot).role();
		return role == SlotSpec.Role.OUTPUT || role == SlotSpec.Role.FUEL && !accepts(slot, stack);
	}

	/** The normal way for a machine to vanish is through its loot, which already carries the items. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
	}

	/** Whether breaking the machine would lose something if it did not drop itself. */
	public boolean hasSomethingToKeep() {
		return !isEmpty() || !modules.isEmpty() || energy.amount() > 0 || tanks.stream().anyMatch(tank -> tank.amount > 0);
	}

	// ---- Saving

	/** Cheaper than setChanged: energy moves every tick and must not wake the neighbours. */
	protected final void markUnsaved() {
		if (membership.bank != null) {
			membership.bank.changed = true;
		}
		if (level != null) {
			level.blockEntityChanged(worldPosition);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("version", SAVE_VERSION);
		output.putLong("energy", energy.amount());
		output.store("memory", MachineMemory.CODEC, memory());
		ContainerHelper.saveAllItems(output, items);
		if (membership.settled) {
			// With its place: carried somewhere else, it is a newcomer again.
			output.putLong("settled", worldPosition.asLong());
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		var sent = input.read("visual", Visual.CODEC);
		if (sent.isPresent()) {
			receiveVisual(sent.get());
			readMore(input);
			return;
		}
		items.clear();
		ContainerHelper.loadAllItems(input, items);
		input.read("memory", MachineMemory.CODEC).ifPresent(this::remember);
		energy.setAmount(input.getLongOr("energy", 0));
		membership.settled = input.getLongOr("settled", ~worldPosition.asLong()) == worldPosition.asLong();
		Banks.changed(this);
	}

	private MachineMemory memory() {
		List<Float> work = new ArrayList<>();
		boolean busy = false;
		for (float value : saveWork()) {
			work.add(value);
			busy |= value != 0;
		}
		return new MachineMemory(faces, ItemContainerContents.fromItems(modules.getItems()), busy ? work : List.of(),
				tanks.stream().anyMatch(tank -> tank.amount > 0) ? tanks.stream().map(MachineTank::content).toList() : List.of());
	}

	private void remember(MachineMemory memory) {
		faces = memory.faces().adaptedTo(kind);
		NonNullList<ItemStack> loaded = NonNullList.withSize(MachineKind.UPGRADE_SLOTS, ItemStack.EMPTY);
		memory.modules().copyInto(loaded);
		for (int slot = 0; slot < loaded.size(); slot++) {
			modules.getItems().set(slot, loaded.get(slot));
		}
		applyModules();
		float[] work = saveWork();
		for (int index = 0; index < work.length; index++) {
			work[index] = index < memory.work().size() ? memory.work().get(index) : 0;
		}
		loadWork(work);
		for (int index = 0; index < tanks.size(); index++) {
			tanks.get(index).setContent(index < memory.tanks().size() ? memory.tanks().get(index) : MachineTank.Content.EMPTY);
		}
	}

	@Override
	protected void applyImplicitComponents(DataComponentGetter components) {
		super.applyImplicitComponents(components);
		components.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
		remember(components.getOrDefault(ModComponents.MACHINE_MEMORY, MachineMemory.EMPTY));
		energy.setAmount(components.getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L));
		// The cables and pipes around looked at this machine before it got its sides back.
		if (level != null) {
			Banks.changed(this);
			level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
		}
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (!isEmpty()) {
			components.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
		}
		MachineMemory memory = memory();
		if (!memory.equals(MachineMemory.EMPTY)) {
			components.set(ModComponents.MACHINE_MEMORY, memory);
		}
		if (energy.amount() > 0) {
			components.set(EnergyStorage.ENERGY_COMPONENT, energy.amount());
		}
	}

	@Override
	@Deprecated
	public void removeComponentsFromTag(ValueOutput output) {
		output.discard(ContainerHelper.TAG_ITEMS);
		output.discard("memory");
		output.discard("energy");
	}

	// ---- What players see

	private Visual currentVisual() {
		return new Visual(status, statusValue, Math.round(intensity() * 32) / 32F, Math.round(energy.ratio() * 64) / 64F, modifiers.silent(),
				displayedItems().stream().map(stack -> stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1)).toList(),
				tanks.stream().map(tank -> new Visual.Level(tank.variant, Math.round(tank.ratio() * 64) / 64F)).toList(),
				Math.round(detail() * 4) / 4F);
	}

	/** For those that are placed by the hundred: a number that only changes with what is seen, or 0 to look at everything. */
	private long glance() {
		if (membership.bank == null) {
			return 0;
		}
		long seen = 1 + status.ordinal();
		seen = seen * 100_003 + statusValue;
		seen = seen * 67 + Math.round(intensity() * 32);
		seen = seen * 131 + (kind == MachineKind.BATTERY ? 0 : Math.round(tanks.getFirst().ratio() * 64));
		seen = seen * 131 + (kind == MachineKind.BATTERY ? Math.round(energy.ratio() * 64) : tanks.getFirst().variant.hashCode());
		return seen * 131 + Math.round(detail() * 4);
	}

	private void syncVisual(ServerLevel level) {
		long glance = glance();
		if (glance != 0 && glance == lastGlance) {
			return;
		}
		lastGlance = glance;
		Visual now = currentVisual();
		if (!now.equals(sentVisual)) {
			sentVisual = now;
			level.getChunkSource().blockChanged(worldPosition);
		}
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(problemPath(), Protostar.LOGGER)) {
			TagValueOutput output = TagValueOutput.createWithContext(reporter, registries);
			output.store("visual", Visual.CODEC, currentVisual());
			writeMore(output);
			return output.buildResult();
		}
	}

	/** One more thing for the clients around, for the few machines that need it. */
	protected void writeMore(ValueOutput output) {
	}

	protected void readMore(ValueInput input) {
	}

	private void receiveVisual(Visual received) {
		boolean first = visual == Visual.NONE;
		visual = received;
		if (first) {
			shownIntensity = lastShownIntensity = received.intensity();
			shownFill = lastShownFill = received.fill();
		}
	}

	/** Sounds and particles, plugged in by the client: this class must also load on a dedicated server. */
	public static Consumer<MachineBlockEntity> clientEffects = machine -> {
	};

	/** Smooths what the server sends a few times per second, and turns the moving parts. */
	public final void clientTick() {
		lastShownIntensity = shownIntensity;
		lastShownFill = shownFill;
		lastSpin = spin;
		lastShownDetail = shownDetail;
		shownDetail += (visual.detail() - shownDetail) * 0.3F;
		shownIntensity += (visual.intensity() - shownIntensity) * 0.15F;
		shownFill += (visual.fill() - shownFill) * 0.2F;
		spin += shownIntensity;
		if (spin > 10_000) {
			spin -= 10_000;
			lastSpin -= 10_000;
		}
		clientEffects.accept(this);
	}

	public Visual visual() {
		return visual;
	}

	public float shownIntensity(float partialTick) {
		return lastShownIntensity + (shownIntensity - lastShownIntensity) * partialTick;
	}

	public float shownDetail(float partialTick) {
		return lastShownDetail + (shownDetail - lastShownDetail) * partialTick;
	}

	public float shownFill(float partialTick) {
		return lastShownFill + (shownFill - lastShownFill) * partialTick;
	}

	/** Grows faster as the machine speeds up. Meant to be turned into an angle or a cycle. */
	public float spin(float partialTick) {
		return lastSpin + (spin - lastSpin) * partialTick;
	}

	// ---- Interface

	@Override
	public Component getDisplayName() {
		return getBlockState().getBlock().getName();
	}

	@Override
	public MachineMenu.OpenData getScreenOpeningData(ServerPlayer player) {
		return new MachineMenu.OpenData(kind, view(), false);
	}

	@Override
	public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
		return new MachineMenu(containerId, inventory, this);
	}

	/** The interface seen through a tablet: everything can be read and set, but no item can be reached. */
	public void openFromAfar(ServerPlayer player, MachineLink link) {
		player.openMenu(new ExtendedMenuProvider<MachineMenu.OpenData>() {
			@Override
			public MachineMenu.OpenData getScreenOpeningData(ServerPlayer viewer) {
				return new MachineMenu.OpenData(kind, view(), true);
			}

			@Override
			public Component getDisplayName() {
				return MachineBlockEntity.this.getDisplayName();
			}

			@Override
			public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player viewer) {
				return new MachineMenu(containerId, inventory, MachineBlockEntity.this, link);
			}
		});
	}

	public MachineView view() {
		return new MachineView(energy.amount(), energy.capacity(), energyRate(), intensity(), secondaryGauge(), progress(), status, statusValue, faces,
				tanks.stream().map(tank -> new MachineView.TankView(tank.variant, tank.amount, tank.getCapacity())).toList(), dials());
	}

	public MachineKind kind() {
		return kind;
	}

	public SimpleContainer modules() {
		return modules;
	}

	public MachineEnergy energy() {
		return energy;
	}

	public MachineStatus status() {
		return status;
	}

	public void onOutputTaken(ServerPlayer player) {
	}
}
