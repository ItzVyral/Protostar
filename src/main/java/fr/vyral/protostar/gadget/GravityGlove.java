package fr.vyral.protostar.gadget;

import fr.vyral.protostar.gate.GateCoreBlockEntity;
import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.StarDropEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The gravity glove, entirely decided by the server. While the player keeps the use button down, a spring pulls the
 * thing in front of them: it lags behind, swings and overshoots, and heavy things more than light ones.
 */
public final class GravityGlove {
	public static final double RANGE = 10;
	public static final int GRAB_USE = 100;
	public static final int HOLD_USE = 4;
	public static final int THROW_USE = 300;
	private static final double MIN_DISTANCE = 2;
	private static final double MAX_DISTANCE = 9;
	private static final double MAX_SPEED = 1.2;
	/** The link breaks when the thing stays this far from where it should be, or out of sight. */
	private static final double MAX_GAP = 7;
	private static final int PATIENCE = 20;
	private static final double MAX_VOLUME = 12;
	private static final float MAX_HARDNESS = 50;
	private static final int WRITE_INTERVAL = 10;
	/** The delay that the game gives to the items that nobody may ever pick up. */
	private static final int NEVER = 32_767;

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	private static final List<ThrownThing> FLYING = new ArrayList<>();

	/** Why the glove closes on nothing. Told to the player once, when the button goes down. */
	public enum Refusal {
		NOTHING, NO_ENERGY, TOO_STRONG, TOO_BIG, UNMOVABLE, NOT_YOURS, PROTECTED, TAKEN;

		Component text() {
			return Component.translatable("message.protostar.glove_" + name().toLowerCase(Locale.ROOT));
		}
	}

	/** From the moment the use button goes down to the moment it goes up. */
	private static final class Session {
		private final ServerPlayer player;
		/** Remembered to pay for the last ticks once the hand holds something else. */
		private final ItemStack glove;
		private @Nullable Entity held;
		private double distance;
		private double mass;
		private Vec3 lastPosition = Vec3.ZERO;
		private Vec3 velocity = Vec3.ZERO;
		private int strained;
		private int age;
		/** After a throw, the glove waits for the button to be pressed again. */
		private boolean spent;
		private int energyDebt;
		/** When an item could have been picked up without the glove. */
		private long untouchableUntil;

		private Session(ServerPlayer player) {
			this.player = player;
			this.glove = player.getUseItem();
		}

		/** The button is down, and the hand still holds the very same glove. */
		private boolean stillHeldOut() {
			return GravityGloveItem.isUsedBy(player) && player.getItemInHand(player.getUsedItemHand()) == glove;
		}
	}

	private GravityGlove() {
	}

	public static void initialize() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!player.getItemInHand(hand).is(ModItems.GRAVITY_GLOVE) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			// Batteries and generators fill the glove, unless the player sneaks.
			if (!player.isShiftKeyDown() && level.getBlockState(hit.getBlockPos()).getBlock() instanceof MachineBlock machine && machine.kind().maxExtract() > 0) {
				return InteractionResult.PASS;
			}
			player.startUsingItem(hand);
			return InteractionResult.CONSUME;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!player.getItemInHand(hand).is(ModItems.GRAVITY_GLOVE) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			player.startUsingItem(hand);
			return InteractionResult.CONSUME;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!SESSIONS.containsKey(player.getUUID()) && GravityGloveItem.isUsedBy(player)) {
					SESSIONS.put(player.getUUID(), new Session(player));
				}
			}
			tickAll();
		});
		ServerPlayerEvents.LEAVE.register(GravityGlove::end);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			List.copyOf(SESSIONS.values()).forEach(session -> end(session.player));
			FLYING.clear();
		});
		EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
			Session session = SESSIONS.get(entity.getUUID());
			if (session != null && session.held != null) {
				ServerPlayNetworking.send(viewer, new GloveHoldPayload(entity.getId(), session.held.getId()));
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(GloveActionPayload.TYPE, (payload, context) -> act(context.player(), payload));
	}

	/** What a player holds with the glove, or null. */
	public static @Nullable Entity heldBy(Player player) {
		Session session = SESSIONS.get(player.getUUID());
		return session == null ? null : session.held;
	}

	/** Whether a player holds this right now. Nothing else may take it away. */
	public static boolean isHeld(Entity entity) {
		for (Session session : SESSIONS.values()) {
			if (session.held == entity) {
				return true;
			}
		}
		return false;
	}

	/** How far a player holds something, for the tests. */
	static double reach(Player player) {
		return SESSIONS.get(player.getUUID()).distance;
	}

	/** Starts, moves and ends every grip. */
	private static void tickAll() {
		for (Session session : List.copyOf(SESSIONS.values())) {
			tick(session);
		}
		FLYING.removeIf(thing -> !thing.tick());
	}

	// ---- Actions of the player

	/** Entry point of the packets. Nothing in them is trusted: they only act on what the server knows to be held. */
	public static void act(ServerPlayer player, GloveActionPayload payload) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.held == null || !session.stillHeldOut()) {
			return;
		}
		switch (payload.action()) {
			case THROW -> launch(session);
			case REACH -> session.distance = Math.clamp(session.distance + Math.clamp(payload.amount(), -3, 3) * 0.75, MIN_DISTANCE, MAX_DISTANCE);
			case TURN -> turn(session);
		}
	}

	private static void turn(Session session) {
		if (session.held instanceof LiftedBlockEntity block) {
			block.turn(session.player.isShiftKeyDown(), session.player.getDirection());
		} else if (session.held != null) {
			float turned = session.held.getYRot() + 45;
			session.held.setYRot(turned);
			session.held.setYHeadRot(turned);
			session.held.setYBodyRot(turned);
		}
		sound(session.player, ModSounds.WRENCH, 0.35F, 1.5F);
	}

	// ---- One tick of a grip

	private static void tick(Session session) {
		ServerPlayer player = session.player;
		if (player.isRemoved() || !player.isAlive() || !session.stillHeldOut()) {
			end(player);
			return;
		}
		session.age++;
		if (session.held == null) {
			if (!session.spent && (session.age == 1 || session.age % 3 == 0)) {
				Refusal refusal = grab(session, session.age == 1);
				if (refusal != null && session.age == 1) {
					player.sendOverlayMessage(refusal.text());
					sound(player, ModSounds.GLOVE_FAIL, 0.5F, 1);
				}
			}
			return;
		}
		Entity held = session.held;
		if (held.isRemoved() || !held.isAlive() || held.level() != player.level()) {
			letGo(session);
			return;
		}
		if (!spend(session, HOLD_USE)) {
			player.sendOverlayMessage(Refusal.NO_ENERGY.text());
			sound(player, ModSounds.GLOVE_FAIL, 0.6F, 0.8F);
			letGo(session);
			return;
		}
		pull(session, held);
	}

	private static void pull(Session session, Entity held) {
		ServerPlayer player = session.player;
		Vec3 center = held.getBoundingBox().getCenter();
		Vec3 wanted = player.getEyePosition().add(player.getLookAngle().scale(session.distance + held.getBbWidth() / 2));
		Vec3 gap = wanted.subtract(center);
		boolean hidden = player.level().clip(new ClipContext(player.getEyePosition(), center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, held)).getType() != HitResult.Type.MISS;
		session.strained = hidden || gap.length() > MAX_GAP ? session.strained + 1 : 0;
		if (session.strained > PATIENCE || gap.length() > MAX_GAP * 3) {
			letGo(session);
			return;
		}
		// What really happened since the last tick, walls included, feeds the spring.
		Vec3 moved = held.position().subtract(session.lastPosition);
		session.lastPosition = held.position();
		session.velocity = moved.scale(0.5).add(gap.scale(0.24 / (0.5 + 0.5 * session.mass)));
		if (session.velocity.length() > MAX_SPEED) {
			session.velocity = session.velocity.normalize().scale(MAX_SPEED);
		}
		// Its own gravity acts before it moves, except for creatures.
		double gravity = held instanceof LivingEntity ? 0 : held.getGravity();
		held.setDeltaMovement(session.velocity.add(0, gravity, 0));
		held.resetFallDistance();
		held.needsSync = true;
		if (held instanceof Creeper creeper && !creeper.isIgnited()) {
			// Too busy flying to blow up in the face of its captor.
			creeper.setTarget(null);
			creeper.setSwellDir(-1);
		}
		if (held instanceof ItemEntity item) {
			// Out of reach of the inventories while it is held, and never sooner than without the glove.
			item.setPickUpDelay((int) Math.max(10, session.untouchableUntil - player.level().getGameTime()));
		}
	}

	// ---- Grabbing

	/** Tries what is under the crosshair. While the button stays down, only creatures and items passing by are caught. */
	private static @Nullable Refusal grab(Session session, boolean blocksToo) {
		ServerPlayer player = session.player;
		if (!player.hasInfiniteMaterials() && GravityGloveItem.getStored(session.glove) < GRAB_USE + HOLD_USE) {
			return Refusal.NO_ENERGY;
		}
		Vec3 eyes = player.getEyePosition();
		Vec3 end = eyes.add(player.getLookAngle().scale(RANGE));
		BlockHitResult blockHit = player.level().clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 seen = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
		EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player.level(), player, eyes, seen, player.getBoundingBox().expandTowards(seen.subtract(eyes)).inflate(1), GravityGlove::catchable, 0.25F);
		if (entityHit != null) {
			Refusal refusal = refuse(player, entityHit.getEntity());
			if (refusal == null) {
				hold(session, entityHit.getEntity());
			}
			return refusal;
		}
		if (!blocksToo || blockHit.getType() == HitResult.Type.MISS) {
			return Refusal.NOTHING;
		}
		BlockPos pos = blockHit.getBlockPos();
		Refusal refusal = refuse(player, pos);
		if (refusal != null) {
			return refusal;
		}
		LiftedBlockEntity lifted = lift(player, pos);
		if (lifted == null) {
			return Refusal.PROTECTED;
		}
		hold(session, lifted);
		return null;
	}

	private static boolean catchable(Entity entity) {
		return entity.isAlive() && !entity.isSpectator() && (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof PrimedTnt || entity instanceof LiftedBlockEntity block && !block.isPicture() || entity instanceof StarDropEntity);
	}

	/** Why a player may not grab this creature or this item, or null. */
	public static @Nullable Refusal refuse(ServerPlayer player, Entity entity) {
		if (entity instanceof Player || entity.is(ModTags.GLOVE_IMMUNE_CREATURES)) {
			return Refusal.TOO_STRONG;
		}
		for (Entity passenger : entity.getIndirectPassengers()) {
			if (passenger instanceof Player) {
				return Refusal.TAKEN;
			}
		}
		if (entity.isPassenger() || SESSIONS.values().stream().anyMatch(session -> session.held == entity)) {
			return Refusal.TAKEN;
		}
		if (entity instanceof OwnableEntity pet && pet.getOwnerReference() != null && !pet.getOwnerReference().getUUID().equals(player.getUUID())) {
			return Refusal.NOT_YOURS;
		}
		if (entity instanceof ItemEntity item && isOnShow(item)) {
			// On display in a shop or a map. An item that was only just dropped is still a toy.
			return Refusal.UNMOVABLE;
		}
		if (entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight() > MAX_VOLUME) {
			return Refusal.TOO_BIG;
		}
		return player.level().mayInteract(player, entity.blockPosition()) ? null : Refusal.PROTECTED;
	}

	/** The game does not tell how long is left, but it writes it down. */
	/** Something on show, that nobody may take: a gadget must leave it as it is. */
	public static boolean isOnShow(ItemEntity item) {
		return pickUpDelay(item) == NEVER;
	}

	private static int pickUpDelay(ItemEntity item) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, item.registryAccess());
		item.saveWithoutId(output);
		return output.buildResult().getShortOr("PickupDelay", (short) 0);
	}

	/** Why a player may not lift this block, or null. */
	public static @Nullable Refusal refuse(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		float hardness = state.getDestroySpeed(level, pos);
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getCollisionShape(level, pos).isEmpty()) {
			return Refusal.NOTHING;
		}
		// Doors and beds are made of two blocks: half of one makes no sense.
		if (hardness < 0 || hardness > MAX_HARDNESS || state.is(ModTags.GLOVE_IMMUNE_BLOCKS) || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				|| state.hasProperty(BlockStateProperties.BED_PART) || state.getValueOrElse(BlockStateProperties.EXTENDED, false)) {
			return Refusal.UNMOVABLE;
		}
		return !player.mayBuild() || !level.mayInteract(player, pos) ? Refusal.PROTECTED : null;
	}

	/** Turns a block into an entity with all its content. Returns null when another mod forbids it. */
	static @Nullable LiftedBlockEntity lift(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(pos);
		BlockEntity blockEntity = level.getBlockEntity(pos);
		if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, blockEntity)) {
			PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, blockEntity);
			return null;
		}
		BlockState alone = state.trySetValue(BlockStateProperties.WATERLOGGED, false).trySetValue(BlockStateProperties.CHEST_TYPE, ChestType.SINGLE);
		CompoundTag content = blockEntity == null ? null : blockEntity.saveWithoutMetadata(level.registryAccess());
		LiftedBlockEntity lifted = LiftedBlockEntity.create(level, pos, alone, content, player);
		if (!level.addFreshEntity(lifted)) {
			return null;
		}
		// The content now belongs to the entity: the block must vanish without dropping it.
		if (blockEntity instanceof GateCoreBlockEntity gate) {
			gate.lifted();
		}
		level.removeBlockEntity(pos);
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
		return lifted;
	}

	private static void hold(Session session, Entity entity) {
		ServerPlayer player = session.player;
		spend(session, GRAB_USE);
		session.held = entity;
		session.mass = mass(entity);
		session.lastPosition = entity.position();
		session.strained = 0;
		session.distance = Math.clamp(player.getEyePosition().distanceTo(entity.getBoundingBox().getCenter()) - entity.getBbWidth() / 2, 2.5, 5);
		if (entity instanceof LiftedBlockEntity block) {
			block.setHeld(true);
			block.setOwner(player);
		}
		if (entity instanceof ItemEntity item) {
			session.untouchableUntil = player.level().getGameTime() + pickUpDelay(item);
		}
		FLYING.removeIf(thing -> thing.is(entity));
		tell(player, entity.getId());
		player.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), 14, entity.getBbWidth() / 2, entity.getBbHeight() / 3, entity.getBbWidth() / 2, 0.15);
		sound(player, ModSounds.GLOVE_GRAB, 0.8F, (float) (1.35 - 0.25 * session.mass));
		ModCriteria.MACHINE_EVENT.trigger(player, entity instanceof LiftedBlockEntity ? "block_lifted" : entity instanceof LivingEntity ? "creature_lifted" : "item_lifted");
	}

	/** Around 1 for a zombie or a stone, 0.4 for an item, almost 3 for obsidian. */
	private static double mass(Entity entity) {
		if (entity instanceof LiftedBlockEntity block) {
			return 0.8 + Math.max(0, block.state().getDestroySpeed(entity.level(), entity.blockPosition())) / 25;
		}
		return 0.35 + 0.6 * Math.cbrt(entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight());
	}

	// ---- Letting go

	private static void launch(Session session) {
		ServerPlayer player = session.player;
		Entity thing = session.held;
		if (!spend(session, THROW_USE)) {
			player.sendOverlayMessage(Refusal.NO_ENERGY.text());
			sound(player, ModSounds.GLOVE_FAIL, 0.6F, 0.8F);
			return;
		}
		Vec3 look = player.getLookAngle();
		double power = Math.min(2.6, 1.85 / (0.55 + 0.45 * session.mass));
		thing.setDeltaMovement(look.scale(power).add(session.velocity.scale(0.4)));
		thing.needsSync = true;
		FLYING.add(new ThrownThing(thing, player, session.mass));
		player.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, thing.getX(), thing.getY() + thing.getBbHeight() / 2, thing.getZ(), 24, 0.2, 0.2, 0.2, 0.6);
		sound(player, ModSounds.GLOVE_THROW, 1, (float) (1.25 - 0.25 * session.mass));
		ModCriteria.MACHINE_EVENT.trigger(player, thing instanceof Creeper ? "creeper_thrown" : "thing_thrown");
		session.spent = true;
		open(session);
	}

	/** Lets the thing go where its swing takes it, without a throw. */
	private static void letGo(Session session) {
		if (session.held != null && !session.held.isRemoved()) {
			session.held.setDeltaMovement(session.velocity.scale(0.9));
			session.held.needsSync = true;
			if (session.velocity.length() > 0.5) {
				FLYING.add(new ThrownThing(session.held, session.player, session.mass));
			}
			sound(session.player, ModSounds.GLOVE_RELEASE, 0.6F, 1);
		}
		session.spent = true;
		open(session);
	}

	private static void open(Session session) {
		if (session.held instanceof LiftedBlockEntity block) {
			block.setHeld(false);
		}
		session.held = null;
		writeEnergy(session);
		tell(session.player, GloveHoldPayload.NOTHING);
	}

	/** The button is up, or the player is gone in any way: what was held must be free before anything else. */
	public static void end(ServerPlayer player) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session != null && session.held != null) {
			letGo(session);
		}
		if (session != null) {
			writeEnergy(session);
		}
	}

	// ---- Energy. Written from time to time only: each change sends the item to everyone around.

	private static boolean spend(Session session, int amount) {
		if (session.player.hasInfiniteMaterials()) {
			return true;
		}
		if (GravityGloveItem.getStored(session.glove) < session.energyDebt + amount) {
			return false;
		}
		session.energyDebt += amount;
		if (session.age % WRITE_INTERVAL == 0 || amount > HOLD_USE) {
			writeEnergy(session);
		}
		return true;
	}

	private static void writeEnergy(Session session) {
		if (session.energyDebt > 0) {
			GravityGloveItem.drain(session.glove, session.energyDebt);
			session.energyDebt = 0;
		}
	}

	private static void tell(ServerPlayer player, int held) {
		GloveHoldPayload payload = new GloveHoldPayload(player.getId(), held);
		if (player.connection != null) {
			ServerPlayNetworking.send(player, payload);
		}
		PlayerLookup.tracking(player).forEach(viewer -> ServerPlayNetworking.send(viewer, payload));
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch * (0.95F + player.getRandom().nextFloat() * 0.1F));
	}
}
