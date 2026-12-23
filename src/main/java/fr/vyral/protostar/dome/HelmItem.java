package fr.vyral.protostar.dome;

import fr.vyral.protostar.registry.ModItems;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The wheel that steers the cannons of a dome. Held, it pushes away from the rib that one looks at. Held straight up, it closes a lock.
 * The server already knows where everybody looks: nothing is sent for it.
 */
public final class HelmItem extends Item {
	/** From the console. */
	public static final double RANGE = 20;
	/** Above this, one looks at the sky. */
	private static final float RAISED = -58;
	/** Where the gaze is supposed to land. */
	private static final double SEEN = 50;

	public HelmItem(Properties properties) {
		super(properties);
	}

	public static boolean isUsedBy(LivingEntity entity) {
		return entity.isUsingItem() && entity.getUseItem().is(ModItems.HELM);
	}

	/** Whether the helm reaches the console from there. */
	public static boolean reaches(BlockPos anchor, Vec3 feet) {
		Vec3 from = feet.subtract(DomeShape.middle(anchor));
		return from.horizontalDistance() <= RANGE && Math.abs(from.y) < RANGE;
	}

	public static boolean isRaised(LivingEntity player) {
		return player.getXRot() < RAISED;
	}

	/** The rib that somebody looks at: where their gaze crosses the shell, and not only which way they are turned. */
	public static int side(BlockPos anchor, LivingEntity player) {
		Vec3 from = player.getEyePosition().subtract(DomeShape.middle(anchor)).multiply(1, 0, 1);
		Vec3 way = Vec3.directionFromRotation(0, player.getYRot());
		double along = from.dot(way);
		double far = -along + Math.sqrt(Math.max(0, along * along - from.lengthSqr() + SEEN * SEEN));
		Vec3 seen = from.add(way.scale(far));
		return DomeShape.side(DomeShape.angleOf(seen.x, seen.z));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72_000;
	}

	/** Held in front of oneself with both hands. */
	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.BLOCK;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		for (String line : new String[] {"push", "lock", "where"}) {
			lines.accept(Component.translatable("item.protostar.helm.tooltip." + line, Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
		}
	}
}
