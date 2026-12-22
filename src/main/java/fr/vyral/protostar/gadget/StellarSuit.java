package fr.vyral.protostar.gadget;

import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.QuietNights;
import fr.vyral.protostar.star.StarDropEntity;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarView;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * What the stellar armour does for the one who wears it, all of it decided by the server. The chestplate holds the energy
 * of the four pieces, and drinks the light of the stars.
 */
public final class StellarSuit {
	/** Energy is written from time to time only: each change sends the item to everybody around. */
	private static final int WRITE_INTERVAL = 10;
	private static final double LIGHT_REACH = 64;
	/** Four hearts of light. */
	public static final float SHIELD = 8;
	private static final int PEACE = 100;
	private static final int SHIELD_INTERVAL = 10;
	private static final int SHIELD_USE = 2_500;
	private static final int IMPACT_USE = 1_000;
	private static final float SLAM_LEAST_DAMAGE = 3;
	private static final double TRAIL_REACH = 7;
	private static final int DARK = 7;
	private static final int NIGHT_TICKS = 260;
	private static final int BANG_INTERVAL = 8;
	private static final double BANG_REACH = 3.5;

	private static final Map<ServerPlayer, Wearer> WEARERS = new WeakHashMap<>();

	/** What is not worth writing on the armour. */
	private static final class Wearer {
		/** Energy used and not written yet. Below 0, it was gained. */
		private long debt;
		private boolean sail;
		private int toggled = Integer.MIN_VALUE / 2;
		private int hurt = Integer.MIN_VALUE / 2;
		private int banged = Integer.MIN_VALUE / 2;
	}

	private StellarSuit() {
	}

	// ---- What is worn

	public static boolean wearsAny(LivingEntity entity) {
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			if (entity.getItemBySlot(slot).getItem() instanceof StellarArmorItem piece && piece.slot() == slot) {
				return true;
			}
		}
		return false;
	}

	/** The chestplate on somebody's chest, or nothing. */
	public static ItemStack chestplate(LivingEntity entity) {
		ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
		return chest.is(ModItems.STELLAR_CHESTPLATE) ? chest : ItemStack.EMPTY;
	}

	public static boolean has(LivingEntity entity, SuitModule module) {
		ItemStack piece = entity.getItemBySlot(module.slot());
		return piece.getItem() instanceof StellarArmorItem armor && armor.slot() == module.slot() && SuitModules.has(piece, module);
	}

	/** What the armour of somebody holds, as everybody knows it. */
	public static long stored(LivingEntity entity) {
		return chestplate(entity).getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L);
	}

	private static Wearer wearer(ServerPlayer player) {
		return WEARERS.computeIfAbsent(player, key -> new Wearer());
	}

	private static boolean spend(ServerPlayer player, long amount) {
		if (player.hasInfiniteMaterials()) {
			return !chestplate(player).isEmpty();
		}
		Wearer wearer = wearer(player);
		if (chestplate(player).isEmpty() || stored(player) - wearer.debt < amount) {
			return false;
		}
		wearer.debt += amount;
		return true;
	}

	private static void write(ServerPlayer player, Wearer wearer) {
		ItemStack chest = chestplate(player);
		if (wearer.debt == 0 || chest.isEmpty()) {
			return;
		}
		long stored = stored(player);
		long next = Math.clamp(stored - wearer.debt, 0, StellarArmorItem.Chestplate.CAPACITY);
		wearer.debt = 0;
		if (next != stored) {
			chest.set(EnergyStorage.ENERGY_COMPONENT, next);
		}
	}

	// ---- Every tick

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(StellarSuit::tick));
		ServerPlayNetworking.registerGlobalReceiver(ToggleSailPayload.TYPE, (payload, context) -> toggleSail(context.player()));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player) {
				wearer(player).hurt = player.tickCount;
			}
		});
		// After the jetpack: its own cushion answers first.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof ServerPlayer player && cushions(player, source, amount)));
		// The wings only open on the key of the sail: with a real glider, every jump in the air would open them and stop the jetpack.
		EntityElytraEvents.CUSTOM.register((entity, ticks) -> {
			if (!(entity instanceof ServerPlayer player) || !mayStayOpen(player)) {
				return false;
			}
			if (ticks) {
				player.checkFallDistanceAccumulation();
			}
			return true;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (player.isSpectator() || !stack.is(ModTags.STELLAR) || !level.getBlockState(hit.getBlockPos()).is(ModBlocks.STAR_ANCHOR)) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				serverPlayer.sendOverlayMessage(bind(serverPlayer, stack, hit.getBlockPos()));
			}
			return InteractionResult.SUCCESS;
		});
	}

	/** Gives an item of star steel another star. */
	private static Component bind(ServerPlayer player, ItemStack stack, BlockPos anchor) {
		ServerLevel level = player.level();
		if (!level.mayInteract(player, anchor)) {
			return Component.translatable("message.protostar.glove_protected");
		}
		StarView star = StarIndex.of(level).at(anchor);
		if (star == null || !star.phase().alight() || !(level.getBlockEntity(anchor) instanceof StarAnchorBlockEntity)) {
			return Component.translatable("message.protostar.stellar_no_star");
		}
		stack.set(ModComponents.STAR_LINK, StarLink.to(level, star));
		level.playSound(null, anchor, ModSounds.STAR_CHIME, SoundSource.PLAYERS, 1, 1.2F);
		return Component.translatable("message.protostar.stellar_bound", star.name().isEmpty() ? Component.translatable(star.stage().translationKey()) : Component.literal(star.name()));
	}

	static void tick(ServerPlayer player) {
		Wearer wearer = WEARERS.get(player);
		boolean dressed = wearsAny(player);
		if (!dressed) {
			if (wearer != null) {
				// What was used and not written yet is paid by the next armour.
				wearer.debt = Math.max(0, wearer.debt);
				if (wearer.sail) {
					closeSail(player, wearer);
				}
			}
			return;
		}
		wearer = wearer(player);
		if (player.isSpectator() || !player.isAlive()) {
			return;
		}
		sail(player, wearer);
		if (player.tickCount % WRITE_INTERVAL == 0) {
			drinkLight(player, wearer);
			shield(player, wearer);
			write(player, wearer);
		}
		if (player.tickCount % 20 == 0) {
			gaze(player);
		}
		if (player.tickCount % 2 == 0 && has(player, SuitModule.TRAIL)) {
			trail(player);
		}
	}

	/** Under the open sky, close to a star. What the armour takes is not missed by the lenses. */
	private static void drinkLight(ServerPlayer player, Wearer wearer) {
		if (chestplate(player).isEmpty() || stored(player) - wearer.debt >= StellarArmorItem.Chestplate.CAPACITY) {
			return;
		}
		ServerLevel level = player.level();
		for (StarView star : StarIndex.of(level).stars()) {
			if (star.phase().alight() && !star.asleep() && star.centre().distanceTo(player.getEyePosition()) - star.radius() < LIGHT_REACH && level.canSeeSky(BlockPos.containing(player.getEyePosition()))) {
				wearer.debt -= (long) star.suitLight(level.getGameTime(), WRITE_INTERVAL);
				return;
			}
		}
	}

	private static void shield(ServerPlayer player, Wearer wearer) {
		if (player.tickCount % SHIELD_INTERVAL == 0 && !chestplate(player).isEmpty() && player.tickCount - wearer.hurt > PEACE && player.getAbsorptionAmount() < Math.min(SHIELD, player.getMaxAbsorption()) && spend(player, SHIELD_USE)) {
			player.setAbsorptionAmount(Math.min(SHIELD, player.getAbsorptionAmount() + 1));
		}
	}

	// ---- The helmet

	/** Only where it is really dark: the light of a star is worth being seen. */
	private static void gaze(ServerPlayer player) {
		if (!has(player, SuitModule.GAZE)) {
			return;
		}
		ServerLevel level = player.level();
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		if (level.getMaxLocalRawBrightness(eyes) > DARK || QuietNights.isLit(level, eyes)) {
			return;
		}
		MobEffectInstance now = player.getEffect(MobEffects.NIGHT_VISION);
		if (now == null || now.isAmbient() && now.getDuration() < NIGHT_TICKS - 40) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NIGHT_TICKS, 0, true, false, false));
		}
	}

	// ---- The leggings

	/** Pulls what lies around, and bottles the drops. Sneaking lets everything where it is. */
	private static void trail(ServerPlayer player) {
		if (player.isShiftKeyDown()) {
			return;
		}
		ServerLevel level = player.level();
		Vec3 middle = player.position().add(0, 0.6, 0);
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(TRAIL_REACH), item -> !item.hasPickUpDelay() && item.isAlive() && !GravityGlove.isHeld(item))) {
			Vec3 towards = middle.subtract(item.position());
			double distance = towards.length();
			if (distance < TRAIL_REACH && distance > 0.8 && canHold(player, item.getItem())) {
				item.setDeltaMovement(item.getDeltaMovement().scale(0.7).add(towards.scale(0.14 / distance)).add(0, 0.03, 0));
				item.needsSync = true;
			}
		}
		for (StarDropEntity drop : level.getEntitiesOfClass(StarDropEntity.class, player.getBoundingBox().inflate(TRAIL_REACH), drop -> !drop.isRemoved() && !GravityGlove.isHeld(drop))) {
			ItemStack empty = emptyAmpoule(player);
			if (empty.isEmpty()) {
				return;
			}
			Vec3 towards = middle.subtract(drop.position());
			double distance = towards.length();
			if (distance < 1.3) {
				drop.bottle(player, empty);
			} else if (distance < TRAIL_REACH) {
				drop.setDeltaMovement(drop.getDeltaMovement().scale(0.7).add(towards.scale(0.16 / distance)).add(0, 0.02, 0));
				drop.needsSync = true;
			}
		}
	}

	/** Nothing turns around somebody who has no room for it. */
	private static boolean canHold(Player player, ItemStack stack) {
		return player.getInventory().getFreeSlot() >= 0 || player.getInventory().getSlotWithRemainingSpace(stack) >= 0;
	}

	private static ItemStack emptyAmpoule(Player player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(ModItems.EMPTY_AMPOULE)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	// ---- The boots

	/** Returns true when the boots take the shock. Sneaking gives it back to the monsters around. */
	private static boolean cushions(ServerPlayer player, DamageSource source, float damage) {
		boolean fall = source.is(DamageTypeTags.IS_FALL);
		if (!fall && !source.is(DamageTypes.FLY_INTO_WALL) || !has(player, SuitModule.IMPACT) || !spend(player, (long) Math.ceil(damage * IMPACT_USE))) {
			return false;
		}
		write(player, wearer(player));
		if (fall && player.getLastClientInput().shift() && damage >= SLAM_LEAST_DAMAGE) {
			JetpackFlight.slam(player, damage);
		} else {
			player.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.1, player.getZ(), 16, 0.4, 0.05, 0.4, 0.15);
			sound(player, ModSounds.SUIT_CUSHION, 0.7F, 1);
		}
		return true;
	}

	// ---- The sail

	private static boolean mayStayOpen(ServerPlayer player) {
		Wearer wearer = WEARERS.get(player);
		return wearer != null && wearer.sail && has(player, SuitModule.SAIL) && !player.onGround() && !player.isInWater() && !player.isInLava() && !player.isPassenger() && player.isAlive();
	}

	public static boolean sailing(Player player) {
		Wearer wearer = player instanceof ServerPlayer serverPlayer ? WEARERS.get(serverPlayer) : null;
		return wearer != null && wearer.sail;
	}

	static void toggleSail(ServerPlayer player) {
		if (!has(player, SuitModule.SAIL) || player.isSpectator() || !player.isAlive()) {
			return;
		}
		Wearer wearer = wearer(player);
		if (player.tickCount - wearer.toggled < Sail.DELAY) {
			return;
		}
		wearer.toggled = player.tickCount;
		if (wearer.sail) {
			closeSail(player, wearer);
			return;
		}
		String refusal = refusal(player, wearer);
		if (refusal != null) {
			player.sendOverlayMessage(Component.translatable("message.protostar.sail_" + refusal));
			sound(player, ModSounds.GLOVE_FAIL, 0.4F, 1.5F);
			return;
		}
		wearer.sail = true;
		if (!player.tryToStartFallFlying()) {
			wearer.sail = false;
			return;
		}
		sound(player, ModSounds.SAIL_OPEN, 0.9F, 1);
		ModCriteria.MACHINE_EVENT.trigger(player, "sail_opened");
	}

	private static @Nullable String refusal(ServerPlayer player, Wearer wearer) {
		if (player.onGround() || player.isPassenger() || player.getAbilities().flying) {
			return "ground";
		}
		if (player.isInWater() || player.isInLava()) {
			return "water";
		}
		return player.hasInfiniteMaterials() || stored(player) - wearer.debt >= Sail.USE ? null : "empty";
	}

	private static void closeSail(ServerPlayer player, Wearer wearer) {
		wearer.sail = false;
		if (player.isFallFlying()) {
			player.stopFallFlying();
		}
		sound(player, ModSounds.SAIL_CLOSE, 0.7F, 1);
	}

	private static void sail(ServerPlayer player, Wearer wearer) {
		if (!wearer.sail) {
			return;
		}
		if (!mayStayOpen(player) || !player.isFallFlying()) {
			closeSail(player, wearer);
			return;
		}
		if (player.getLastClientInput().jump()) {
			boolean sprinting = player.getLastClientInput().sprint() || player.isSprinting();
			if (!spend(player, Sail.use(sprinting)) && stored(player) >= Sail.USE) {
				// The player who flies must know at once that nothing is left.
				write(player, wearer);
			}
		}
		if (player.getKnownMovement().length() > Sail.BANG && player.tickCount - wearer.banged >= BANG_INTERVAL) {
			bang(player, player.tickCount - wearer.banged > 60);
			wearer.banged = player.tickCount;
		}
	}

	/** The air breaks around somebody who flies that fast. Monsters are thrown aside. */
	private static void bang(ServerPlayer player, boolean first) {
		ServerLevel level = player.level();
		if (first) {
			sound(player, ModSounds.SAIL_BANG, 1.2F, 1);
			level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, player.getX(), player.getY(), player.getZ(), 1, 0, 0, 0, 0);
			ModCriteria.MACHINE_EVENT.trigger(player, "sail_bang");
		}
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(BANG_REACH), entity -> entity instanceof Enemy && entity.isAlive())) {
			Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
			target.hurtServer(level, level.damageSources().playerAttack(player), 4);
			target.setDeltaMovement(away.x * 1.3, 0.6, away.z * 1.3);
			target.needsSync = true;
		}
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch * (0.95F + player.getRandom().nextFloat() * 0.1F));
	}
}
