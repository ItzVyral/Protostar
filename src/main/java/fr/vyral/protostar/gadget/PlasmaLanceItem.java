package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyItem;

/** Throws a thread of plasma for as long as the use button is down. The work is done by {@link PlasmaLance}. */
public final class PlasmaLanceItem extends Item implements SimpleEnergyItem {
	public static final long CAPACITY = 120_000;
	private static final long INPUT = 2_000;
	private static final int COOLING_INTERVAL = 5;

	public PlasmaLanceItem(Properties properties) {
		super(properties);
	}

	public static ItemStack charged() {
		ItemStack lance = new ItemStack(ModItems.PLASMA_LANCE);
		lance.set(EnergyStorage.ENERGY_COMPONENT, CAPACITY);
		return lance;
	}

	public static boolean isUsedBy(LivingEntity entity) {
		return entity.isUsingItem() && entity.getUseItem().is(ModItems.PLASMA_LANCE);
	}

	public static LanceState state(ItemStack lance) {
		return lance.getOrDefault(ModComponents.LANCE, LanceState.COLD);
	}

	public static long getStored(ItemStack lance) {
		return SimpleEnergyItem.getStoredEnergyUnchecked(lance);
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
		ItemStack lance = player.getItemInHand(hand);
		String refusal = state(lance).locked() ? "message.protostar.lance_locked" : !player.hasInfiniteMaterials() && getStored(lance) < PlasmaLance.USE ? "message.protostar.lance_no_energy" : null;
		if (refusal != null) {
			if (player instanceof ServerPlayer serverPlayer) {
				serverPlayer.sendOverlayMessage(Component.translatable(refusal));
				level.playSound(null, player.blockPosition(), ModSounds.GLOVE_FAIL, SoundSource.PLAYERS, 0.5F, 1.4F);
			}
			return InteractionResult.FAIL;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	/** Cools down wherever it is carried, and faster in the water. */
	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		LanceState state = state(stack);
		if (state.heat() <= 0 || owner.tickCount % COOLING_INTERVAL != 0 || owner instanceof LivingEntity living && living.getUseItem() == stack) {
			return;
		}
		LanceState cooled = state.cooled(COOLING_INTERVAL * (owner.isInWater() ? 2 : 1));
		stack.set(ModComponents.LANCE, cooled.heat() <= 0 ? null : cooled);
		if (state.locked() && !cooled.locked()) {
			level.playSound(null, owner.blockPosition(), ModSounds.LANCE_READY, SoundSource.PLAYERS, 0.5F, 1);
		}
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72_000;
	}

	/** The same pose as the glove: the arm stretched out, and the hand left alone in first person. */
	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.TOOT_HORN;
	}

	/** The energy and the heat change all the time: the hand must not bounce at each change. */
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

	/** Cyan like the energy, orange while it is locked. */
	@Override
	public int getBarColor(ItemStack stack) {
		return state(stack).locked() ? 0xFF6A3D : 0x4DE1FF;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("item.protostar.gravity_glove.energy", Math.round(100F * getStoredEnergy(stack) / CAPACITY)).withStyle(ChatFormatting.AQUA));
		for (String line : new String[] {"fire", "heat", "water", "charge"}) {
			lines.accept(Component.translatable(getDescriptionId() + ".tooltip." + line, Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
		}
	}

	/** Whether the beam would boil away almost at once. */
	static boolean underWater(Player player) {
		return player.isEyeInFluid(FluidTags.WATER);
	}
}
