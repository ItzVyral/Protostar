package fr.vyral.protostar.water;

import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModTags;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Everything that can set a spoiled water on fire, and the smell that warns those who come with a flame. */
public final class Sparks {
	private static final int SMELL_INTERVAL = 30;
	private static final int SMELL_REACH = 7;
	private static final int EXPLOSION_REACH = 5;
	private static final int LIGHTNING_REACH = 3;
	private static final int LAVA_REACH = 1;

	private Sparks() {
	}

	public static void initialize() {
		UseItemCallback.EVENT.register(Sparks::strike);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> strike(player, level, hand));
	}

	/** Sets the whole sheet on fire, starting from there. */
	public static void light(ServerLevel level, BlockPos pos) {
		Slicks slicks = Slicks.of(level);
		if (!level.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER) || slicks.isBurning(pos.asLong())) {
			return;
		}
		slicks.burn(LakeFire.from(level, pos.immutable(), slicks));
	}

	/** For a blast that the game itself knows nothing of. */
	public static void blast(ServerLevel level, BlockPos pos) {
		lightNear(level, pos, EXPLOSION_REACH);
	}

	private static void lightNear(ServerLevel level, BlockPos pos, int reach) {
		Slicks slicks = Slicks.any(level);
		BlockPos closest = slicks == null ? null : slicks.closest(pos, reach, reach);
		if (closest != null) {
			light(level, closest);
		}
	}

	static boolean isFlame(BlockState state) {
		return state.is(ModTags.LIGHTS_WATER) && state.getValueOrElse(BlockStateProperties.LIT, true);
	}

	static boolean touchesFlame(ServerLevel level, BlockPos pos) {
		for (Direction side : Direction.values()) {
			if (level.isLoaded(pos.relative(side)) && isFlame(level.getBlockState(pos.relative(side)))) {
				return true;
			}
		}
		return false;
	}

	/** Explosions and lightning tell the whole level when they happen. */
	public static void heard(ServerLevel level, Holder<GameEvent> event, Vec3 position) {
		if (event.is(GameEvent.EXPLODE)) {
			lightNear(level, BlockPos.containing(position), EXPLOSION_REACH);
		} else if (event.is(GameEvent.LIGHTNING_STRIKE)) {
			lightNear(level, BlockPos.containing(position), LIGHTNING_REACH);
		}
	}

	/** Lava turns to stone before anything can see it touch the water. */
	public static void lavaHissed(ServerLevel level, BlockPos pos) {
		lightNear(level, pos, LAVA_REACH);
	}

	/** A ray of plasma that goes through the surface. */
	public static void ray(ServerLevel level, Vec3 from, Vec3 to) {
		if (Slicks.any(level) == null) {
			return;
		}
		Vec3 way = to.subtract(from);
		int steps = (int) Math.ceil(way.length() * 2);
		for (int step = 0; step <= steps; step++) {
			BlockPos pos = BlockPos.containing(from.add(way.scale(steps == 0 ? 0 : (double) step / steps)));
			if (level.isLoaded(pos) && level.getBlockState(pos).is(ModBlocks.CONTAMINATED_WATER)) {
				light(level, pos);
				return;
			}
		}
	}

	/** A lighter struck at the water itself, where the game sees nothing to light. */
	private static InteractionResult strike(Player player, Level level, InteractionHand hand) {
		ItemStack lighter = player.getItemInHand(hand);
		if (!lighter.is(ModTags.STRIKES_WATER) || player.isSpectator()) {
			return InteractionResult.PASS;
		}
		Vec3 eyes = player.getEyePosition();
		BlockHitResult hit = level.clip(new ClipContext(eyes, eyes.add(player.getLookAngle().scale(player.blockInteractionRange())), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		if (hit.getType() != HitResult.Type.BLOCK || !level.getBlockState(hit.getBlockPos()).is(ModBlocks.CONTAMINATED_WATER)) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel serverLevel && serverLevel.mayInteract(player, hit.getBlockPos())) {
			level.playSound(null, hit.getBlockPos(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
			if (lighter.isDamageableItem()) {
				lighter.hurtAndBreak(1, player, hand);
			} else {
				lighter.consume(1, player);
			}
			light(serverLevel, hit.getBlockPos());
		}
		return InteractionResult.SUCCESS;
	}

	/** It smells of gas: a last warning for those who hold a flame. */
	static void warn(ServerLevel level) {
		if (level.getGameTime() % SMELL_INTERVAL != 0) {
			return;
		}
		Slicks slicks = Slicks.any(level);
		if (slicks == null) {
			return;
		}
		for (ServerPlayer player : List.copyOf(level.players())) {
			if ((player.getMainHandItem().is(ModTags.FLAMES_IN_HAND) || player.getOffhandItem().is(ModTags.FLAMES_IN_HAND)) && slicks.closest(player.blockPosition(), SMELL_REACH, SMELL_REACH) != null && !slicks.isBurning()) {
				player.sendOverlayMessage(Component.translatable("message.protostar.smells_of_gas"));
			}
		}
	}
}
