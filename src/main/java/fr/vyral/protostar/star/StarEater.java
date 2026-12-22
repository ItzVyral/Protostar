package fr.vyral.protostar.star;

import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModTags;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;

/** What comes too close to a star: it pulls it in, eats it, or spits it back when it belongs to somebody. */
public final class StarEater {
	/** From the surface, in blocks. */
	private static final double PULL_REACH = 8;
	private static final double MOUTH = 0.5;
	private static final double HOT = 1.5;
	private static final int SPAT_TICKS = 80;
	/** Four hearts at most, and never the last one. */
	private static final float WORST_BURN = 8;

	/** What has just been spat out, and until when it is left alone. */
	private static final Map<Entity, Long> SPAT = new WeakHashMap<>();

	private StarEater() {
	}

	public static void tick(ServerLevel level, StarAnchorBlockEntity anchor, StarPhase phase) {
		StarState star = anchor.star();
		if (star == null) {
			return;
		}
		Vec3 middle = StarView.centre(anchor.getBlockPos());
		double radius = StarBalance.radius(star.mass());
		for (Entity entity : level.getEntities((Entity) null, new AABB(middle, middle).inflate(radius + PULL_REACH), StarEater::concerned)) {
			Vec3 towards = middle.subtract(entity.getBoundingBox().getCenter());
			double distance = towards.length();
			if (distance > radius + PULL_REACH) {
				continue;
			}
			if (entity instanceof Player player) {
				if (distance < radius + HOT) {
					scorch(level, player, towards);
				}
			} else if (SPAT.getOrDefault(entity, 0L) > level.getGameTime()) {
				continue;
			} else if (distance < radius + MOUTH) {
				meet(level, anchor, entity, towards.scale(-1 / Math.max(0.01, distance)));
			} else if (!entity.onGround()) {
				pull(entity, towards.scale(1 / distance), (distance - radius) / PULL_REACH);
			}
		}
	}

	/** Never what hangs on a wall: for the game, pushing a frame tears it off. Never what somebody holds or rides. */
	private static boolean concerned(Entity entity) {
		if (entity.isRemoved() || entity.isSpectator() || entity.isPassenger() || entity.isVehicle() || GravityGlove.isHeld(entity)) {
			return false;
		}
		return entity instanceof ItemEntity item ? !GravityGlove.isOnShow(item)
				: entity instanceof LivingEntity || entity instanceof PrimedTnt || entity instanceof Projectile || entity instanceof LiftedBlockEntity;
	}

	/** Strong enough to win against the weight, so that what was thrown from the ground arrives. */
	private static void pull(Entity entity, Vec3 direction, double away) {
		entity.setDeltaMovement(entity.getDeltaMovement().scale(0.93).add(direction.scale(0.1 + 0.09 * (1 - away))));
		entity.syncVelocity = true;
		entity.resetFallDistance();
	}

	private static void meet(ServerLevel level, StarAnchorBlockEntity anchor, Entity entity, Vec3 from) {
		if (belongsToSomebody(entity)) {
			spit(level, entity, from);
			return;
		}
		if (entity instanceof ItemEntity item) {
			swallow(level, anchor, item.getItem(), from);
		} else if (entity instanceof LiftedBlockEntity block) {
			swallow(level, anchor, new ItemStack(block.state().getBlock()), from);
		} else {
			anchor.feed(level, StarFoods.of(level.registryAccess(), entity), 1, from);
		}
		entity.discard();
	}

	/** The whole stack at once: the star digests it slowly. */
	public static void swallow(ServerLevel level, StarAnchorBlockEntity anchor, ItemStack stack, Vec3 from) {
		int burnTicks = stack.has(DataComponents.COOKING_FUEL) ? FireboxGeneratorBlockEntity.burnTime(level, anchor, stack) : 0;
		StarFood food = StarFoods.of(level.registryAccess(), stack, burnTicks);
		anchor.feed(level, food, Math.max(1, stack.getCount()), from);
		if (food.show() == StarFood.Show.NAMING && stack.has(DataComponents.CUSTOM_NAME)) {
			anchor.nameStar(level, stack.getHoverName().getString());
		}
	}

	private static boolean belongsToSomebody(Entity entity) {
		if (entity instanceof ItemEntity item) {
			return holdsSomething(item.getItem());
		}
		if (entity instanceof LiftedBlockEntity block) {
			return block.hasContent();
		}
		if (entity instanceof ThrownTrident || entity.hasCustomName() || entity.typeHolder().is(ModTags.STAR_SPITS_CREATURES) || entity instanceof AbstractVillager) {
			return true;
		}
		if (entity instanceof OwnableEntity pet && pet.getOwnerReference() != null) {
			return true;
		}
		// A creature that keeps something for a player, or that a player keeps.
		return entity instanceof Mob mob && (mob.isPersistenceRequired() || mob.isLeashed());
	}

	/** Boxes, machines and batteries that are not empty must never vanish by mistake. */
	public static boolean holdsSomething(ItemStack stack) {
		return stack.is(ModTags.STAR_SPITS_ITEMS) || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.ENTITY_DATA) || stack.has(ModComponents.MACHINE_MEMORY)
				|| stack.getOrDefault(EnergyStorage.ENERGY_COMPONENT, 0L) > 0
				|| !stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).equals(ItemContainerContents.EMPTY)
				|| !stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty();
	}

	/** Politely, and downwards: it should come home. */
	private static void spit(ServerLevel level, Entity entity, Vec3 from) {
		SPAT.put(entity, level.getGameTime() + SPAT_TICKS);
		Vec3 out = new Vec3(from.x, Math.min(from.y, 0.2), from.z).normalize().scale(0.85);
		entity.setDeltaMovement(out);
		entity.syncVelocity = true;
		entity.resetFallDistance();
	}

	private static void scorch(ServerLevel level, Player player, Vec3 towards) {
		if (player.isCreative()) {
			return;
		}
		Vec3 out = towards.scale(-1).normalize().scale(1.1);
		player.setDeltaMovement(out);
		player.syncVelocity = true;
		player.igniteForSeconds(5);
		float burn = Math.min(WORST_BURN, player.getHealth() - 1);
		if (burn > 0) {
			player.hurtServer(level, PlasmaAccident.damage(level, null), burn);
		}
	}
}
