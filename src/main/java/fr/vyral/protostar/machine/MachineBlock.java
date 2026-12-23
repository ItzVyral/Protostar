package fr.vyral.protostar.machine;

import fr.vyral.protostar.gadget.GloveCharging;
import fr.vyral.protostar.gadget.JetpackItem;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** The block of every machine. Its shape is given facing north, and turned with the block. */
public class MachineBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<Signal> SIGNAL = EnumProperty.create("signal", Signal.class);

	private final MachineKind kind;
	private final Supplier<BlockEntityType<? extends MachineBlockEntity>> type;
	private final java.util.Map<Direction, VoxelShape> shapes;

	public MachineBlock(MachineKind kind, Supplier<BlockEntityType<? extends MachineBlockEntity>> type, VoxelShape shape, BlockBehaviour.Properties properties) {
		super(properties);
		this.kind = kind;
		this.type = type;
		this.shapes = net.minecraft.world.phys.shapes.Shapes.rotateHorizontal(shape);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIGNAL, Signal.OFF));
	}

	public MachineKind kind() {
		return kind;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, SIGNAL);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.get(state.getValue(FACING));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return type.get().create(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> tickedType) {
		if (tickedType != type.get()) {
			return null;
		}
		return level instanceof ServerLevel serverLevel
				? (tickedLevel, pos, tickedState, machine) -> ((MachineBlockEntity) machine).serverTick(serverLevel)
				: (tickedLevel, pos, tickedState, machine) -> ((MachineBlockEntity) machine).clientTick();
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.is(ModTags.CHARGEABLE) && level.getBlockEntity(pos) instanceof MachineBlockEntity machine && machine.kind().maxExtract() > 0) {
			if (player instanceof ServerPlayer serverPlayer) {
				GloveCharging.charge(serverPlayer, hand, machine);
			}
			return InteractionResult.SUCCESS;
		}
		if (!stack.isEmpty() && level.getBlockEntity(pos) instanceof MachineBlockEntity machine && !machine.tanks().isEmpty() && useOnTanks(stack, machine, level, player, hand, hit)) {
			return InteractionResult.SUCCESS;
		}
		// Let the wrench and the tablet work instead of opening the interface.
		return stack.is(ModItems.TUNING_WRENCH) || stack.is(ModItems.LINK_TABLET) || stack.is(ModItems.SPACE_THREAD) ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
	}

	/** Fills a jetpack, or pours and fills buckets. */
	private static boolean useOnTanks(ItemStack stack, MachineBlockEntity machine, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
		if (JetpackItem.flies(stack)) {
			if (level.isClientSide()) {
				return true;
			}
			long filled = 0;
			for (MachineBlockEntity source : machine.sharing()) {
				for (MachineTank tank : source.tanks()) {
					filled += JetpackItem.refuel(stack, tank);
				}
			}
			if (filled > 0) {
				level.playSound(null, hit.getBlockPos(), ModSounds.REFUEL, SoundSource.BLOCKS, 0.8F, 1);
			}
			return true;
		}
		var fluids = machine.fluidsFrom(hit.getDirection());
		return fluids != null && FluidStorageUtil.interactWithFluidStorage(fluids, player, hand);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
			player.openMenu(machine);
		}
		return InteractionResult.SUCCESS;
	}

	/** In creative mode blocks drop nothing: a machine that holds something drops anyway, like a shulker box. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide() && player.preventsBlockDrops() && level.getBlockEntity(pos) instanceof MachineBlockEntity machine && machine.hasSomethingToKeep()) {
			ItemStack stack = new ItemStack(this);
			stack.applyComponents(machine.collectComponents());
			ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
			entity.setDefaultPickUpDelay();
			level.addFreshEntity(entity);
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		Containers.updateNeighboursAfterDestroy(state, level, pos);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof MachineBlockEntity machine ? machine.comparatorSignal() : 0;
	}
}
