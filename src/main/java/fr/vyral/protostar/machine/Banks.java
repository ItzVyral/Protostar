package fr.vyral.protostar.machine;

import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModSounds;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

/**
 * The banks of a level. They are only built again when a block appears, leaves, or changes one of its sides, or when an empty one gets
 * its first drop. What sleeps in an unloaded chunk is not there: nothing moves from it or to it.
 */
public final class Banks {
	/** Shares are made equal this often, when something moved. */
	private static final int LEVELLING_INTERVAL = 4;
	private static final Direction[] SIDES = Direction.values();
	private static final Map<ServerLevel, Banks> BY_LEVEL = new IdentityHashMap<>();
	/** Grows each time a group changes: the networks around then look again at who is who. */
	private static int version;

	/** What a block knows of its bank. */
	static final class Membership {
		@Nullable Bank bank;
		/** Already sorted out once. An empty tank that stood apart then stays apart: running dry must not give it to its neighbour. */
		boolean settled;
		/** The sides that look at something else than its own group, one bit for each. */
		int exposed = 63;
		/** To greet it with a click and a bit of light. */
		boolean justPlaced;
		/** What its bank held when it was last seen, for those that were empty at the top of it. */
		FluidVariant lastFluid = FluidVariant.blank();
	}

	private final ServerLevel level;
	private final Long2ObjectOpenHashMap<MachineBlockEntity> known = new Long2ObjectOpenHashMap<>();
	private final Set<Bank> banks = new LinkedHashSet<>();
	private final Set<MachineBlockEntity> orphans = new LinkedHashSet<>();

	private Banks(ServerLevel level) {
		this.level = level;
	}

	public static void initialize() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> appeared(level, blockEntity));
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> left(level, blockEntity));
		// The game no longer saves a chunk that is not fully loaded: its blocks must be left alone, like those of the networks.
		ServerChunkEvents.FULL_CHUNK_STATUS_CHANGE.register((level, chunk, before, now) -> {
			boolean awake = now.isOrAfter(FullChunkStatus.FULL);
			if (chunk == null || awake == before.isOrAfter(FullChunkStatus.FULL)) {
				return;
			}
			for (BlockEntity blockEntity : List.copyOf(chunk.getBlockEntities().values())) {
				if (awake) {
					appeared(level, blockEntity);
				} else {
					left(level, blockEntity);
				}
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Banks banks = BY_LEVEL.get(level);
			if (banks != null) {
				banks.tick();
			}
		});
		ServerLevelEvents.UNLOAD.register((server, level) -> BY_LEVEL.remove(level));
	}

	static boolean joins(MachineKind kind) {
		return kind == MachineKind.BATTERY || kind == MachineKind.FLUID_TANK;
	}

	static void appeared(ServerLevel level, BlockEntity blockEntity) {
		if (blockEntity instanceof MachineBlockEntity machine && joins(machine.kind())) {
			Banks banks = BY_LEVEL.computeIfAbsent(level, Banks::new);
			if (banks.known.put(machine.getBlockPos().asLong(), machine) != machine) {
				banks.orphans.add(machine);
			}
		}
	}

	static void left(ServerLevel level, BlockEntity blockEntity) {
		if (blockEntity instanceof MachineBlockEntity machine && joins(machine.kind())) {
			Banks banks = BY_LEVEL.get(level);
			if (banks != null && banks.known.remove(machine.getBlockPos().asLong(), machine)) {
				banks.dissolve(machine.membership().bank);
				banks.orphans.remove(machine);
			}
		}
	}

	/** One of its sides, or its content, is no longer what it was when the groups were made. */
	static void changed(MachineBlockEntity machine) {
		if (machine.getLevel() instanceof ServerLevel level && BY_LEVEL.get(level) instanceof Banks banks && banks.known.get(machine.getBlockPos().asLong()) == machine) {
			banks.dissolve(machine.membership().bank);
			banks.orphans.add(machine);
			for (Direction side : Direction.values()) {
				MachineBlockEntity beside = banks.known.get(machine.getBlockPos().relative(side).asLong());
				if (beside != null) {
					banks.dissolve(beside.membership().bank);
					banks.orphans.add(beside);
				}
			}
		}
	}

	/** For the tests, which measure one step at a time. */
	static void adoptNow(ServerLevel level) {
		BY_LEVEL.get(level).adopt();
	}

	static void levelNow(ServerLevel level) {
		for (Bank bank : BY_LEVEL.get(level).banks) {
			if (bank.changed) {
				bank.level();
			}
		}
	}

	public static int version() {
		return version;
	}

	/** The place by which the networks know what stands there: the same one for a whole bank. */
	public static BlockPos owner(ServerLevel level, BlockPos pos) {
		// Asking for a block entity would load a chunk that sleeps.
		return Cluster.isPresent(level, pos) && level.getBlockEntity(pos) instanceof MachineBlockEntity machine && machine.membership().bank != null ? machine.membership().bank.anchor() : pos;
	}

	/** Everybody goes back to standing alone, with what they hold. The groups are made again at the end of the tick. */
	private void dissolve(@Nullable Bank bank) {
		if (bank == null) {
			return;
		}
		banks.remove(bank);
		version++;
		for (MachineBlockEntity member : bank.members) {
			member.membership().bank = null;
			member.membership().lastFluid = bank.fluid;
			if (known.get(member.getBlockPos().asLong()) == member) {
				orphans.add(member);
			}
		}
	}

	private void tick() {
		if (!orphans.isEmpty()) {
			adopt();
		}
		boolean time = level.getGameTime() % LEVELLING_INTERVAL == 0;
		List<Bank> filled = null;
		for (Bank bank : banks) {
			if (!bank.changed) {
				continue;
			}
			if (bank.kind == MachineKind.FLUID_TANK) {
				FluidVariant now = bank.fluidNow();
				if (!now.isBlank() && !now.equals(bank.fluid)) {
					(filled == null ? filled = new ArrayList<>() : filled).add(bank);
					continue;
				}
				bank.fluid = now;
			}
			if (time) {
				bank.level();
			}
		}
		if (filled != null) {
			// Their first drop: they may now join those who hold the same.
			for (Bank bank : filled) {
				if (banks.contains(bank)) {
					bank.fluid = bank.fluidNow();
					if (touchesTheSame(bank)) {
						dissolve(bank);
					} else {
						bank.level();
					}
				}
			}
			if (!orphans.isEmpty()) {
				adopt();
			}
		}
	}

	private boolean touchesTheSame(Bank bank) {
		for (MachineBlockEntity member : bank.members) {
			for (Direction side : Direction.values()) {
				MachineBlockEntity beside = known.get(member.getBlockPos().relative(side).asLong());
				if (beside != null && beside.membership().bank != bank && linked(member, beside, side, bank.fluid, fluidOf(beside))) {
					return true;
				}
			}
		}
		return false;
	}

	/** What a block and those it was with hold, even when it is empty itself. */
	private static FluidVariant fluidOf(MachineBlockEntity machine) {
		if (machine.kind() != MachineKind.FLUID_TANK) {
			return FluidVariant.blank();
		}
		Membership membership = machine.membership();
		return machine.tanks.getFirst().amount > 0 ? machine.tanks.getFirst().variant : membership.bank != null ? membership.bank.fluid : membership.lastFluid;
	}

	/** Whether two neighbours are one: both sides open, and nothing that would mix. */
	private static boolean linked(MachineBlockEntity one, MachineBlockEntity other, Direction side, FluidVariant first, FluidVariant second) {
		if (one.kind() != other.kind() || !one.isOpen(side) || !other.isOpen(side.getOpposite())) {
			return false;
		}
		if (one.kind() == MachineKind.BATTERY || !first.isBlank() && first.equals(second)) {
			return true;
		}
		if (!first.isBlank() && !second.isBlank()) {
			return false;
		}
		return !one.membership().settled || !other.membership().settled || BankBlock.isJoined(one.getBlockState(), side);
	}

	static boolean mayMix(MachineBlockEntity one, MachineBlockEntity other) {
		return one.kind() == other.kind() && !mix(one.membership().bank == null ? fluidOf(one) : one.membership().bank.fluidOrNone(), other.membership().bank == null ? fluidOf(other) : other.membership().bank.fluidOrNone());
	}

	private static boolean mix(FluidVariant one, FluidVariant other) {
		return !one.isBlank() && !other.isBlank() && !one.equals(other);
	}

	/** Makes groups of those that stand alone, starting with those that hold something, and joins them to the groups that they touch. */
	private void adopt() {
		version++;
		List<MachineBlockEntity> waiting = new ArrayList<>(orphans);
		waiting.sort(Comparator.<MachineBlockEntity>comparingInt(machine -> machine.hasShare() ? 0 : 1).thenComparing(MachineBlockEntity::getBlockPos));
		List<MachineBlockEntity> adopted = new ArrayList<>(waiting);
		for (MachineBlockEntity start : waiting) {
			if (!orphans.remove(start)) {
				continue;
			}
			Bank bank = new Bank(start.kind());
			bank.fluid = fluidOf(start);
			bank.members.add(start);
			Set<Bank> touched = new LinkedHashSet<>();
			for (int index = 0; index < bank.members.size(); index++) {
				MachineBlockEntity member = bank.members.get(index);
				long place = member.getBlockPos().asLong();
				for (Direction side : SIDES) {
					MachineBlockEntity beside = known.get(BlockPos.offset(place, side));
					if (beside == null || beside.membership().bank == bank || beside.membership().bank == null && !orphans.contains(beside)) {
						continue;
					}
					FluidVariant other = fluidOf(beside);
					if (!linked(member, beside, side, bank.fluid, other)) {
						continue;
					}
					if (beside.membership().bank != null) {
						touched.add(beside.membership().bank);
					} else if (bank.members.size() < Bank.MOST) {
						orphans.remove(beside);
						bank.members.add(beside);
						bank.fluid = bank.fluid.isBlank() ? other : bank.fluid;
					} else {
						bank.limited = true;
					}
				}
			}
			settle(bank, touched);
		}
		Set<MachineBlockEntity> seen = new HashSet<>(adopted);
		for (MachineBlockEntity machine : adopted) {
			long place = machine.getBlockPos().asLong();
			for (Direction side : SIDES) {
				MachineBlockEntity beside = known.get(BlockPos.offset(place, side));
				if (beside != null) {
					seen.add(beside);
				}
			}
		}
		seen.forEach(this::showSides);
		adopted.forEach(this::greet);
	}

	/** Joins a new group to those that it touches, the biggest first, for as long as there is room. */
	private void settle(Bank bank, Collection<Bank> touched) {
		Bank home = bank;
		List<Bank> biggest = new ArrayList<>(touched);
		biggest.sort(Comparator.comparingInt(Bank::size).reversed());
		for (Bank other : biggest) {
			if (mix(home.fluid, other.fluid)) {
				continue;
			}
			if (home.size() + other.size() > Bank.MOST) {
				home.limited = true;
				continue;
			}
			Bank small = home.size() > other.size() ? other : home;
			Bank big = small == home ? other : home;
			big.members.addAll(small.members);
			big.fluid = big.fluid.isBlank() ? small.fluid : big.fluid;
			big.limited |= small.limited;
			big.follow(small);
			banks.remove(small);
			home = big;
		}
		banks.add(home);
		home.sort();
		for (MachineBlockEntity member : home.members) {
			member.membership().bank = home;
			member.membership().settled = true;
		}
		if (home.kind == MachineKind.FLUID_TANK) {
			// What was remembered may be gone.
			home.fluid = home.fluidNow();
		}
		home.level();
	}

	/** Opens the frame towards the members of the same bank. A neighbour that sleeps keeps the look that it had. */
	private void showSides(MachineBlockEntity machine) {
		BlockState state = machine.getBlockState();
		BlockState shown = state;
		Bank bank = machine.membership().bank;
		int exposed = 0;
		for (Direction side : SIDES) {
			BooleanProperty property = BankBlock.JOINED.get(side);
			MachineBlockEntity beside = known.get(BlockPos.offset(machine.getBlockPos().asLong(), side));
			boolean joined = beside != null && bank != null && beside.membership().bank == bank && machine.isOpen(side) && beside.isOpen(side.getOpposite());
			if (beside == null && state.getValue(property) && !Cluster.isPresent(level, machine.getBlockPos().relative(side))) {
				joined = true;
			}
			exposed |= joined ? 0 : 1 << side.ordinal();
			if (state.getValue(property) != joined) {
				shown = shown.setValue(property, joined);
			}
		}
		machine.membership().exposed = exposed;
		if (shown != state) {
			level.setBlock(machine.getBlockPos(), shown, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/** A click, and a run of light along each side that has just opened. */
	private void greet(MachineBlockEntity machine) {
		Membership membership = machine.membership();
		if (!membership.justPlaced) {
			return;
		}
		membership.justPlaced = false;
		if (membership.bank == null || membership.bank.size() < 2) {
			return;
		}
		BlockPos pos = machine.getBlockPos();
		level.playSound(null, pos, ModSounds.BANK_JOINED, SoundSource.BLOCKS, 0.8F, 1);
		for (Direction side : Direction.values()) {
			if (!BankBlock.isJoined(machine.getBlockState(), side)) {
				continue;
			}
			for (int spark = 0; spark < 16; spark++) {
				double angle = Math.PI * 2 * spark / 16;
				double reach = 0.52 / Math.max(Math.abs(Math.cos(angle)), Math.abs(Math.sin(angle)));
				double u = Math.cos(angle) * reach;
				double v = Math.sin(angle) * reach;
				double x = pos.getX() + 0.5 + side.getStepX() * 0.5 + (side.getAxis() == Direction.Axis.X ? 0 : u);
				double y = pos.getY() + 0.5 + side.getStepY() * 0.5 + (side.getAxis() == Direction.Axis.Y ? 0 : v);
				double z = pos.getZ() + 0.5 + side.getStepZ() * 0.5 + (side.getAxis() == Direction.Axis.Z ? 0 : side.getAxis() == Direction.Axis.X ? u : v);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 1, 0, 0, 0, 0);
			}
		}
	}
}
