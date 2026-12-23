package fr.vyral.protostar.gate;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.Visual;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.PortCore;
import fr.vyral.protostar.multiblock.StructureCheck;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.plasma.ChamberPortBlockEntity;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModSounds;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One end of a passage between two bases. Each end pays for itself, and only opens when the other one is there, whole and
 * fed. Whatever cannot be delivered is refused, for free: see {@link GateCrossing}.
 */
public final class GateCoreBlockEntity extends MachineBlockEntity implements PortCore {
	/** The first slots leave for the other side, the last ones receive. */
	public static final int LANES = 3;
	/** Where it stands, on three dials. */
	public static final int DIAL_PLACE = 0;
	/** To stay open, per tick. */
	public static final long UPKEEP = 40;
	/** From the bottom of the core to the middle of the ball, and its size, in blocks. */
	public static final double HEIGHT = 2.5;
	public static final double RADIUS = 1.3;

	/** Energy runs to the emptier side: at most this much per tick, and one part in twenty is lost on the way. */
	private static final long FLOW = 2_560;
	private static final int FLOW_LOSS = 20;
	private static final int FREIGHT_INTERVAL = 8;
	private static final int WAKING_INTERVAL = 20;
	private static final double WAKING_RANGE = 16;
	private static final int WAKING_RADIUS = 2;
	/** Never left behind: forgotten for three seconds, the other side goes back to sleep. */
	private static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Protostar.id("gate"),
			new TicketType(60, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));

	private final StructureCheck check;
	private boolean whole;
	private boolean knownWhole;
	private boolean redstoneKnown;
	private boolean powered;
	private int clock;
	private int used;
	private @Nullable UUID id;
	/** Whether its name was compared with the list of the gates since it woke up. */
	private boolean settled;
	private boolean open;
	private Signal shownSignal = Signal.OFF;
	private final GateCrossing crossing = new GateCrossing(this);
	private final GateWindow window = new GateWindow(this);

	public GateCoreBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.GATE_CORE, MachineKind.GATE_CORE, pos, state);
		check = new StructureCheck(GateBlueprint.PLAN, pos);
	}

	public static void initialize() {
	}

	// ---- Structure

	@Override
	public Blueprint blueprint() {
		return GateBlueprint.PLAN;
	}

	@Override
	public boolean isWhole() {
		if (level != null && level.isClientSide()) {
			return visual() != Visual.NONE && visual().status() != MachineStatus.INCOMPLETE;
		}
		return whole;
	}

	@Override
	public void partChanged(ServerLevel level, BlockPos pos) {
		if (check.look(level, pos)) {
			applyStructure(level);
		}
	}

	private void applyStructure(ServerLevel level) {
		StructureCheck.Result result = check.result();
		if (result == StructureCheck.Result.COMPLETE && !whole) {
			whole = true;
			ChamberPortBlockEntity.connect(level, this, GateBlueprint.PLAN, status().signal());
			dress(level, worldPosition, open);
			redstoneKnown = false;
			if (!knownWhole) {
				sound(level, ModSounds.CHAMBER_CLOSED, 1, 1.2F);
				celebrate(level, "gate_built");
			}
			knownWhole = true;
			setChanged();
		} else if (result == StructureCheck.Result.BROKEN && (whole || knownWhole)) {
			whole = false;
			knownWhole = false;
			ChamberPortBlockEntity.release(level, worldPosition, GateBlueprint.PLAN);
			setChanged();
		}
	}

	/** Turns the claws towards the middle, and lights them when there is something between them. The core may already be gone. */
	static void dress(ServerLevel level, BlockPos core, boolean open) {
		for (Blueprint.Cell cell : GateBlueprint.PLAN.cells()) {
			BlockPos pos = core.offset(cell.offset());
			if (cell.part() == GateBlueprint.CLAW && Cluster.isPresent(level, pos) && level.getBlockState(pos).getBlock() instanceof GateClawBlock) {
				BlockState now = level.getBlockState(pos);
				BlockState wanted = now.setValue(GateClawBlock.FACING, GateClawBlock.corner(cell.offset())).setValue(GateClawBlock.OPEN, open);
				if (now != wanted) {
					level.setBlock(pos, wanted, Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** What leaves the gate leaves through its ports. Nothing goes through its plate, nor under it. */
	@Override
	protected @Nullable BlockPos facePos(Direction side) {
		return whole && side.getAxis().isHorizontal() ? worldPosition.relative(side, 2) : null;
	}

	@Override
	protected void sidesChanged(net.minecraft.world.level.Level level) {
		super.sidesChanged(level);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos port = worldPosition.relative(side, 2);
			if (level.isLoaded(port) && level.getBlockState(port).getBlock() instanceof ChamberPortBlock block) {
				level.updateNeighborsAt(port, block);
			}
		}
	}

	@Override
	protected void comparatorChanged(ServerLevel level) {
		super.comparatorChanged(level);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos port = worldPosition.relative(side, 2);
			if (level.isLoaded(port)) {
				level.updateNeighbourForOutputSignal(port, level.getBlockState(port).getBlock());
			}
		}
	}

	@Override
	public void redstoneChanged() {
		redstoneKnown = false;
	}

	private boolean stoppedByRedstone(ServerLevel level) {
		// The core stands on the ground: a wire under it is not told to it by the ports.
		if (!redstoneKnown || clock % WAKING_INTERVAL == 0) {
			redstoneKnown = true;
			powered = level.hasNeighborSignal(worldPosition);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos port = worldPosition.relative(side, 2);
				powered |= Cluster.isPresent(level, port) && level.hasNeighborSignal(port);
			}
		}
		return powered;
	}

	// ---- Who it is

	/** Its name in the list of the gates, or null while it has just been put down. */
	public @Nullable UUID id() {
		return settled ? id : null;
	}

	private GlobalPos here(ServerLevel level) {
		return GlobalPos.of(level.dimension(), worldPosition);
	}

	/** Lets go of the other gate. The thread comes back to whoever cut it. */
	public boolean cut(ServerLevel level) {
		if (!settled || id == null || !GateIndex.of(level.getServer()).cut(id)) {
			return false;
		}
		close(level);
		sound(level, ModSounds.GATE_THREAD, 1, 0.6F);
		return true;
	}

	/** The middle of the ball. */
	public static Vec3 middle(BlockPos core) {
		return new Vec3(core.getX() + 0.5, core.getY() + HEIGHT, core.getZ() + 0.5);
	}

	public Vec3 middle() {
		return middle(worldPosition);
	}

	public boolean isOpen() {
		return open;
	}

	GateWindow window() {
		return window;
	}

	// ---- Work

	private record Refusal(MachineStatus reason, int value) {
	}

	@Override
	protected void work(ServerLevel level) {
		clock++;
		used = 0;
		if (whole && status().signal() != shownSignal) {
			shownSignal = status().signal();
			ChamberPortBlockEntity.show(level, worldPosition, GateBlueprint.PLAN, shownSignal);
		}
		if (check.tick(level)) {
			applyStructure(level);
		}
		GateIndex index = GateIndex.of(level.getServer());
		if (!settled) {
			UUID settledId = index.settle(level.getServer(), id, here(level));
			settled = true;
			if (!settledId.equals(id)) {
				id = settledId;
				setChanged();
			}
		}
		GateIndex.Gate partner = index.partner(id);
		GateCoreBlockEntity other = null;
		Refusal refusal;
		if (!whole) {
			refusal = new Refusal(MachineStatus.INCOMPLETE, check.missing());
		} else if (partner == null) {
			refusal = new Refusal(MachineStatus.GATE_ALONE, 0);
		} else if (stoppedByRedstone(level)) {
			refusal = new Refusal(MachineStatus.GATE_CLOSED, 0);
		} else if (partner.place().isEmpty()) {
			refusal = new Refusal(MachineStatus.GATE_CARRIED, 0);
		} else {
			ServerLevel there = level.getServer().getLevel(partner.place().get().dimension());
			BlockPos place = partner.place().get().pos();
			boolean near = somebodyNear(level);
			if (there != null && near && clock % WAKING_INTERVAL == 0) {
				there.getChunkSource().addTicketWithRadius(TICKET, ChunkPos.containing(place), WAKING_RADIUS);
			}
			// Never woken up by this question: only the ticket above does it, and only for somebody who is really there.
			if (there == null || !Cluster.isPresent(there, place) || !there.isPositionEntityTicking(place)) {
				refusal = new Refusal(MachineStatus.GATE_ASLEEP, 0);
			} else if (!(there.getBlockEntity(place) instanceof GateCoreBlockEntity found) || !partner.id().equals(found.id())) {
				refusal = new Refusal(MachineStatus.GATE_BROKEN, 0);
			} else {
				share(found);
				other = found;
				refusal = refusal(found, there);
			}
		}
		if (refusal != null || other == null) {
			boolean shut = open;
			close(level);
			if (shut) {
				// Whoever was about to walk in wants to know why at once.
				reportNow(level, refusal.reason, refusal.value);
			} else {
				report(refusal.reason, refusal.value);
			}
			return;
		}
		used = (int) energy.consume(UPKEEP);
		markUnsaved();
		int away = other.getLevel() == level ? (int) Math.ceil(Math.sqrt(other.getBlockPos().distSqr(worldPosition))) : 0;
		if (!open) {
			setOpen(level, true);
			reportNow(level, MachineStatus.GATE_OPEN, away);
			sound(level, ModSounds.GATE_OPENS, 1.5F, 1);
			celebrate(level, "gate_opened");
		}
		ServerLevel there = (ServerLevel) other.getLevel();
		crossing.tick(level, other, there);
		if (clock % FREIGHT_INTERVAL == 0) {
			sendParcel(level, other);
		}
		window.tick(level, there, other.middle());
		report(MachineStatus.GATE_OPEN, away);
	}

	/** Why it stays shut although both ends are awake, or null. Both ends find the same answer. */
	private @Nullable Refusal refusal(GateCoreBlockEntity other, ServerLevel there) {
		if (!other.whole) {
			return new Refusal(MachineStatus.GATE_BROKEN, 0);
		}
		if (other.stoppedByRedstone(there)) {
			return new Refusal(MachineStatus.GATE_CLOSED, 0);
		}
		long least = Math.min(energy.amount(), other.energy.amount());
		// A little more is asked to open than to stay open: it never flickers.
		long wanted = open ? UPKEEP : UPKEEP * 100;
		return least < wanted ? new Refusal(MachineStatus.GATE_HUNGRY, (int) (wanted - least)) : null;
	}

	private boolean somebodyNear(ServerLevel level) {
		return level.players().stream().anyMatch(player -> !player.isSpectator() && player.position().closerThan(middle(), WAKING_RANGE));
	}

	/** The fuller one gives. One that has just been built is fed by the other. */
	private void share(GateCoreBlockEntity other) {
		long more = energy.amount() - other.energy.amount();
		if (!whole || !other.whole || more < 2 * FLOW_LOSS) {
			return;
		}
		long sent = energy.consume(Math.min(FLOW, more / 2));
		other.energy.setAmount(Math.min(other.energy.capacity(), other.energy.amount() + sent - Math.ceilDiv(sent, (long) FLOW_LOSS)));
		other.markUnsaved();
		markUnsaved();
	}

	/** One stack at a time, taken here and put there in the same instant: it never is in between. */
	private void sendParcel(ServerLevel level, GateCoreBlockEntity other) {
		for (int lane = 0; lane < LANES; lane++) {
			ItemStack stack = getItem(lane);
			if (stack.isEmpty()) {
				continue;
			}
			for (int slot = LANES; slot < LANES * 2; slot++) {
				ItemStack waiting = other.getItem(slot);
				int room = waiting.isEmpty() ? stack.getMaxStackSize() : ItemStack.isSameItemSameComponents(waiting, stack) ? waiting.getMaxStackSize() - waiting.getCount() : 0;
				int moved = Math.min(room, stack.getCount());
				if (moved > 0) {
					other.addTo(slot, removeItem(lane, moved));
					other.setChanged();
					setChanged();
					celebrate(level, "gate_freight");
					return;
				}
			}
		}
	}

	private void close(ServerLevel level) {
		if (open) {
			setOpen(level, false);
			sound(level, ModSounds.GATE_CLOSES, 1.2F, 1);
			crossing.forget();
			window.forget();
		}
	}

	private void setOpen(ServerLevel level, boolean now) {
		open = now;
		BlockState state = getBlockState();
		if (state.hasProperty(GateCoreBlock.OPEN) && level.getBlockState(worldPosition).is(state.getBlock())) {
			level.setBlock(worldPosition, state.setValue(GateCoreBlock.OPEN, now), Block.UPDATE_CLIENTS);
		}
		dress(level, worldPosition, now);
		setChanged();
	}

	/** Pays for something that is about to cross. @return false, and nothing is taken, when there is not enough */
	boolean pay(long price) {
		if (energy.amount() < price + UPKEEP) {
			return false;
		}
		energy.consume(price);
		setChanged();
		return true;
	}

	void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, middle().x, middle().y, middle().z, sound, SoundSource.BLOCKS, volume * (modifiers.silent() ? 0.3F : 1), pitch);
	}

	/** Taken away on purpose, whatever the way: the other gate must know that this one is in a bag. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		lifted();
	}

	/** Its core leaves this place, broken or carried away: the list of the gates must stop believing in it. */
	public void lifted() {
		if (level instanceof ServerLevel serverLevel && settled && id != null) {
			GateIndex.of(serverLevel.getServer()).lift(id, here(serverLevel));
		}
	}

	// ---- What is shown and saved

	@Override
	public Component getDisplayName() {
		return Component.translatable("container.protostar.gate_core");
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return slot < LANES;
	}

	@Override
	protected float intensity() {
		return open ? 1 : 0;
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return -used;
	}

	/** Where it stands: the interface looks for what is seen in it. */
	@Override
	protected int[] dials() {
		return new int[] {worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()};
	}

	@Override
	public int comparatorSignal() {
		return open ? 15 : 0;
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("whole", knownWhole);
		output.storeNullable("gate", UUIDUtil.CODEC, id);
		window.save(output);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		knownWhole = input.getBooleanOr("whole", false);
		id = input.read("gate", UUIDUtil.CODEC).orElse(null);
		settled = false;
		window.load(input);
	}

	@Override
	protected void applyImplicitComponents(DataComponentGetter components) {
		super.applyImplicitComponents(components);
		id = components.get(ModComponents.GATE);
		settled = false;
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		// Without a thread there is nothing to remember: two free cores are the same item.
		if (id != null && level instanceof ServerLevel serverLevel && GateIndex.of(serverLevel.getServer()).partner(id) != null) {
			components.set(ModComponents.GATE, id);
		}
	}

	@Override
	@Deprecated
	public void removeComponentsFromTag(ValueOutput output) {
		super.removeComponentsFromTag(output);
		output.discard("gate");
	}
}
