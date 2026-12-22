package fr.vyral.protostar.machine;

import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.plasma.ChamberPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** Which machine answers for a block: itself, or the core of the multiblock that the block is a part of. */
public final class MachineAccess {
	private MachineAccess() {
	}

	/** For whoever points at a block: any part of a whole multiblock leads to its machine. */
	public static @Nullable MachineBlockEntity at(Level level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
			return machine;
		}
		return level.getBlockState(pos).getBlock() instanceof PartBlock ? PartBlock.machineBehind(level, pos) : null;
	}

	/** For what touches the side of a block: a port only leads to its machine through its outer side. Server only. */
	public static @Nullable MachineBlockEntity through(@Nullable BlockEntity blockEntity, Direction side) {
		if (blockEntity instanceof MachineBlockEntity machine) {
			return machine;
		}
		return blockEntity instanceof ChamberPortBlockEntity port && port.outward() == side ? port.chamber() : null;
	}
}
