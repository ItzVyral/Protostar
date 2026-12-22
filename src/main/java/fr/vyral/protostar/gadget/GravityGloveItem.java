package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModItems;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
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
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** Holds things at a distance for as long as the use button is down. The work is done by {@link GravityGlove}. */
public final class GravityGloveItem extends Item implements SimpleEnergyItem {
	public static final long CAPACITY = 60_000;
	private static final long INPUT = 2_000;

	public GravityGloveItem(Properties properties) {
		super(properties);
	}

	public static ItemStack charged() {
		ItemStack glove = new ItemStack(ModItems.GRAVITY_GLOVE);
		glove.set(EnergyStorage.ENERGY_COMPONENT, CAPACITY);
		return glove;
	}

	/** Whether a player is reaching out with a glove, holding something or not. */
	public static boolean isUsedBy(LivingEntity entity) {
		return entity.isUsingItem() && entity.getUseItem().is(ModItems.GRAVITY_GLOVE);
	}

	public static long getStored(ItemStack glove) {
		return SimpleEnergyItem.getStoredEnergyUnchecked(glove);
	}

	static void drain(ItemStack glove, long amount) {
		SimpleEnergyItem.setStoredEnergyUnchecked(glove, Math.max(0, getStored(glove) - amount));
	}

	@Override
	public long getEnergyCapacity(ItemStack stack) {
		return CAPACITY;
	}

	@Override
	public long getEnergyMaxInput(ItemStack stack) {
		return INPUT;
	}

	@Override
	public long getEnergyMaxOutput(ItemStack stack) {
		return 0;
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

	/** The only pose with the arm stretched out that leaves the hand alone in first person. */
	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.TOOT_HORN;
	}

	/** The energy goes down all the time: the hand must not bounce at each change. */
	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack before, ItemStack after) {
		return false;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return true;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(13F * getStoredEnergy(stack) / CAPACITY);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0x4DE1FF;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable(getDescriptionId() + ".energy", Math.round(100F * getStoredEnergy(stack) / CAPACITY)).withStyle(ChatFormatting.AQUA));
		for (String line : new String[] {"grab", "throw", "reach", "turn", "charge"}) {
			lines.accept(Component.translatable(getDescriptionId() + ".tooltip." + line, Component.keybind("key.use"), Component.keybind("key.attack"), Component.keybind("key.protostar.glove_turn"))
					.withStyle(ChatFormatting.GRAY));
		}
	}
}
