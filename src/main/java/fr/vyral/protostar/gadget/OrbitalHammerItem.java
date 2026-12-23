package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.StarLink;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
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

/** Calls the light of a star down on what it aims at. The work is done by {@link OrbitalHammer}. */
public final class OrbitalHammerItem extends Item implements SimpleEnergyItem {
	public static final long CAPACITY = 400_000;
	private static final long INPUT = 8_000;
	private static final int LINK_INTERVAL = 100;

	public OrbitalHammerItem(Properties properties) {
		super(properties);
	}

	public static ItemStack charged() {
		ItemStack hammer = new ItemStack(ModItems.ORBITAL_HAMMER);
		hammer.set(EnergyStorage.ENERGY_COMPONENT, CAPACITY);
		return hammer;
	}

	public static boolean isUsedBy(LivingEntity entity) {
		return entity.isUsingItem() && entity.getUseItem().is(ModItems.ORBITAL_HAMMER);
	}

	public static long getStored(ItemStack hammer) {
		return SimpleEnergyItem.getStoredEnergyUnchecked(hammer);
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
		ItemStack hammer = player.getItemInHand(hand);
		String refusal = StarLink.of(hammer) == null ? "unbound" : !player.hasInfiniteMaterials() && getStored(hammer) < OrbitalHammer.USE ? "no_energy" : null;
		if (refusal != null) {
			if (player instanceof ServerPlayer serverPlayer) {
				serverPlayer.sendOverlayMessage(Component.translatable("message.protostar.hammer_" + refusal));
				level.playSound(null, player.blockPosition(), ModSounds.GLOVE_FAIL, SoundSource.PLAYERS, 0.5F, 0.9F);
			}
			return InteractionResult.FAIL;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (owner.tickCount % LINK_INTERVAL == 0) {
			StarLink.refresh(level.getServer(), stack);
		}
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72_000;
	}

	/** Only this calls the light. Escape, another window or the other hand also end the use, but without coming here. */
	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
		if (user instanceof ServerPlayer player) {
			OrbitalHammer.released(player);
		}
		return false;
	}

	/** Raised towards the sky. */
	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.TOOT_HORN;
	}

	/** The colour of its star and its energy may change while it is held: the hand must not bounce. */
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
		StarLink link = StarLink.of(stack);
		lines.accept(Component.translatable(link == null || link.out() ? "item.protostar.stellar.cold" : "item.protostar.stellar.bound").withColor((link == null ? StarLink.COLD : link.color()) & 0xFFFFFF));
		lines.accept(Component.translatable("item.protostar.gravity_glove.energy", Math.round(100F * getStoredEnergy(stack) / CAPACITY)).withStyle(ChatFormatting.AQUA));
		for (String line : new String[] {"aim", "strike", "safe", "charge"}) {
			lines.accept(Component.translatable(getDescriptionId() + ".tooltip." + line, Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
		}
	}
}
