package fr.vyral.protostar.dome;

import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.hole.Ledger;
import fr.vyral.protostar.hole.Ledgers;
import fr.vyral.protostar.hole.WhiteHoles;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.StarEater;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.Survivors;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Between the maths of a fight and the hall where it happens: who holds a helm, what was thrown, what lies on a cannon, and who is struck. */
public final class Laboratory {
	/** How far the hole slides, from the middle to its worst. */
	public static final double SLIDE = 14;
	/** Those who see the fight on their screen. */
	private static final double SEEN = 256;
	private static final double HALL = 58;
	/** What was thrown must have left the hand. */
	private static final int THROWN_TICKS = 8;
	/** A whole stack is a bigger bite, but not a feast. */
	private static final int BIG = 16;
	private static final int BIG_BITES = 3;
	private static final double LIFTED = 4;
	/** From the middle of the hole: where the jet takes somebody, just under the crown, and where it lets go. How wide it is there. */
	private static final double RIDE_FROM = 46;
	private static final double RIDE_TO = 250;
	private static final double RIDE_WIDE = 6;
	private static final double RIDE_SPEED = 3.2;
	private static final int RIDE_SPARED = 900;
	/** How far a strike throws somebody. */
	private static final double THROW = 1.5;
	private static final int SPARED = 120;
	/** Where the slag lies: on the balcony, before the foot of the cannon. */
	private static final double SLAG_AWAY = 44;
	private static final int SLAG_FLIGHT = HoleFight.Kind.SLAG.warning();
	private static final double PICTURE_GRAVITY = 0.05;
	private static final double PICTURE_DRAG = 0.98;

	private Laboratory() {
	}

	// ---- What the players do

	/** The helms that are held close enough to the console. */
	public static void helms(ServerLevel level, BlockPos anchor, HoleFight.Orders orders) {
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && HelmItem.isUsedBy(player) && HelmItem.reaches(anchor, player.position())) {
				if (HelmItem.isRaised(player)) {
					orders.raised++;
				} else {
					orders.pushes[HelmItem.side(anchor, player)]++;
				}
			}
		}
	}

	/** Everything that lies in the hall flies to the hole while it is hungry. What belongs to somebody stays. @return how many bites that makes */
	public static int bites(ServerLevel level, StarAnchorBlockEntity anchor) {
		int bites = 0;
		Vec3 middle = DomeShape.middle(anchor.getBlockPos());
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(middle, middle).inflate(HALL, 4, HALL).expandTowards(0, 60, 0), item -> item.tickCount >= THROWN_TICKS)) {
			ItemStack stack = item.getItem();
			if (item.position().subtract(middle).horizontalDistance() > HALL || !StarEater.mayBeTaken(item)) {
				continue;
			}
			bites += stack.getCount() >= BIG ? BIG_BITES : 1;
			StarIndex.tell(level, new StarPayloads.Swallowed(anchor.getBlockPos(), stack.copyWithCount(1), item.getBoundingBox().getCenter()));
			item.discard();
		}
		return bites;
	}

	/**
	 * Whoever flies into the upper jet, or is thrown into it, goes up with it, whole, and leaves it far above the dome with a feather's
	 * weight. It pushes the body and nothing else: what somebody wears flies as it always did.
	 *
	 * @param way where the jet goes
	 */
	public static void ride(ServerLevel level, Vec3 hole, Vec3 way) {
		Vec3 from = hole.add(way.scale(RIDE_FROM));
		Vec3 to = hole.add(way.scale(RIDE_TO));
		for (Entity entity : level.getEntities((Entity) null, new AABB(from, to).inflate(RIDE_WIDE), entity -> entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof Projectile)) {
			if (entity.isSpectator() || entity.isPassenger() || entity instanceof ItemEntity item && item.getItem().is(ModItems.QUASAR_SHARD)) {
				continue;
			}
			Vec3 away = entity.position().subtract(hole);
			double along = away.dot(way);
			Vec3 beside = away.subtract(way.scale(along));
			if (along < RIDE_FROM || along > RIDE_TO || beside.length() > RIDE_WIDE) {
				continue;
			}
			boolean leaves = along > RIDE_TO - RIDE_SPEED * 2;
			// It is held in the middle, then thrown out at the top.
			Vec3 out = beside.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : beside.normalize();
			entity.setDeltaMovement(leaves ? way.scale(1.2).add(out.scale(1.1)) : way.scale(RIDE_SPEED).subtract(beside.scale(0.12)));
			entity.syncVelocity = true;
			entity.resetFallDistance();
			if (entity instanceof LivingEntity rider) {
				Survivors.protect(level, rider, RIDE_SPARED);
				rider.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, RIDE_SPARED, 0, false, false, true));
				if (rider instanceof ServerPlayer player && leaves) {
					level.playSound(null, player.blockPosition(), ModSounds.STAR_JET, SoundSource.PLAYERS, 1, 1.4F);
				}
			}
		}
	}

	/** During the omen of a quasar, what lies in the hall leaves the ground, and stays there. Nothing is eaten that way. */
	public static void lift(ServerLevel level, BlockPos anchor) {
		Vec3 middle = DomeShape.middle(anchor);
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(middle, middle).inflate(HALL, 2, HALL).expandTowards(0, LIFTED, 0))) {
			double left = middle.y + LIFTED - item.getY();
			item.setDeltaMovement(item.getDeltaMovement().multiply(0.8, 0, 0.8).add(0, 0.04 + 0.05 * Math.clamp(left / LIFTED, 0, 1), 0));
			item.syncVelocity = true;
		}
	}

	// ---- The slag

	private static BlockPos slagPlace(BlockPos anchor, int side, int beside) {
		Vec3 out = DomeShape.out(DomeShape.angle(side));
		Vec3 at = out.scale(SLAG_AWAY).add(-out.z * beside, 0, out.x * beside);
		return anchor.offset((int) Math.round(at.x), (int) DomeShape.RINGS[DomeShape.MAIN][0] + 1, (int) Math.round(at.z));
	}

	private static @Nullable BlockPos freePlace(ServerLevel level, BlockPos anchor, int side) {
		for (int beside : new int[] {0, 1, -1, 2, -2, 3, -3}) {
			BlockPos place = slagPlace(anchor, side, beside);
			if (Cluster.isPresent(level, place) && level.getBlockState(place).canBeReplaced()) {
				return place;
			}
		}
		return null;
	}

	/** It is seen flying during the whole warning. */
	public static void throwSlag(ServerLevel level, BlockPos anchor, int side, Vec3 from) {
		BlockPos place = freePlace(level, anchor, side);
		if (place == null) {
			return;
		}
		Vec3 to = Vec3.atBottomCenterOf(place);
		double carried = (1 - Math.pow(PICTURE_DRAG, SLAG_FLIGHT)) / (1 - PICTURE_DRAG);
		double fallen = 0;
		double speed = 0;
		for (int tick = 0; tick < SLAG_FLIGHT; tick++) {
			speed -= PICTURE_GRAVITY;
			fallen += speed;
			speed *= PICTURE_DRAG;
		}
		fr.vyral.protostar.gadget.LiftedBlockEntity.picture(level, ModBlocks.SINGULAR_SLAG.defaultBlockState(), from, new Vec3((to.x - from.x) / carried, (to.y - from.y - fallen) / carried, (to.z - from.z) / carried), SLAG_FLIGHT);
	}

	public static void landSlag(ServerLevel level, BlockPos anchor, int side) {
		BlockPos place = freePlace(level, anchor, side);
		if (place != null) {
			level.setBlock(place, ModBlocks.SINGULAR_SLAG.defaultBlockState(), Block.UPDATE_ALL);
			sound(level, Vec3.atCenterOf(place), ModSounds.SLAG_LANDS, 6, 0.8F);
		}
	}

	/** Whether something still lies on a cannon. Broken, melted, blown up or carried away, it is all the same. */
	public static boolean hasSlag(ServerLevel level, BlockPos anchor, int side) {
		for (int beside = -3; beside <= 3; beside++) {
			BlockPos place = slagPlace(anchor, side, beside);
			if (!Cluster.isPresent(level, place) || level.getBlockState(place).is(ModBlocks.SINGULAR_SLAG)) {
				return true;
			}
		}
		return false;
	}

	/** The fight is over: nothing is left of it. */
	public static void sweep(ServerLevel level, BlockPos anchor) {
		for (int side = 0; side < DomeShape.SIDES; side++) {
			for (int beside = -3; beside <= 3; beside++) {
				BlockPos place = slagPlace(anchor, side, beside);
				if (Cluster.isPresent(level, place) && level.getBlockState(place).is(ModBlocks.SINGULAR_SLAG)) {
					level.setBlock(place, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	// ---- What it does to them

	/** Everybody in the hall who neither kneels nor stands behind a pylon. @return whether somebody was thrown away from the console */
	public static boolean strike(ServerLevel level, BlockPos anchor, Vec3 hole) {
		Vec3 middle = DomeShape.middle(anchor);
		boolean helm = false;
		for (ServerPlayer player : level.players()) {
			Vec3 from = player.position().subtract(middle);
			if (player.isSpectator() || player.getAbilities().flying && player.isCreative() || from.horizontalDistance() > HALL || from.y < -8 || from.y > DomeShape.CROWN_HEIGHT || player.isShiftKeyDown() || isBehindPylon(anchor, player.position(), hole)) {
				continue;
			}
			boolean close = HelmItem.reaches(anchor, player.position());
			helm |= close;
			Survivors.protect(level, player, SPARED);
			Vec3 away = player.position().subtract(hole).multiply(1, 0, 1);
			away = away.lengthSqr() < 0.25 ? Vec3.directionFromRotation(0, player.getYRot()).scale(-1) : away.normalize();
			// Those who stand on a walkway only fall on it.
			player.setDeltaMovement(close ? away.scale(THROW).add(0, 0.55, 0) : away.scale(0.35).add(0, 0.2, 0));
			player.syncVelocity = true;
			player.stopUsingItem();
			player.sendOverlayMessage(Component.translatable("message.protostar.fight.thrown"));
		}
		return helm;
	}

	/** Its nine blocks stand between them and the hole. */
	private static boolean isBehindPylon(BlockPos anchor, Vec3 feet, Vec3 hole) {
		Vec3 from = feet.subtract(DomeShape.middle(anchor)).multiply(1, 0, 1);
		Vec3 star = hole.subtract(DomeShape.middle(anchor)).multiply(1, 0, 1);
		for (var foot : Pylons.FEET) {
			Vec3 pylon = new Vec3(foot.getX(), 0, foot.getZ());
			Vec3 way = from.subtract(star);
			double length = way.length();
			if (length < 0.1) {
				continue;
			}
			double along = pylon.subtract(star).dot(way) / length;
			double beside = Math.abs(way.x * (pylon.z - star.z) - way.z * (pylon.x - star.x)) / length;
			if (along > 0 && along < length && length - along < 7 && beside < 1.1) {
				return true;
			}
		}
		return false;
	}

	/** It has torn a rib off, and eaten it with its cannon. They are not lost: like the rest, they come out on the other side. */
	public static void tear(ServerLevel level, StarAnchorBlockEntity anchor, int side) {
		BlockPos core = anchor.getBlockPos().above();
		BlockPos socket = core.offset(DomeBlueprint.socket(side));
		BlockState state = Cluster.isPresent(level, socket) ? level.getBlockState(socket) : Blocks.AIR.defaultBlockState();
		if (!state.is(ModBlocks.DOME_SOCKET)) {
			return;
		}
		Vec3 middle = DomeShape.middle(anchor.getBlockPos()).add(DomeShape.at(DomeShape.angle(side), 48, 30));
		// Whoever stood on its walkways comes down without a scratch.
		Survivors.protectAll(level, middle, 44, SPARED * 2);
		give(level, anchor, state.getValue(DomeSocketBlock.RIB), ModItems.DOME_RIB, socket);
		give(level, anchor, state.getValue(DomeSocketBlock.CANNON), ModItems.DOME_CANNON, socket);
		level.setBlock(socket, state.setValue(DomeSocketBlock.RIB, false).setValue(DomeSocketBlock.CANNON, false).setValue(DomeSocketBlock.LIT, false), Block.UPDATE_CLIENTS);
		sound(level, middle, ModSounds.DOME_TEARS, 8, 0.8F);
	}

	private static void give(ServerLevel level, StarAnchorBlockEntity anchor, boolean there, net.minecraft.world.item.Item item, BlockPos socket) {
		if (!there) {
			return;
		}
		ItemEntity thing = new ItemEntity(level, socket.getX() + 0.5, socket.getY() + 1.2, socket.getZ() + 0.5, new ItemStack(item));
		if (anchor.star() != null && anchor.star().stage() == fr.vyral.protostar.star.StarStage.BLACK_HOLE) {
			UUID hole = WhiteHoles.open(level, anchor.getBlockPos(), anchor.star().seed()).hole();
			Ledger ledger = WhiteHoles.ledger(level, hole);
			level.addFreshEntity(thing);
			if (ledger != null && Ledgers.isReady(hole) && WhiteHoles.swallow(level, ledger, hole, thing)) {
				return;
			}
			return;
		}
		level.addFreshEntity(thing);
	}

	// ---- What they are told

	public static void tell(ServerLevel level, FightView view) {
		Vec3 middle = Vec3.atCenterOf(view.anchor());
		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(middle, SEEN) && ServerPlayNetworking.canSend(player, FightView.TYPE)) {
				ServerPlayNetworking.send(player, view);
			}
		}
	}

	public static void sound(ServerLevel level, Vec3 place, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, place.x, place.y, place.z, sound, SoundSource.BLOCKS, volume, pitch);
	}

}
