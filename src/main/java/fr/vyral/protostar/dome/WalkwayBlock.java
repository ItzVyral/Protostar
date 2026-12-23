package fr.vyral.protostar.dome;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What holds the feet in a dome. The dome puts it there and takes it back: nobody ever holds one. It is not seen: the dome draws its
 * walkways in one piece, with their real curves, and this block only follows them.
 */
public final class WalkwayBlock extends Block {
	/** For those who cannot tell the place: the creatures that look for their way. */
	private static final VoxelShape FLOOR = Shapes.box(0, 0, 0, 1, DomeWalk.PLATE, 1);

	public WalkwayBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		BlockPos anchor = Domes.anchorOf(level, pos);
		VoxelShape shape = anchor == null ? null : DomeWalk.shape(pos.subtract(anchor));
		return shape == null ? FLOOR : shape;
	}

	/** The light of the star goes through the grating. */
	@Override
	protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return 1;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
