package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.registry.ModSounds;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Puts the part held by a player where the plan wants it. It is placed like by hand, with the same rights. */
public final class PartPlacer {
	/** A little more than the reach of an arm: the far side of the plan must stay within range. */
	private static final double RANGE = 9;
	private static final int TRAIL = 0x9D86FF;

	private PartPlacer() {
	}

	/** Returns null when the item has nothing to do with what is missing, so that the click keeps its usual effect. */
	public static @Nullable InteractionResult place(MultiblockCore core, Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (core.isWhole() || player.isSecondaryUseActive() || !player.mayBuild() || !(stack.getItem() instanceof BlockItem item)) {
			return null;
		}
		BlockPos cell = next(core, level, player, item.getBlock());
		if (cell == null) {
			return null;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.SUCCESS;
		}
		if (!serverLevel.mayInteract(player, cell)) {
			return InteractionResult.FAIL;
		}
		Vec3 target = Vec3.atCenterOf(cell);
		InteractionResult result = item.place(new BlockPlaceContext(level, player, hand, stack, new BlockHitResult(target, player.getDirection().getOpposite(), cell, false)));
		if (result.consumesAction()) {
			fly(serverLevel, player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0, -0.3, 0), target);
			serverLevel.playSound(null, cell, ModSounds.PART_PLACED, SoundSource.BLOCKS, 0.8F, 0.9F + level.getRandom().nextFloat() * 0.25F);
		}
		return result;
	}

	/** The closest free cell of the lowest layer that wants this block. */
	private static @Nullable BlockPos next(MultiblockCore core, Level level, Player player, Block block) {
		return core.blueprint().cells().stream().filter(cell -> cell.part().accepts(block)).map(cell -> core.getBlockPos().offset(cell.offset()))
				.filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).canBeReplaced() && player.getEyePosition().closerThan(Vec3.atCenterOf(pos), RANGE))
				.min(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(pos -> player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)))).orElse(null);
	}

	private static void fly(ServerLevel level, Vec3 from, Vec3 to) {
		int steps = Math.max(4, (int) (from.distanceTo(to) * 4));
		for (int step = 0; step <= steps; step++) {
			Vec3 point = from.lerp(to, (double) step / steps);
			level.sendParticles(new DustParticleOptions(TRAIL, 0.6F), point.x, point.y, point.z, 1, 0.02, 0.02, 0.02, 0);
		}
	}
}
