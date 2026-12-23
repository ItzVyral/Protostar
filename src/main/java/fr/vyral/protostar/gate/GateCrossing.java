package fr.vyral.protostar.gate;

import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.StarPayloads;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Whoever goes through the middle of a gate. The whole way of each one since the last tick is looked at, and not only the
 * place where it is: under a sail, one is on the other side of the ball before anybody has seen it. Nothing is paid, and
 * nothing moves, before everything is known to be fine at the other end.
 */
public final class GateCrossing {
	private static final double MOUTH = 0.9;
	/** Everything within this distance is followed, so that its way is known when it reaches the middle. */
	private static final double WATCHED = 6;
	/** From the floor to the top of the ball: what rolls or trots under it goes through as well. */
	private static final double BELOW = 1.6;
	private static final double ABOVE = 1.4;
	/** How far from the other middle one comes out. The last ones are for those who are too wide for the first. */
	private static final double[] EXITS = {1.7, 1.3, 2.1, 1.1};
	private static final double LEAVING = 0.4;
	private static final int COOLDOWN = 20;
	private static final long CREATURE_PRICE = 5_000;
	private static final long ITEM_PRICE = 500;
	/** The animals of a player come along from this far. */
	private static final double COMPANY = 8;

	private final GateCoreBlockEntity gate;
	private Map<UUID, Vec3> places = new HashMap<>();
	/** Those that were pushed back: on their way out, they must not be taken for somebody who comes in from the other side. */
	private final Set<UUID> refused = new HashSet<>();

	GateCrossing(GateCoreBlockEntity gate) {
		this.gate = gate;
	}

	void forget() {
		places.clear();
		refused.clear();
	}

	void tick(ServerLevel level, GateCoreBlockEntity other, ServerLevel there) {
		Vec3 middle = gate.middle();
		Map<UUID, Vec3> now = new HashMap<>();
		for (Entity entity : level.getEntities((Entity) null, new AABB(middle, middle).inflate(WATCHED, 3, WATCHED), GateCrossing::mayCross)) {
			Vec3 place = entity.position();
			now.put(entity.getUUID(), place);
			if (refused.contains(entity.getUUID())) {
				if (place.subtract(middle).horizontalDistance() > MOUTH + LEAVING) {
					refused.remove(entity.getUUID());
				}
				continue;
			}
			Vec3 before = places.getOrDefault(entity.getUUID(), place.subtract(entity.getKnownMovement()));
			if (!entity.isRemoved() && !entity.isOnPortalCooldown() && through(middle, before, place, entity.getBbHeight())) {
				if (cross(level, other, there, entity, direction(middle, before, place, entity))) {
					now.remove(entity.getUUID());
				} else {
					refused.add(entity.getUUID());
				}
			}
		}
		places = now;
		refused.retainAll(now.keySet());
	}

	/** Whoever is carried goes with what carries it. What hangs on a wall, and what is stronger than a gate, stays. A thrown block only trusts these gates. */
	private static boolean mayCross(Entity entity) {
		return !entity.isPassenger() && !entity.isSpectator() && !GravityGlove.isHeld(entity)
				&& entity.getSelfAndPassengers().allMatch(one -> (one.canUsePortal(true) || one instanceof LiftedBlockEntity && one.isAlive()) && !one.typeHolder().is(ModTags.GATE_IMMUNE));
	}

	private static boolean through(Vec3 middle, Vec3 before, Vec3 now, double tall) {
		Vec3 way = now.subtract(before);
		double long_ = way.x * way.x + way.z * way.z;
		double part = long_ < 1.0E-8 ? 1 : Math.clamp(((middle.x - before.x) * way.x + (middle.z - before.z) * way.z) / long_, 0, 1);
		Vec3 closest = before.add(way.scale(part));
		return Mth.square(closest.x - middle.x) + Mth.square(closest.z - middle.z) < MOUTH * MOUTH && closest.y < middle.y + ABOVE && closest.y + tall > middle.y - BELOW;
	}

	/** Which way it was going, flat and one block long. */
	private static Vec3 direction(Vec3 middle, Vec3 before, Vec3 now, Entity entity) {
		Vec3 way = now.subtract(before).multiply(1, 0, 1);
		if (way.lengthSqr() < 1.0E-4) {
			way = middle.subtract(before).multiply(1, 0, 1);
		}
		return way.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, entity.getYRot()) : way.normalize();
	}

	/** @return whether it has left. Otherwise it was pushed back, and paid nothing */
	private boolean cross(ServerLevel level, GateCoreBlockEntity other, ServerLevel there, Entity entity, Vec3 way) {
		// The same height as here: whoever walks goes on walking.
		double high = Math.max(1, entity.getY() - gate.getBlockPos().getY());
		// Every player of the lot brings its own animals: on a horse or in a boat too.
		Map<Entity, ServerPlayer> company = company(level, entity, gate.middle());
		// Nothing moves before every one of them is known to fit at the other end, and to be paid for.
		Map<Entity, Vec3> exits = new LinkedHashMap<>();
		List<Entity> travellers = new ArrayList<>(List.of(entity));
		travellers.addAll(company.keySet());
		for (Entity one : travellers) {
			if (level != there && (!level.isAllowedToEnterPortal(there) || !one.canTeleport(level, there))) {
				refuse(entity, way, Component.translatable("message.protostar.gate_forbidden"));
				return false;
			}
			Vec3 exit = exit(there, other, one, way, one == entity ? high : 1);
			if (exit == null) {
				BlockPos blocked = BlockPos.containing(other.middle().add(way.scale(EXITS[0]))).atY(other.getBlockPos().getY() + 1);
				refuse(entity, way, Component.translatable("message.protostar.gate_blocked", blocked.getX() + " " + blocked.getY() + " " + blocked.getZ()));
				return false;
			}
			exits.put(one, exit);
		}
		long price = travellers.stream().mapToLong(GateCrossing::price).sum();
		if (!gate.pay(price)) {
			refuse(entity, way, Component.translatable("message.protostar.gate_hungry", price));
			return false;
		}
		letGo(entity, company.keySet());
		Entity arrived = send(level, there, entity, exits.get(entity), way);
		if (arrived == null) {
			refund(price);
			return false;
		}
		sound(level, there, other);
		arrived.getSelfAndPassengers().filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast).forEach(traveller -> {
			ServerPlayNetworking.send(traveller, new StarPayloads.Iris(false));
			ModCriteria.MACHINE_EVENT.trigger(traveller, "gate_crossed");
		});
		company.forEach((friend, owner) -> {
			if (follow(level, there, friend, owner, exits.get(friend), way) == null) {
				refund(price(friend));
			}
		});
		return true;
	}

	private void refund(long price) {
		gate.energy().setAmount(Math.min(gate.energy().capacity(), gate.energy().amount() + price));
	}

	/** Moves one for good, or not at all. In another dimension, what arrives is a new entity that remembers everything. */
	private static @Nullable Entity send(ServerLevel level, ServerLevel there, Entity entity, Vec3 exit, Vec3 way) {
		TeleportTransition transition = level == there
				// Its own speed and look are kept by its own computer: nobody feels a jolt.
				? new TeleportTransition(there, exit, Vec3.ZERO, 0, 0, Relative.union(Relative.ROTATION, Relative.DELTA), TeleportTransition.DO_NOTHING)
				: new TeleportTransition(there, exit, entity.getKnownMovement(), entity.getYRot(), entity.getXRot(), TeleportTransition.DO_NOTHING);
		Entity arrived = entity.teleport(transition);
		if (arrived != null) {
			arrived.setPortalCooldown(COOLDOWN);
			if (arrived instanceof LiftedBlockEntity block) {
				block.arrived(there, BlockPos.containing(exit.add(way.scale(3))));
			}
		}
		return arrived;
	}

	private static @Nullable Vec3 exit(ServerLevel there, GateCoreBlockEntity other, Entity entity, Vec3 way, double high) {
		Vec3 straight = Math.abs(way.x) > Math.abs(way.z) ? new Vec3(Math.signum(way.x), 0, 0) : new Vec3(0, 0, Math.signum(way.z));
		for (Vec3 out : new Vec3[] {way, straight}) {
			for (double away : EXITS) {
				Vec3 place = Vec3.atBottomCenterOf(other.getBlockPos()).add(out.x * away, high, out.z * away);
				AABB box = entity.getBoundingBox().move(place.subtract(entity.position()));
				if (there.getWorldBorder().isWithinBounds(box) && there.noCollision(entity, box.deflate(1.0E-3))) {
					return place;
				}
			}
		}
		return null;
	}

	private static long price(Entity entity) {
		return entity.getSelfAndPassengers().mapToLong(one -> one instanceof LivingEntity ? CREATURE_PRICE : ITEM_PRICE).sum();
	}

	/** Pushed back gently, with the reason. It costs nothing. */
	private static void refuse(Entity entity, Vec3 way, Component reason) {
		entity.setDeltaMovement(way.scale(-0.45).add(0, 0.12, 0));
		entity.syncVelocity = true;
		entity.getSelfAndPassengers().filter(ServerPlayer.class::isInstance).forEach(player -> ((ServerPlayer) player).sendOverlayMessage(reason));
	}

	private void sound(ServerLevel level, ServerLevel there, GateCoreBlockEntity other) {
		gate.sound(level, ModSounds.GATE_CROSSED, 1, 1);
		other.sound(there, ModSounds.GATE_CROSSED, 1, 0.9F);
	}

	// ---- Those who come along

	/** The animals that follow a player, and those at the end of a lead: nobody is left behind by surprise. Each with its player. */
	private static Map<Entity, ServerPlayer> company(ServerLevel level, Entity entity, Vec3 around) {
		Map<Entity, ServerPlayer> company = new LinkedHashMap<>();
		List<ServerPlayer> players = entity.getSelfAndPassengers().filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast).toList();
		for (ServerPlayer player : players) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(around, around).inflate(COMPANY), GateCrossing::mayCross)) {
				boolean pet = mob instanceof TamableAnimal animal && animal.isOwnedBy(player) && !animal.isOrderedToSit() && !animal.isLeashed();
				if (mob != entity && (pet || mob.getLeashHolder() == player)) {
					company.putIfAbsent(mob, player);
				}
			}
		}
		return company;
	}

	/** A lead never stretches from one world to another. What is tied to somebody who leaves, rider or passenger, falls on the ground, except the animals that follow. */
	static void letGo(Entity entity, Set<Entity> company) {
		entity.getSelfAndPassengers().forEach(one -> {
			if (one instanceof Leashable leashed && leashed.isLeashed()) {
				leashed.dropLeash();
			}
			for (Leashable tied : Leashable.leashableLeashedTo(one)) {
				if (!company.contains((Entity) tied)) {
					tied.dropLeash();
				}
			}
		});
	}

	/**
	 * A player goes to another world for good, with what carries them and the animals that follow. For the ways that are not gates: nobody pays.
	 *
	 * @return everybody who has arrived, the player and those who rode with them first. Empty when nobody could leave
	 */
	public static List<Entity> bring(ServerPlayer player, ServerLevel there, Vec3 exit, float turn, float tilt) {
		ServerLevel level = player.level();
		Entity whole = player.getRootVehicle();
		Map<Entity, ServerPlayer> company = company(level, whole, whole.position());
		letGo(whole, company.keySet());
		whole.setYRot(turn);
		whole.setXRot(tilt);
		whole.setDeltaMovement(Vec3.ZERO);
		Entity arrived = whole.teleport(new TeleportTransition(there, exit, Vec3.ZERO, turn, tilt, TeleportTransition.DO_NOTHING));
		if (arrived == null) {
			return List.of();
		}
		List<Entity> everybody = new ArrayList<>(arrived.getSelfAndPassengers().toList());
		company.forEach((friend, owner) -> {
			if (friend.canTeleport(level, there) && follow(level, there, friend, owner, exit, Vec3.ZERO) instanceof Entity come) {
				come.getSelfAndPassengers().forEach(everybody::add);
			}
		});
		everybody.forEach(Entity::resetFallDistance);
		return everybody;
	}

	/** Known to fit. @return what has arrived, or null when it could not leave */
	private static @Nullable Entity follow(ServerLevel level, ServerLevel there, Entity friend, ServerPlayer player, Vec3 exit, Vec3 way) {
		boolean led = friend instanceof Leashable leashed && leashed.isLeashed();
		if (led) {
			((Leashable) friend).removeLeash();
		}
		Entity arrived = send(level, there, friend, exit, way);
		if (led && (arrived == null ? friend : arrived) instanceof Leashable leashed) {
			leashed.setLeashedTo(player, true);
			if (arrived == null) {
				// It could not leave after all: its lead is on the ground, not lost.
				leashed.dropLeash();
			}
		}
		return arrived;
	}
}
