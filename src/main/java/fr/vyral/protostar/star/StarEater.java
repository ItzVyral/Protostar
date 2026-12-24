package fr.vyral.protostar.star;

import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.hole.Crossing;
import fr.vyral.protostar.hole.Ledger;
import fr.vyral.protostar.hole.Ledgers;
import fr.vyral.protostar.hole.WhiteHoles;
import fr.vyral.protostar.machine.FireboxGeneratorBlockEntity;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModTags;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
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
	/** Around a hole, everything ends just before its shadow, or in the thin disc around it. Only a player goes further. */
	private static final double HOLE_MOUTH = 1.15;
	private static final double DISC_MOUTH = 2.7;
	private static final double DISC_THICKNESS = 1.5;
	/** Whatever the size of the star, nothing is pulled from the base: this much above the anchor. */
	private static final double GROUND = 8;
	private static final double HOLE_PULL_REACH = 6;
	/** This close to its middle, a player comes out on the other side of everything. */
	private static final double PLUNGE = 0.8;
	private static final double PLUNGE_SPEED = 2.2;
	private static final int PLUNGE_SPARED = 300;
	/** Four hearts at most, and never the last one. */
	private static final float WORST_BURN = 8;
	private static final int FIRE_SECONDS = 5;
	/** Written on what a player dropped by dying, and kept in the saves: no star may touch it, whoever is to blame. */
	/** How often the other side is woken up for whoever is close to a hole, in ticks. */
	private static final int PREPARED = 20;
	private static final String KEEPSAKE = "protostar.keepsake";
	private static final double GRAVE = 4;
	/** What a creeper that goes off inside throws out. */
	private static final int CREEPER_DROPS = 2;
	private static final int CHARGED_DROPS = 4;

	/** What has just been spat out, and until when it is left alone. */
	private static final Map<Entity, Long> SPAT = new WeakHashMap<>();

	private StarEater() {
	}

	public static void initialize() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (victim instanceof ServerPlayer player) {
				for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(GRAVE), item -> item.tickCount == 0)) {
					item.addTag(KEEPSAKE);
				}
			}
		});
	}

	public static void tick(ServerLevel level, StarAnchorBlockEntity anchor, StarPhase phase) {
		StarState star = anchor.star();
		if (star == null) {
			return;
		}
		Vec3 middle = anchor.middle();
		boolean hole = star.stage() == StarStage.BLACK_HOLE;
		double radius = star.radius() * (hole ? HOLE_MOUTH : 1);
		double reach = hole ? HOLE_PULL_REACH : PULL_REACH;
		double lowest = anchor.getBlockPos().getY() + GROUND;
		AABB around = new AABB(middle, middle).inflate((hole ? star.radius() * DISC_MOUTH : radius) + reach);
		Vec3 axis = HoleShape.axis(star.seed());
		for (Entity entity : level.getEntities((Entity) null, around.setMinY(Math.max(around.minY, lowest)), StarEater::concerned)) {
			Vec3 towards = middle.subtract(entity.getBoundingBox().getCenter());
			double distance = towards.length();
			// How far it is from being eaten.
			double away = distance - radius;
			if (hole) {
				double above = Math.abs(towards.dot(axis));
				double beside = Math.sqrt(Math.max(0, distance * distance - above * above)) - star.radius() * DISC_MOUTH;
				away = Math.min(away, Math.max(beside, above - DISC_THICKNESS));
			}
			if (away > reach) {
				continue;
			}
			if (entity instanceof Player player) {
				if (hole && level.getGameTime() % PREPARED == 0 && player instanceof ServerPlayer) {
					WhiteHoles.prepare(level.getServer(), WhiteHoles.open(level, anchor.getBlockPos(), star.seed()));
				}
				if (hole && distance < star.radius() * PLUNGE && SPAT.getOrDefault(entity, 0L) <= level.getGameTime()) {
					plunge(level, anchor, star, player);
				} else if (!hole && away < HOT) {
					scorch(level, player, towards);
				}
			} else if (SPAT.getOrDefault(entity, 0L) > level.getGameTime()) {
				continue;
			} else if (away >= MOUTH && entity.onGround() || entity instanceof ItemEntity item && GravityGlove.isOnShow(item)) {
				// Asked last: the game only answers by writing the whole item down.
				continue;
			} else if (away < MOUTH) {
				meet(level, anchor, entity, towards.scale(-1 / Math.max(0.01, distance)));
			} else {
				pull(entity, towards.scale(1 / distance), Math.max(0, away) / reach);
			}
		}
	}

	/** Nobody knows what is inside. One only remembers coming out of it, very far away, and in one piece. */
	private static void plunge(ServerLevel level, StarAnchorBlockEntity anchor, StarState star, Player player) {
		SPAT.put(player, level.getGameTime() + SPAT_TICKS);
		Survivors.protect(level, player, PLUNGE_SPARED);
		if (player instanceof ServerPlayer diver) {
			Crossing.through(diver, WhiteHoles.open(level, anchor.getBlockPos(), star.seed()));
		}
	}

	/** What lives goes through, and comes out on the other side. @return false when that cannot be written down: then it is spat out */
	private static boolean cross(ServerLevel level, StarAnchorBlockEntity anchor, Entity entity) {
		UUID hole = WhiteHoles.open(level, anchor.getBlockPos(), anchor.star().seed()).hole();
		Ledger ledger = WhiteHoles.ledger(level, hole);
		return ledger != null && Ledgers.isReady(hole) && WhiteHoles.swallow(level, ledger, hole, entity);
	}

	/** Around a hole, the picture of what was eaten goes on without it. */
	private static void show(ServerLevel level, StarAnchorBlockEntity anchor, ItemStack stack, Entity entity) {
		if (anchor.star() != null && anchor.star().stage() == StarStage.BLACK_HOLE && !stack.isEmpty()) {
			StarIndex.tell(level, new StarPayloads.Swallowed(anchor.getBlockPos(), stack.copyWithCount(1), entity.getBoundingBox().getCenter()));
		}
	}

	/** Whether a hungry hole may have it: what lies on show, what was lost by dying and what holds something stay where they are. */
	public static boolean mayBeTaken(ItemEntity item) {
		return concerned(item) && !holdsSomething(item.getItem()) && !GravityGlove.isOnShow(item) && !(item.getItem().getItem() instanceof StarSeedItem);
	}

	/** Never what hangs on a wall: for the game, pushing a frame tears it off. Never what somebody holds or rides. */
	private static boolean concerned(Entity entity) {
		if (entity.isRemoved() || entity.isSpectator() || entity.isPassenger() || entity.isVehicle() || GravityGlove.isHeld(entity)) {
			return false;
		}
		return entity instanceof ItemEntity ? !entity.entityTags().contains(KEEPSAKE)
				: entity instanceof LivingEntity || entity instanceof PrimedTnt || entity instanceof Projectile || entity instanceof LiftedBlockEntity block && !block.isPicture()
				// A drop leaves its star for good, unless somebody brings it back.
				|| entity instanceof StarDropEntity drop && drop.wasHandled();
	}

	/** Strong enough to win against the weight, so that what was thrown from the ground arrives. */
	private static void pull(Entity entity, Vec3 direction, double away) {
		entity.setDeltaMovement(entity.getDeltaMovement().scale(0.93).add(direction.scale(0.1 + 0.09 * (1 - away))));
		entity.syncVelocity = true;
		entity.resetFallDistance();
	}

	private static void meet(ServerLevel level, StarAnchorBlockEntity anchor, Entity entity, Vec3 from) {
		if (entity instanceof ItemEntity item && item.getItem().getItem() instanceof StarSeedItem seed) {
			if (anchor.plant(level, seed.seed())) {
				item.discard();
			} else {
				spit(level, entity, from);
			}
			return;
		}
		if (belongsToSomebody(entity)) {
			spit(level, entity, from);
			return;
		}
		if (entity instanceof LivingEntity && anchor.star() != null && anchor.star().stage() == StarStage.BLACK_HOLE) {
			if (!cross(level, anchor, entity)) {
				spit(level, entity, from);
			}
			return;
		}
		if (entity instanceof ItemEntity item) {
			show(level, anchor, item.getItem(), entity);
			swallow(level, anchor, item.getItem(), from);
		} else if (entity instanceof LiftedBlockEntity block) {
			show(level, anchor, new ItemStack(block.state().getBlock()), entity);
			swallow(level, anchor, new ItemStack(block.state().getBlock()), from);
		} else {
			anchor.feed(level, StarFoods.of(level.registryAccess(), entity), 1, from);
			if (entity instanceof Creeper creeper) {
				anchor.provoke(level, creeper.isPowered() ? CHARGED_DROPS : CREEPER_DROPS);
			}
		}
		entity.discard();
	}

	/** What one of these things is worth for a hole, as a mass. */
	public static double worth(ServerLevel level, StarAnchorBlockEntity anchor, ItemStack stack) {
		int burnTicks = stack.has(DataComponents.COOKING_FUEL) ? FireboxGeneratorBlockEntity.burnTime(level, anchor, stack) : 0;
		return StarAnchorBlockEntity.swallowed(StarFoods.of(level.registryAccess(), stack, burnTicks).meal()).mass();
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
		return entity instanceof Mob mob && (mob.isPersistenceRequired() || mob.isLeashed() || !mob.getItemBySlot(EquipmentSlot.SADDLE).isEmpty() || !mob.getItemBySlot(EquipmentSlot.BODY).isEmpty())
				|| entity instanceof AbstractChestedHorse horse && horse.hasChest();
	}

	/** Whether an item is worth a click made without thinking: on the menu or a fuel, and with nothing that makes it unique. */
	public static boolean isPlainFood(RegistryAccess registries, ItemStack stack) {
		StarFood food = StarFoods.listed(registries, stack);
		if (food == null && !stack.has(DataComponents.COOKING_FUEL) || holdsSomething(stack)) {
			return false;
		}
		return food != null && food.show() == StarFood.Show.NAMING || !stack.isDamageableItem() && !stack.isEnchanted() && !stack.has(DataComponents.CUSTOM_NAME);
	}

	/** What the gadgets of the mod remember for their owner: fuel, links, settings. */
	private static boolean remembers(ItemStack stack) {
		return stack.getOrDefault(ModComponents.JETPACK, JetpackState.EMPTY).fuel() > 0 || !stack.getOrDefault(ModComponents.MACHINE_LINKS, List.of()).isEmpty()
				|| stack.has(ModComponents.COPIED_FACES) || stack.has(ModComponents.AIMED_LENS);
	}

	/** Boxes, machines and batteries that are not empty must never vanish by mistake. */
	public static boolean holdsSomething(ItemStack stack) {
		return stack.getItem() instanceof StarSeedItem || remembers(stack) || stack.has(DataComponents.LODESTONE_TRACKER) || stack.has(DataComponents.BUCKET_ENTITY_DATA) || stack.is(ModTags.STAR_SPITS_ITEMS) || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.ENTITY_DATA) || stack.has(ModComponents.MACHINE_MEMORY)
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
		Burn burn = burn(player.getHealth(), player.getRemainingFireTicks());
		if (burn.fireSeconds > 0) {
			player.igniteForSeconds(burn.fireSeconds);
		}
		if (burn.damage > 0) {
			player.hurtServer(level, PlasmaAccident.damage(level, null), burn.damage);
		}
	}

	/** @param fireSeconds how long the clothes burn afterwards, one half heart per second */
	record Burn(float damage, int fireSeconds) {
	}

	/** What the star may take from somebody: the flames to come are counted first, so that they never take the last half heart. */
	static Burn burn(float health, int fireTicks) {
		int already = fireTicks <= 0 ? 0 : Math.ceilDiv(fireTicks, 20) + 1;
		float left = health - 1 - already;
		int more = Math.max(0, FIRE_SECONDS + 1 - already);
		boolean catches = left >= more;
		return new Burn(Math.clamp(left - (catches ? more : 0), 0, WORST_BURN), catches ? FIRE_SECONDS : 0);
	}
}
