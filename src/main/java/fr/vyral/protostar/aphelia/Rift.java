package fr.vyral.protostar.aphelia;

import fr.vyral.protostar.gate.GateCrossing;
import fr.vyral.protostar.hole.Crossing;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarView;
import fr.vyral.protostar.star.Survivors;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The only way out: a black crack, sixty blocks tall, at the end of the broken road. It gives everybody back near the hole that took them. */
public final class Rift {
	public static final double HIGH = 60;
	/** On each side of its middle, where somebody can walk into it. */
	public static final double WIDE = 2.6;
	private static final double THICK = 1.1;
	/** From where they came, in blocks, when nothing dangerous is there any more. */
	private static final double NEAR = 6;
	private static final double OUTSIDE = 14;
	private static final double FURTHEST = 72;
	private static final int DIRECTIONS = 12;
	private static final int STOREY = 24;
	private static final int MERCY = 200;

	private Rift() {
	}

	/** The free block in the middle of it, on the ground. */
	public static BlockPos foot(ServerLevel aphelion) {
		AphelionShape shape = Aphelion.shape(aphelion);
		return BlockPos.containing(shape.riftX(), shape.riftFloor() + 1, shape.riftZ());
	}

	static void tick(ServerLevel aphelion) {
		Vec3 foot = Vec3.atBottomCenterOf(foot(aphelion));
		// It looks at the Wound.
		Vec3 way = new Vec3(foot.x, 0, foot.z).normalize();
		for (ServerPlayer player : List.copyOf(aphelion.players())) {
			if (player.level() != aphelion) {
				// Gone with somebody they rode with.
				continue;
			}
			Vec3 from = player.position().subtract(foot);
			double through = Math.abs(from.x * way.x + from.z * way.z);
			double aside = Math.abs(-from.x * way.z + from.z * way.x);
			if (!player.isSpectator() && player.isAlive() && through < THICK && aside < WIDE && from.y > -2 && from.y < HIGH) {
				home(player);
			}
		}
	}

	/** @return whether they are gone */
	public static boolean home(ServerPlayer player) {
		GlobalPos from = player.getAttached(Crossing.CAME_BY);
		ServerLevel there = from == null ? null : player.level().getServer().getLevel(from.dimension());
		Vec3 exit = there == null ? null : near(there, from.pos());
		float turn = player.getYRot();
		if (exit == null) {
			TeleportTransition bed = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
			there = bed.newLevel();
			exit = bed.position();
			turn = bed.yRot();
		}
		List<Entity> travellers = GateCrossing.bring(player, there, exit, turn, 0);
		Survivors.protectAll(there, travellers, MERCY);
		for (Entity traveller : travellers) {
			if (traveller instanceof ServerPlayer arrived) {
				arrived.removeAttached(Crossing.CAME_BY);
				ServerPlayNetworking.send(arrived, new StarPayloads.Iris(true));
			}
		}
		return !travellers.isEmpty();
	}

	/** On firm ground, close to where the hole was, or outside of its reach if it is still there. Null when there is no such place. */
	static @Nullable Vec3 near(ServerLevel level, BlockPos middle) {
		StarView star = StarIndex.of(level).at(middle);
		double first = star == null ? NEAR : Math.max(star.danger(), StarFury.of(star).reach()) + OUTSIDE;
		for (double away = first; away < first + FURTHEST; away += 6) {
			double start = level.getRandom().nextDouble() * Math.PI * 2;
			for (int step = 0; step < DIRECTIONS; step++) {
				double turn = start + step * Math.PI * 2 / DIRECTIONS;
				BlockPos place = floor(level, middle, middle.offset((int) Math.round(Math.cos(turn) * away), 0, (int) Math.round(Math.sin(turn) * away)));
				if (place != null) {
					return Vec3.atBottomCenterOf(place);
				}
			}
		}
		return null;
	}

	private static @Nullable BlockPos floor(ServerLevel level, BlockPos middle, BlockPos column) {
		if (!level.getWorldBorder().isWithinBounds(column)) {
			return null;
		}
		level.getChunk(column.getX() >> 4, column.getZ() >> 4);
		if (!level.dimensionType().hasCeiling()) {
			BlockPos top = column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
			return canStand(level, top) ? top : null;
		}
		for (int step = 0; step <= STOREY * 2; step++) {
			BlockPos place = column.atY(middle.getY() + (step % 2 == 0 ? step / 2 : -step / 2 - 1));
			if (canStand(level, place)) {
				return place;
			}
		}
		return null;
	}

	private static boolean canStand(ServerLevel level, BlockPos feet) {
		BlockState ground = level.getBlockState(feet.below());
		return level.isInsideBuildHeight(feet.getY()) && ground.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP) && ground.getFluidState().isEmpty()
				&& !ground.is(BlockTags.CAMPFIRES) && !ground.is(Blocks.MAGMA_BLOCK) && !ground.is(Blocks.CACTUS) && isFree(level, feet) && isFree(level, feet.above());
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty() && !state.is(BlockTags.FIRE);
	}
}
