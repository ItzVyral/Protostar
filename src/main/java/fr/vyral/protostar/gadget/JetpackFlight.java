package fr.vyral.protostar.gadget;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The server burns the fuel and handles the landings, from the keys it already knows.
 * The player's own client moves the player, as the game does for walking.
 */
public final class JetpackFlight {
	/** Droplets per tick: a full jetpack lasts about forty seconds of full thrust, or two minutes of hovering. */
	public static final int THRUST_USE = 810;
	public static final int HOVER_USE = 270;
	/** Droplets for each point of damage that a landing would have done: a deadly fall takes about a tenth of what it holds. */
	public static final int CUSHION_USE = 3_600;
	/** Below these parts of the whole, the player is warned once, then without a break. */
	public static final float LOW = 0.25F;
	public static final float NEARLY_DRY = 0.1F;
	private static final int WRITE_INTERVAL = 10;
	private static final float SLAM_MIN_DAMAGE = 3;
	/** Vertical speed, in blocks per tick, from which falling is over. Hover sinks more slowly than this. */
	private static final double BRAKED_SPEED = -0.5;

	/** Fuel burnt but not written yet: writing it every tick would send the item to everyone around every tick. */
	private static final Map<ServerPlayer, Integer> PENDING = new WeakHashMap<>();

	public enum Mode {
		OFF, THRUST, HOVER
	}

	private JetpackFlight() {
	}

	/** Shared by both sides, so that the client never flies on fuel the server does not see. */
	public static Mode mode(Player player, ItemStack jetpack, boolean jump) {
		return mode(player, jetpack, jump, player.onGround());
	}

	/** What the engine burns in one tick, in droplets, with the setting of this world. */
	public static int use(Mode mode) {
		return Math.round((mode == Mode.THRUST ? THRUST_USE : mode == Mode.HOVER ? HOVER_USE : 0) * ProtostarConfig.get().jetpackFuelUse());
	}

	/** How long this much fuel lasts, in ticks. */
	public static int ticksLeft(long fuel, Mode mode) {
		return (int) (fuel / Math.max(1, use(mode)));
	}

	private static Mode mode(Player player, ItemStack jetpack, boolean jump, boolean grounded) {
		if (jetpack.isEmpty() || grounded || player.getAbilities().flying || player.isFallFlying() || player.isPassenger() || player.isInWater() || player.isSpectator()) {
			return Mode.OFF;
		}
		JetpackState state = JetpackItem.state(jetpack);
		if (state.fuel() <= 0) {
			return Mode.OFF;
		}
		return jump ? Mode.THRUST : state.hovering() ? Mode.HOVER : Mode.OFF;
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(JetpackFlight::tick));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player && source.is(DamageTypeTags.IS_FALL) && land(player, amount)));
		ServerPlayNetworking.registerGlobalReceiver(ToggleHoverPayload.TYPE, (payload, context) -> toggleHover(context.player()));
	}

	static void tick(ServerPlayer player) {
		ItemStack jetpack = JetpackItem.wornBy(player);
		if (jetpack.isEmpty()) {
			// What is not written yet is kept, and paid by the next jetpack worn.
			return;
		}
		// "On the ground" comes from the client: believed only with something within one block below, wide enough for any lag.
		boolean grounded = player.onGround() && !player.level().noCollision(player, player.getBoundingBox().expandTowards(0, -1, 0));
		Mode mode = mode(player, jetpack, player.getLastClientInput().jump(), grounded);
		int burnt = PENDING.getOrDefault(player, 0) + use(mode);
		boolean thrusting = mode == Mode.THRUST;
		JetpackState state = JetpackItem.state(jetpack);
		if (burnt > 0 && (player.tickCount % WRITE_INTERVAL == 0 || burnt >= state.fuel()) || thrusting != state.thrusting()) {
			jetpack.set(ModComponents.JETPACK, state.withFuel(state.fuel() - burnt).withThrusting(thrusting));
			burnt = 0;
		}
		PENDING.put(player, burnt);
		if (mode != Mode.OFF) {
			// A fall is only forgotten once really braked: a last-moment tap is left to the cushion, which costs fuel.
			if (player.getKnownMovement().y > BRAKED_SPEED) {
				player.resetFallDistance();
			}
			player.connection.resetFlyingTicks();
			ModCriteria.MACHINE_EVENT.trigger(player, "first_flight");
		}
	}

	private static void toggleHover(ServerPlayer player) {
		ItemStack jetpack = JetpackItem.wornBy(player);
		if (!jetpack.isEmpty()) {
			JetpackState state = JetpackItem.state(jetpack);
			jetpack.set(ModComponents.JETPACK, state.withHovering(!state.hovering()));
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(state.hovering() ? "message.protostar.hover_off" : "message.protostar.hover_on"));
		}
	}

	/** Returns true when the jetpack absorbs the fall. Sneaking turns the landing into a shock wave. */
	private static boolean land(ServerPlayer player, float damage) {
		ItemStack jetpack = JetpackItem.wornBy(player);
		JetpackState state = JetpackItem.state(jetpack);
		long cost = (long) Math.ceil(damage * CUSHION_USE * ProtostarConfig.get().jetpackFuelUse());
		if (jetpack.isEmpty() || state.fuel() < cost) {
			return false;
		}
		jetpack.set(ModComponents.JETPACK, state.withFuel(state.fuel() - cost));
		Input input = player.getLastClientInput();
		if (input.shift() && damage >= SLAM_MIN_DAMAGE) {
			slam(player, damage);
		} else {
			player.level().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(), 12, 0.3, 0.05, 0.3, 0.05);
		}
		return true;
	}

	static void slam(ServerPlayer player, float damage) {
		ServerLevel level = player.level();
		double radius = Math.min(7, 2.5 + damage * 0.25);
		int thrown = 0;
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius, 2, radius))) {
			double distance = target.distanceTo(player);
			if (!(target instanceof Enemy) || distance > radius) {
				continue;
			}
			double strength = 1 - distance / (radius + 1);
			target.hurtServer(level, level.damageSources().playerAttack(player), (float) (Math.min(12, damage) * strength));
			Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
			target.setDeltaMovement(target.getDeltaMovement().add(away.x * strength * 1.4, 0.35 + 0.5 * strength, away.z * strength * 1.4));
			target.needsSync = true;
			thrown++;
		}
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, player.getX(), player.getY() + 0.2, player.getZ(), 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 40, radius / 3, 0.05, radius / 3, 0.08);
		level.playSound(null, player.blockPosition(), ModSounds.SLAM, SoundSource.PLAYERS, 1, 0.9F + level.getRandom().nextFloat() * 0.2F);
		if (thrown > 0) {
			ModCriteria.MACHINE_EVENT.trigger(player, "monster_slam");
		}
	}
}
