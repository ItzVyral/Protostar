package fr.vyral.protostar.rail;

import fr.vyral.protostar.machine.FaceMode;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.machine.MachineAccess;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.RelativeSide;
import fr.vyral.protostar.machine.SlotSpec;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Four rods between magnetic hoops, and items gliding in the middle. Links to other rails, fills chests, serves machines. */
public class RailBlock extends Block implements EntityBlock {
	public static final Map<Direction, EnumProperty<RailSide>> SIDES = new EnumMap<>(Direction.class);

	static {
		for (Direction side : Direction.values()) {
			SIDES.put(side, EnumProperty.create(side.getSerializedName(), RailSide.class));
		}
	}

	/** One shape for each set of connected sides. */
	private final VoxelShape[] shapes = new VoxelShape[64];

	/** @param core half the width of the middle, in pixels */
	public RailBlock(double core, BlockBehaviour.Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any();
		for (EnumProperty<RailSide> side : SIDES.values()) {
			state = state.setValue(side, RailSide.NONE);
		}
		registerDefaultState(state);
		Map<Direction, VoxelShape> arms = Shapes.rotateAll(Block.box(4, 4, 0, 12, 12, 8));
		for (int mask = 0; mask < shapes.length; mask++) {
			VoxelShape shape = Block.box(8 - core, 8 - core, 8 - core, 8 + core, 8 + core, 8 + core);
			for (Direction side : Direction.values()) {
				if ((mask & 1 << side.ordinal()) != 0) {
					shape = Shapes.or(shape, arms.get(side));
				}
			}
			shapes[mask] = shape;
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		SIDES.values().forEach(builder::add);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int mask = 0;
		for (Direction side : Direction.values()) {
			if (state.getValue(SIDES.get(side)) != RailSide.NONE) {
				mask |= 1 << side.ordinal();
			}
		}
		return shapes[mask];
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		BlockState turned = state;
		for (Direction side : Direction.values()) {
			turned = turned.setValue(SIDES.get(rotation.rotate(side)), state.getValue(SIDES.get(side)));
		}
		return turned;
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		BlockState mirrored = state;
		for (Direction side : Direction.values()) {
			mirrored = mirrored.setValue(SIDES.get(mirror.mirror(side)), state.getValue(SIDES.get(side)));
		}
		return mirrored;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new RailBlockEntity(pos, state);
	}

	// ---- Connections

	private static RailBlockEntity.Setting setting(Level level, BlockPos pos, Direction side) {
		return level.getBlockEntity(pos) instanceof RailBlockEntity rail ? rail.setting(side) : RailBlockEntity.Setting.AUTO;
	}

	/** What a side does, from its neighbour and from what the player chose. */
	private static RailSide connection(Level level, BlockPos pos, Direction side) {
		BlockPos neighbourPos = pos.relative(side);
		if (!level.isLoaded(neighbourPos)) {
			return level.getBlockState(pos).getBlock() instanceof RailBlock ? level.getBlockState(pos).getValue(SIDES.get(side)) : RailSide.NONE;
		}
		BlockState neighbour = level.getBlockState(neighbourPos);
		RailBlockEntity.Setting setting = setting(level, pos, side);
		if (neighbour.isAir() || setting == RailBlockEntity.Setting.CLOSED) {
			return RailSide.NONE;
		}
		if (neighbour.getBlock() instanceof RailBlock) {
			return setting(level, neighbourPos, side.getOpposite()) == RailBlockEntity.Setting.CLOSED ? RailSide.NONE : RailSide.LINK;
		}
		BlockEntity blockEntity = level.getBlockEntity(neighbourPos);
		MachineBlockEntity machine = MachineAccess.through(blockEntity, side.getOpposite());
		if (machine != null) {
			return besideMachine(machine, side.getOpposite());
		}
		Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, neighbourPos, neighbour, blockEntity, side.getOpposite());
		if (storage == null) {
			return RailSide.NONE;
		}
		if (pushesInto(neighbour, side.getOpposite()) || blockEntity instanceof AbstractFurnaceBlockEntity && side == Direction.UP) {
			// A hopper aiming at the rail fills it, and the cooked items come out below a furnace.
			return RailSide.TAKE;
		}
		if (setting == RailBlockEntity.Setting.TAKE) {
			return storage.supportsExtraction() ? RailSide.TAKE : RailSide.NONE;
		}
		return storage.supportsInsertion() ? RailSide.DELIVER : storage.supportsExtraction() ? RailSide.TAKE : RailSide.NONE;
	}

	private static boolean pushesInto(BlockState state, Direction side) {
		return state.getBlock() instanceof HopperBlock && state.getValue(HopperBlock.FACING) == side
				|| state.getBlock() instanceof DropperBlock && state.getValue(DropperBlock.FACING) == side;
	}

	/** Machines decide by themselves: an output side gives, a side that accepts items receives. */
	private static RailSide besideMachine(MachineBlockEntity machine, Direction face) {
		FaceMode mode = machine.face(face);
		if (mode == FaceMode.OUTPUT) {
			return machine.kind().slots().stream().anyMatch(slot -> slot.role() == SlotSpec.Role.OUTPUT) ? RailSide.TAKE : RailSide.NONE;
		}
		return mode.insertsItems() && machine.kind().slots().stream().anyMatch(slot -> slot.role() != SlotSpec.Role.OUTPUT) ? RailSide.DELIVER : RailSide.NONE;
	}

	private static BlockState connected(BlockState state, Level level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			state = state.setValue(SIDES.get(side), connection(level, pos, side));
		}
		return state;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return connected(defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader reader, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos neighbour, BlockState neighbourState, RandomSource random) {
		if (!(reader instanceof Level level)) {
			return state;
		}
		// A side that was closed opens again once there is nothing behind it: nobody would remember why it stays shut.
		if (neighbourState.isAir() && !level.isClientSide() && level.getBlockEntity(pos) instanceof RailBlockEntity rail && rail.setting(side) == RailBlockEntity.Setting.CLOSED) {
			rail.setSetting(side, RailBlockEntity.Setting.AUTO);
		}
		return state.setValue(SIDES.get(side), connection(level, pos, side));
	}

	/** Also called when a machine changes one of its sides, which does not change its shape. */
	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		if (level instanceof ServerLevel serverLevel) {
			refresh(serverLevel, pos, state);
		}
	}

	private static void refresh(ServerLevel level, BlockPos pos, BlockState state) {
		BlockState updated = connected(state, level, pos);
		if (updated != state) {
			level.setBlock(pos, updated, Block.UPDATE_ALL);
		}
		RailNetworks.of(level).neighbourChanged(pos);
	}

	// ---- Settings

	/** The side of a rail that the player points at: an arm, or the face of the middle. */
	public static Direction pointedSide(BlockState state, BlockPos pos, Vec3 hit, Direction face) {
		Vec3 fromCenter = hit.subtract(Vec3.atCenterOf(pos));
		Direction side = Direction.getApproximateNearest(fromCenter);
		double along = fromCenter.dot(side.getUnitVec3());
		return along > 0.3 && state.getValue(SIDES.get(side)) != RailSide.NONE ? side : face;
	}

	/** Changes what a side does. Returns what it does now, or null when there is nothing there to set. The caller checks the rights of the player. */
	public static @Nullable RailSide tune(ServerLevel level, BlockPos pos, Direction side) {
		if (!(level.getBlockEntity(pos) instanceof RailBlockEntity rail)) {
			return null;
		}
		BlockPos neighbourPos = pos.relative(side);
		BlockState neighbour = level.getBlockState(neighbourPos);
		MachineBlockEntity machine = MachineAccess.through(level.getBlockEntity(neighbourPos), side.getOpposite());
		if (machine != null) {
			// The rail hides this side of the machine: turn the setting of the machine itself.
			RelativeSide face = RelativeSide.of(machine.getBlockState().getValue(MachineBlock.FACING), side.getOpposite());
			machine.setFaces(machine.faces().with(face, machine.kind().nextMode(machine.faces().get(face), false)));
		} else if (neighbour.getBlock() instanceof RailBlock && level.getBlockEntity(neighbourPos) instanceof RailBlockEntity other) {
			boolean open = rail.side(side) == RailSide.LINK;
			rail.setSetting(side, open ? RailBlockEntity.Setting.CLOSED : RailBlockEntity.Setting.AUTO);
			other.setSetting(side.getOpposite(), open ? RailBlockEntity.Setting.CLOSED : RailBlockEntity.Setting.AUTO);
			refresh(level, neighbourPos, neighbour);
		} else if (ItemStorage.SIDED.find(level, neighbourPos, side.getOpposite()) != null) {
			rail.setSetting(side, switch (rail.setting(side)) {
				case AUTO -> RailBlockEntity.Setting.TAKE;
				case TAKE -> RailBlockEntity.Setting.CLOSED;
				case CLOSED -> RailBlockEntity.Setting.AUTO;
			});
		} else {
			return null;
		}
		refresh(level, pos, level.getBlockState(pos));
		return rail.side(side);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.PASS;
		}
		return player.getMainHandItem().isEmpty() && level.getBlockEntity(pos) instanceof RailBlockEntity rail && rail.giveParcels(player) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}
}
