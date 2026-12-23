package fr.vyral.protostar.machine;

import fr.vyral.protostar.registry.ModSounds;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A tank or a battery: it joins its neighbours of the same kind, see {@link Bank}. Its state says on which sides, so that no frame is drawn there. */
public final class BankBlock extends MachineBlock {
	public static final Map<Direction, BooleanProperty> JOINED = PipeBlock.PROPERTY_BY_DIRECTION;
	/** Closer than this to an edge, the wrench speaks of the neighbour behind it. */
	private static final double EDGE = 0.3;

	private final VoxelShape[] shapes = new VoxelShape[64];

	/** @param inset how far its four walls are from the edges of the block, in pixels */
	public BankBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, double inset, Properties properties) {
		super(kind, type, Block.box(inset, 0, inset, 16 - inset, 16, 16 - inset), properties);
		for (int sides = 0; sides < shapes.length; sides++) {
			shapes[sides] = Block.box(has(sides, Direction.WEST) ? 0 : inset, 0, has(sides, Direction.NORTH) ? 0 : inset, has(sides, Direction.EAST) ? 16 : 16 - inset, 16, has(sides, Direction.SOUTH) ? 16 : 16 - inset);
		}
		registerDefaultState(alone(defaultBlockState()));
	}

	private static boolean has(int sides, Direction side) {
		return (sides & 1 << side.ordinal()) != 0;
	}

	/** As it is when it stands alone, or in somebody's hands. */
	public static BlockState alone(BlockState state) {
		for (BooleanProperty joined : JOINED.values()) {
			state = state.setValue(joined, false);
		}
		return state;
	}

	public static boolean isJoined(BlockState state, Direction side) {
		return state.getBlock() instanceof BankBlock && state.getValue(JOINED.get(side));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		JOINED.values().forEach(builder::add);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int sides = 0;
		for (Direction side : Direction.values()) {
			if (state.getValue(JOINED.get(side))) {
				sides |= 1 << side.ordinal();
			}
		}
		return shapes[sides];
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
			machine.membership().justPlaced = true;
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		if (JOINED.values().stream().anyMatch(state::getValue)) {
			level.playSound(null, pos, ModSounds.BANK_LEFT, SoundSource.BLOCKS, 0.7F, 1);
		}
	}

	/** What the wrench points at: the side in front of the player, or the neighbour behind the edge that is clicked. */
	public static Direction pointedSide(Level level, BlockPos pos, BlockHitResult hit) {
		Vec3 inside = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
		Direction best = hit.getDirection();
		double closest = EDGE;
		for (Direction side : Direction.values()) {
			if (side.getAxis() == hit.getDirection().getAxis()) {
				continue;
			}
			double along = inside.get(side.getAxis());
			double distance = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - along : along;
			if (distance < closest && level.getBlockState(pos.relative(side)).is(level.getBlockState(pos).getBlock())) {
				closest = distance;
				best = side;
			}
		}
		return best;
	}
}
