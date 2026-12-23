package fr.vyral.protostar.gadget;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.StarDropEntity;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import fr.vyral.protostar.star.StarTicket;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * The light of a star, called down on a hill. The server aims from where the player really looks, asks every right again
 * when the button goes up, and once more when the light falls.
 */
public final class OrbitalHammer {
	public static final int USE = 100_000;
	public static final double RANGE = 128;
	/** The ring closes: before, letting go does nothing. */
	public static final int CLOSING = 30;
	/** From the call to the light: the time to run. */
	public static final int FALL = 50;
	public static final int COOLDOWN = 600;
	private static final double STAR_REACH = 1_024;
	private static final double RING_SPARED = 20;
	private static final double CALM = 0.6;
	private static final double STABILITY = 0.15;
	private static final double MASS = 0.5;
	private static final int BLOCKS_PER_TICK = 64;
	/** Around the hole, how far something that somebody built keeps the ground as it is. */
	private static final int BUILT_REACH = 4;
	private static final double SEEN = 320;

	/** What falls, for each age of the star. */
	public enum Style {
		COLUMN(3, 4, 40, 1),
		GIANT(5, 5, 60, 1),
		/** Six quick strokes in a row. */
		ROW(2, 2, 15, 6);

		public static final int STROKE_INTERVAL = 5;
		public static final double ROW_LENGTH = 18;
		private final int radius;
		private final int depth;
		private final float damage;
		private final int strokes;

		Style(int radius, int depth, float damage, int strokes) {
			this.radius = radius;
			this.depth = depth;
			this.damage = damage;
			this.strokes = strokes;
		}

		public int radius() {
			return radius;
		}

		/** How far down it digs. */
		public int depth() {
			return depth;
		}

		public int strokes() {
			return strokes;
		}

		/** Where a stroke of the row falls, from the point that was aimed at. */
		public Vec3 stroke(int number, float angle) {
			double along = strokes == 1 ? 0 : (number / (strokes - 1.0) - 0.5) * ROW_LENGTH;
			return new Vec3(-Math.sin(angle) * along, 0, Math.cos(angle) * along);
		}
	}

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	private static final List<Call> CALLS = new ArrayList<>();
	private static final List<Hole> HOLES = new ArrayList<>();

	/** From the moment the use button goes down to the moment it goes up. */
	private static final class Session {
		private final ServerPlayer player;
		private final ItemStack hammer;
		private int age;
		private @Nullable Vec3 target;
		private @Nullable String refusal;
		private boolean told = true;

		private Session(ServerPlayer player) {
			this.player = player;
			this.hammer = player.getUseItem();
		}
	}

	/** The light is on its way. */
	private static final class Call {
		private final ServerLevel level;
		private final UUID owner;
		private final BlockPos anchor;
		private final Vec3 target;
		private final Style style;
		private final float angle;
		private int age;
		private final Set<Entity> struck = new HashSet<>();

		private Call(ServerPlayer owner, BlockPos anchor, Vec3 target, Style style, float angle) {
			this.level = owner.level();
			this.owner = owner.getUUID();
			this.anchor = anchor;
			this.target = target;
			this.style = style;
			this.angle = angle;
		}
	}

	/** Blocks that melt a few at a time. */
	private static final class Hole {
		private final ServerLevel level;
		private final UUID owner;
		private final Deque<BlockPos> blocks;

		private Hole(ServerLevel level, UUID owner, Deque<BlockPos> blocks) {
			this.level = level;
			this.owner = owner;
			this.blocks = blocks;
		}
	}

	private OrbitalHammer() {
	}

	public static void initialize() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!stack.is(ModItems.ORBITAL_HAMMER) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			// A battery fills it, an anchor gives it another star. Everything else is a target.
			if (!player.isShiftKeyDown() && level.getBlockState(hit.getBlockPos()).getBlock() instanceof fr.vyral.protostar.machine.MachineBlock machine && machine.kind().maxExtract() > 0) {
				return InteractionResult.PASS;
			}
			InteractionResult result = stack.use(level, player, hand);
			return level.isClientSide() ? InteractionResult.CONSUME : result;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!SESSIONS.containsKey(player.getUUID()) && OrbitalHammerItem.isUsedBy(player)) {
					SESSIONS.put(player.getUUID(), new Session(player));
					player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.HAMMER_AIM, SoundSource.PLAYERS, 0.8F, 1);
				}
			}
			List.copyOf(SESSIONS.values()).forEach(OrbitalHammer::tick);
			CALLS.removeIf(call -> !fall(call));
			HOLES.removeIf(hole -> !dig(hole));
		});
		ServerPlayerEvents.LEAVE.register(player -> SESSIONS.remove(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			SESSIONS.clear();
			CALLS.clear();
			HOLES.clear();
		});
	}

	// ---- Aiming

	private static void tick(Session session) {
		ServerPlayer player = session.player;
		if (player.isRemoved() || !player.isAlive()) {
			SESSIONS.remove(player.getUUID());
			return;
		}
		if (!OrbitalHammerItem.isUsedBy(player) || player.getUseItem() != session.hammer) {
			SESSIONS.remove(player.getUUID());
			return;
		}
		aim(session);
		session.age++;
		boolean allowed = session.refusal == null;
		if (allowed != session.told) {
			session.told = allowed;
			HammerPayloads.Aim payload = new HammerPayloads.Aim(player.getId(), allowed);
			send(player, payload);
			PlayerLookup.tracking(player).forEach(viewer -> send(viewer, payload));
		}
		if (!allowed && session.age % 20 == 5) {
			player.sendOverlayMessage(Component.translatable("message.protostar.hammer_" + session.refusal));
		}
		if (session.age == CLOSING && allowed) {
			player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.HAMMER_READY, SoundSource.PLAYERS, 0.8F, 1);
		}
	}

	private static void send(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
		if (player.connection != null && ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** The point under the eyes of a player, or null in the sky. Never looks into a place that is not loaded: the game would wake it up. */
	public static @Nullable Vec3 target(Player player, float partialTick) {
		Vec3 eyes = player.getEyePosition(partialTick);
		Vec3 look = player.getViewVector(partialTick);
		double reach = 0;
		while (reach < RANGE && player.level().hasChunkAt(BlockPos.containing(eyes.add(look.scale(reach + 2))))) {
			reach += 2;
		}
		if (reach == 0) {
			return null;
		}
		BlockHitResult hit = player.level().clip(new ClipContext(eyes, eyes.add(look.scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
	}

	private static void aim(Session session) {
		ServerPlayer player = session.player;
		ServerLevel level = player.level();
		StarLink link = StarLink.of(session.hammer);
		if (link != null && link.anchor().dimension() == level.dimension() && session.age % StarTicket.RENEWAL == 0 && link.anchor().pos().closerToCenterThan(player.position(), STAR_REACH)) {
			// The star wakes up while the ring closes.
			StarTicket.renew(level, link.anchor().pos());
		}
		session.target = target(player, 1);
		session.refusal = refusal(player, session.hammer, link, session.target);
	}

	/** Why the light would not fall there, or null. */
	static @Nullable String refusal(ServerPlayer player, ItemStack hammer, @Nullable StarLink link, @Nullable Vec3 target) {
		ServerLevel level = player.level();
		if (link == null) {
			return "unbound";
		}
		if (link.anchor().dimension() != level.dimension() || !link.anchor().pos().closerToCenterThan(player.position(), STAR_REACH)) {
			return "far";
		}
		StarView star = StarIndex.of(level).at(link.anchor().pos());
		if (star == null || !star.phase().alight()) {
			return "out";
		}
		if (star.stage() == StarStage.PROTOSTAR) {
			return "young";
		}
		if (star.phase() != StarPhase.BURNING || star.stability() < CALM) {
			return "tired";
		}
		if (!level.mayInteract(player, link.anchor().pos())) {
			return "not_yours";
		}
		if (player.getCooldowns().isOnCooldown(hammer)) {
			return "cooling";
		}
		if (target == null) {
			return "sky";
		}
		for (StarView other : StarIndex.of(level).stars()) {
			if (Vec3.atCenterOf(other.anchor()).subtract(target).horizontalDistance() < RING_SPARED) {
				return "ring";
			}
		}
		return !player.mayBuild() || !level.mayInteract(player, BlockPos.containing(target)) ? "protected" : null;
	}

	// ---- Calling

	/** The button goes up. Nothing falls if the ring had no time to close. */
	static void released(ServerPlayer player) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session == null || session.age < CLOSING || player.getUseItem() != session.hammer) {
			return;
		}
		String refusal = call(player, session.hammer, target(player, 1));
		if (refusal != null) {
			player.sendOverlayMessage(Component.translatable("message.protostar.hammer_" + refusal));
			player.level().playSound(null, player.blockPosition(), ModSounds.GLOVE_FAIL, SoundSource.PLAYERS, 0.5F, 0.9F);
		}
	}

	/** Calls the light, once everything has been asked again. Returns why it does not come, or null. */
	static @Nullable String call(ServerPlayer player, ItemStack hammer, @Nullable Vec3 target) {
		ServerLevel level = player.level();
		StarLink link = StarLink.of(hammer);
		String refusal = refusal(player, hammer, link, target);
		StarAnchorBlockEntity anchor = refusal == null ? awake(level, link.anchor().pos()) : null;
		if (refusal == null && anchor == null) {
			refusal = "waking";
		}
		if (refusal == null && anchor.star().stabilityLeft() < CALM) {
			refusal = "tired";
		}
		if (refusal == null && !player.hasInfiniteMaterials() && OrbitalHammerItem.getStored(hammer) < USE) {
			refusal = "no_energy";
		}
		if (refusal != null) {
			return refusal;
		}
		if (!player.hasInfiniteMaterials()) {
			hammer.set(EnergyStorage.ENERGY_COMPONENT, OrbitalHammerItem.getStored(hammer) - USE);
		}
		player.getCooldowns().addCooldown(hammer, COOLDOWN);
		anchor.star().eat(new StarState.Meal(-MASS, 0, -STABILITY));
		anchor.setChanged();
		StarView star = StarIndex.of(level).at(link.anchor().pos());
		float angle = player.getYRot() * (float) (Math.PI / 180);
		CALLS.add(new Call(player, star.anchor(), target, star.hammer(), angle));
		HammerPayloads.Strike payload = new HammerPayloads.Strike(star.anchor(), target, level.getGameTime(), star.hammer(), StarLink.to(level, star).color(), angle);
		for (ServerPlayer viewer : PlayerLookup.around(level, target, SEEN)) {
			send(viewer, payload);
		}
		level.playSound(null, BlockPos.containing(target), ModSounds.HAMMER_FALL, SoundSource.PLAYERS, 6, 1);
		return null;
	}

	private static @Nullable StarAnchorBlockEntity awake(ServerLevel level, BlockPos pos) {
		return Cluster.isPresent(level, pos) && level.getBlockEntity(pos) instanceof StarAnchorBlockEntity anchor && anchor.star() != null && !anchor.asleep() && anchor.star().phase() == StarPhase.BURNING ? anchor : null;
	}

	// ---- Falling

	/** Returns false once it is over. */
	private static boolean fall(Call call) {
		call.age++;
		int stroke = call.age - FALL;
		if (stroke < 0) {
			return true;
		}
		if (stroke % Style.STROKE_INTERVAL == 0) {
			int number = stroke / Style.STROKE_INTERVAL;
			strike(call, call.target.add(call.style.stroke(number, call.angle)));
			return number + 1 < call.style.strokes;
		}
		return true;
	}

	private static void strike(Call call, Vec3 aimed) {
		ServerLevel level = call.level;
		if (!Cluster.isPresent(level, BlockPos.containing(aimed))) {
			return;
		}
		Vec3 target = call.style == Style.ROW ? onGround(level, aimed) : aimed;
		level.sendParticles(ParticleTypes.LAVA, true, true, target.x, target.y + 0.5, target.z, 30, call.style.radius / 2.0, 0.3, call.style.radius / 2.0, 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, target.x, target.y + 0.5, target.z, 40, call.style.radius / 1.5, 0.4, call.style.radius / 1.5, 0.05);
		level.playSound(null, BlockPos.containing(target), ModSounds.HAMMER_STRIKE, SoundSource.PLAYERS, call.style == Style.ROW ? 4 : 8, call.style == Style.ROW ? 1.3F : 0.8F);
		// Whoever called it may have left: then it is only light. Nobody else can answer for what it would break.
		ServerPlayer owner = level.getServer().getPlayerList().getPlayer(call.owner);
		if (owner == null || owner.level() != level || !owner.isAlive()) {
			return;
		}
		hurt(call, owner, target);
		if (ProtostarConfig.get().hammerBreaksBlocks()) {
			open(call, owner, BlockPos.containing(target.x, target.y - 0.01, target.z));
		}
		ModCriteria.MACHINE_EVENT.trigger(owner, "hammer_struck");
	}

	/** The strokes of a pulsar follow the hill. */
	private static Vec3 onGround(ServerLevel level, Vec3 aimed) {
		Vec3 above = aimed.add(0, 8, 0);
		BlockHitResult hit = level.clip(new ClipContext(above, aimed.add(0, -12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS || hit.isInside() ? aimed : hit.getLocation();
	}

	private static void hurt(Call call, ServerPlayer owner, Vec3 target) {
		ServerLevel level = call.level;
		double reach = call.style.radius + 2;
		for (Entity entity : level.getEntities((Entity) null, new AABB(target, target).inflate(reach + 4, 6, reach + 4))) {
			double away = entity.position().subtract(target).horizontalDistance();
			if (entity instanceof StarDropEntity drop) {
				drop.reheat();
			} else if (entity instanceof LivingEntity victim && victim.isAlive() && !victim.isSpectator()) {
				if (away <= reach) {
					hurt(call, owner, victim, target, 1 - away / (reach + 1));
				} else if (victim instanceof Creeper creeper && away <= reach + 4 && !creeper.isPowered()) {
					charge(level, creeper, owner);
				}
			}
		}
	}

	private static void hurt(Call call, ServerPlayer owner, LivingEntity victim, Vec3 target, double strength) {
		if (victim == owner) {
			// Up, and not dead: the best way to open a sail.
			victim.setDeltaMovement(victim.getDeltaMovement().multiply(0.5, 0, 0.5).add(0, 1.9, 0));
			victim.syncVelocity = true;
			victim.resetFallDistance();
			// Landing at the bottom of its own hole costs nothing. Falling further does, as after a wind charge.
			victim.setIgnoreFallDamageFromCurrentImpulse(true, new Vec3(victim.getX(), Math.min(victim.getY(), target.y) - call.style.depth - 2, victim.getZ()));
			ModCriteria.MACHINE_EVENT.trigger(owner, "hammer_jump");
			return;
		}
		if (!call.struck.add(victim) && call.style != Style.ROW || spared(victim)
				|| victim instanceof Player player && (!ProtostarConfig.get().hammerHurtsPlayers() || !owner.canHarmPlayer(player) || player.isCreative())
				|| AttackEntityCallback.EVENT.invoker().interact(owner, call.level, InteractionHand.MAIN_HAND, victim, new EntityHitResult(victim)) != InteractionResult.PASS) {
			return;
		}
		victim.igniteForSeconds(4);
		victim.hurtServer(call.level, PlasmaAccident.damage(call.level, owner), (float) (call.style.damage * strength));
		Vec3 away = victim.position().subtract(target).multiply(1, 0, 1).normalize();
		victim.push(away.x * 0.9 * strength, 0.5 * strength, away.z * 0.9 * strength);
		victim.syncVelocity = true;
	}

	/** What belongs to somebody, or lives with people: the light goes around it. */
	private static boolean spared(LivingEntity victim) {
		return victim instanceof AbstractVillager || victim instanceof ArmorStand || victim.hasCustomName() || victim instanceof OwnableEntity pet && pet.getOwnerReference() != null
				|| victim instanceof Mob mob && (mob.isLeashed() || !mob.getItemBySlot(EquipmentSlot.SADDLE).isEmpty() || !mob.getItemBySlot(EquipmentSlot.BODY).isEmpty() || !(mob instanceof Enemy) && mob.isPersistenceRequired());
	}

	/** Like a lightning bolt that would have fallen just beside it. */
	private static void charge(ServerLevel level, Creeper creeper, ServerPlayer owner) {
		if (spared(creeper) || AttackEntityCallback.EVENT.invoker().interact(owner, level, InteractionHand.MAIN_HAND, creeper, new EntityHitResult(creeper)) != InteractionResult.PASS) {
			return;
		}
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
		if (bolt != null) {
			float health = creeper.getHealth();
			creeper.thunderHit(level, bolt);
			creeper.clearFire();
			creeper.setHealth(health);
			ModCriteria.MACHINE_EVENT.trigger(owner, "creeper_charged");
		}
	}

	// ---- Digging

	private static void open(Call call, ServerPlayer owner, BlockPos middle) {
		ServerLevel level = call.level;
		int radius = call.style.radius;
		if (somethingBuilt(level, middle, radius + BUILT_REACH)) {
			owner.sendOverlayMessage(Component.translatable("message.protostar.hammer_built"));
			return;
		}
		List<BlockPos> blocks = new ArrayList<>();
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				double away = Math.sqrt(x * x + z * z) / (radius + 0.5);
				if (away > 1) {
					continue;
				}
				// A bowl, with a border that nobody could have drawn with a compass.
				double depth = call.style.depth * (1 - away * away) + level.getRandom().nextDouble() * 0.9;
				for (int y = radius + 1; y >= -Math.round(depth) + 1; y--) {
					blocks.add(middle.offset(x, y, z));
				}
			}
		}
		Util.shuffle(blocks, level.getRandom());
		// From the top, so that nothing hangs in the air while it melts.
		blocks.sort((a, b) -> b.getY() - a.getY());
		HOLES.add(new Hole(level, call.owner, new ArrayDeque<>(blocks)));
	}

	/** Planks, bricks, torches, chests, machines: where people live, the ground stays as it is. */
	private static boolean somethingBuilt(ServerLevel level, BlockPos middle, int reach) {
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -reach, -reach), middle.offset(reach, reach, reach))) {
			if (!level.hasChunkAt(pos) || level.getBlockState(pos).is(ModTags.BUILT)) {
				return true;
			}
		}
		for (int x = middle.getX() - reach >> 4; x <= middle.getX() + reach >> 4; x++) {
			for (int z = middle.getZ() - reach >> 4; z <= middle.getZ() + reach >> 4; z++) {
				if (!level.hasChunk(x, z)) {
					return true;
				}
				for (BlockEntity built : level.getChunk(x, z).getBlockEntities().values()) {
					if (built.getBlockPos().closerThan(middle, reach + 1) && !built.getBlockState().is(Blocks.SPAWNER)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private static boolean dig(Hole hole) {
		ServerPlayer owner = hole.level.getServer().getPlayerList().getPlayer(hole.owner);
		if (owner == null || owner.level() != hole.level) {
			return false;
		}
		for (int count = 0; count < BLOCKS_PER_TICK && !hole.blocks.isEmpty();) {
			BlockPos pos = hole.blocks.poll();
			count += dig(hole.level, owner, pos) ? 1 : 0;
		}
		return !hole.blocks.isEmpty();
	}

	/** One block, with every right asked for, exactly as if the lance did it. */
	private static boolean dig(ServerLevel level, ServerPlayer owner, BlockPos pos) {
		if (!Cluster.isPresent(level, pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		boolean vaporizes = state.is(ModTags.LANCE_VAPORIZES) || state.is(ModTags.HAMMER_CLEARS);
		if (!vaporizes && !state.is(ModTags.LANCE_MELTS) || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.getValueOrElse(BlockStateProperties.PERSISTENT, false) || !owner.mayBuild() || !level.mayInteract(owner, pos)) {
			return false;
		}
		if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, owner, pos, state, null)) {
			PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, owner, pos, state, null);
			return false;
		}
		PlasmaLance.melt(level, owner, pos, state, vaporizes);
		PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, owner, pos, state, null);
		return true;
	}
}
