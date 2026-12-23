package fr.vyral.protostar.gadget;

import fr.vyral.protostar.machine.MachineBlock;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.water.Sparks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The plasma lance, entirely decided by the server: it aims from where the player really looks. The clients only see
 * that the item is in use, and draw the same beam by themselves.
 */
public final class PlasmaLance {
	public static final double RANGE = 16;
	/** The water boils before the plasma goes far. */
	public static final double RANGE_UNDER_WATER = 4;
	/** Energy per tick. */
	public static final int USE = 60;
	private static final int WRITE_INTERVAL = 10;
	/** Creatures ignore blows that come faster than this. */
	private static final int HIT_INTERVAL = 10;
	private static final float DAMAGE = 5;
	private static final float SECONDS_ON_FIRE = 4;
	private static final int ITEMS_PER_HIT = 4;
	/** How long a block stays soft once the beam has left it. */
	private static final int MEMORY = 20;
	private static final float HARDEST = 40;

	private static final Map<UUID, Session> SESSIONS = new HashMap<>();
	/** When each player last struck. Kept from one press to the next: tapping must not be faster than holding. */
	private static final Map<UUID, Integer> LAST_STRIKES = new HashMap<>();

	/** A block that is being melted. */
	private static final class Melt {
		private float done;
		private int last;
	}

	/** From the moment the use button goes down to the moment it goes up. */
	private static final class Session {
		private final ServerPlayer player;
		/** Remembered to pay for the last ticks once the hand holds something else. */
		private final ItemStack lance;
		private final Map<BlockPos, Melt> melting = new HashMap<>();
		private @Nullable BlockPos cracked;
		/** What another mod has just refused: it is not asked again until the beam moves. */
		private @Nullable BlockPos refused;
		private float heat;
		private int age;
		private int energyDebt;

		private Session(ServerPlayer player) {
			this.player = player;
			this.lance = player.getUseItem();
			this.heat = PlasmaLanceItem.state(lance).heat();
		}

		private boolean stillFiring() {
			return PlasmaLanceItem.isUsedBy(player) && player.getItemInHand(player.getUsedItemHand()) == lance;
		}
	}

	private PlasmaLance() {
	}

	public static void initialize() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!player.getItemInHand(hand).is(ModItems.PLASMA_LANCE) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			// Batteries and generators fill the lance, unless the player sneaks.
			if (!player.isShiftKeyDown() && level.getBlockState(hit.getBlockPos()).getBlock() instanceof MachineBlock machine && machine.kind().maxExtract() > 0) {
				return InteractionResult.PASS;
			}
			return fireInstead(player, level, hand);
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				player.getItemInHand(hand).is(ModItems.PLASMA_LANCE) && !player.isSpectator() ? fireInstead(player, level, hand) : InteractionResult.PASS);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!SESSIONS.containsKey(player.getUUID()) && PlasmaLanceItem.isUsedBy(player) && !PlasmaLanceItem.state(player.getUseItem()).locked()) {
					SESSIONS.put(player.getUUID(), new Session(player));
					sound(player, ModSounds.LANCE_START, 0.8F, 1);
				}
			}
			List.copyOf(SESSIONS.values()).forEach(PlasmaLance::tick);
		});
		ServerPlayerEvents.LEAVE.register(player -> {
			end(player);
			LAST_STRIKES.remove(player.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			List.copyOf(SESSIONS.values()).forEach(session -> end(session.player));
			LAST_STRIKES.clear();
		});
	}

	/** Fires at a block or a creature instead of using it. A refusal must still reach the server, who explains it. */
	private static InteractionResult fireInstead(Player player, Level level, InteractionHand hand) {
		InteractionResult result = player.getItemInHand(hand).use(level, player, hand);
		return level.isClientSide() ? InteractionResult.CONSUME : result;
	}

	/** How hot the lance of a player is right now, or 0 when it does not fire. */
	static float heat(Player player) {
		Session session = SESSIONS.get(player.getUUID());
		return session == null ? 0 : session.heat;
	}

	private static void tick(Session session) {
		ServerPlayer player = session.player;
		if (player.isRemoved() || !player.isAlive() || !session.stillFiring()) {
			end(player);
			return;
		}
		if (!spend(session)) {
			player.sendOverlayMessage(Component.translatable("message.protostar.lance_no_energy"));
			sound(player, ModSounds.GLOVE_FAIL, 0.5F, 1.4F);
			player.stopUsingItem();
			end(player);
			return;
		}
		fire(session);
		session.age++;
		session.heat += LanceState.RISE;
		if (session.heat >= 1) {
			overheat(session);
		} else if (session.age % WRITE_INTERVAL == 0) {
			write(session, false);
		}
	}

	private static void overheat(Session session) {
		ServerPlayer player = session.player;
		session.heat = 1;
		player.stopUsingItem();
		player.sendOverlayMessage(Component.translatable("message.protostar.lance_overheat"));
		sound(player, ModSounds.LANCE_OVERHEAT, 1, 1);
		Vec3 muzzle = player.getEyePosition().add(player.getLookAngle().scale(0.9)).add(0, -0.25, 0);
		player.level().sendParticles(ParticleTypes.CLOUD, muzzle.x, muzzle.y, muzzle.z, 16, 0.12, 0.12, 0.12, 0.04);
		write(session, true);
		forget(session);
		SESSIONS.remove(player.getUUID());
		ModCriteria.MACHINE_EVENT.trigger(player, "lance_overheated");
	}

	// ---- The beam

	private static void fire(Session session) {
		ServerPlayer player = session.player;
		ServerLevel level = player.level();
		Vec3 eyes = player.getEyePosition();
		Vec3 end = eyes.add(player.getLookAngle().scale(PlasmaLanceItem.underWater(player) ? RANGE_UNDER_WATER : RANGE));
		BlockHitResult blockHit = level.clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		Vec3 seen = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
		EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, player, eyes, seen, player.getBoundingBox().expandTowards(seen.subtract(eyes)).inflate(1),
				entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator(), 0.15F);
		Sparks.ray(level, eyes, entityHit == null ? seen : entityHit.getLocation());
		boolean strikes = strikesNow(player);
		if (entityHit != null) {
			if (strikes) {
				burn(session, (LivingEntity) entityHit.getEntity(), entityHit);
			}
			crack(session, null, 0);
			return;
		}
		if (strikes) {
			smelt(level, seen);
		}
		if (blockHit.getType() == HitResult.Type.MISS) {
			crack(session, null, 0);
			return;
		}
		heat(session, level, blockHit.getBlockPos());
	}

	private static boolean strikesNow(ServerPlayer player) {
		int now = player.level().getServer().getTickCount();
		Integer last = LAST_STRIKES.get(player.getUUID());
		if (last != null && now - last < HIT_INTERVAL) {
			return false;
		}
		LAST_STRIKES.put(player.getUUID(), now);
		return true;
	}

	private static void burn(Session session, LivingEntity victim, EntityHitResult hit) {
		ServerPlayer player = session.player;
		if (victim instanceof OwnableEntity pet && pet.getOwnerReference() != null || victim instanceof Player other && !player.canHarmPlayer(other)
				|| AttackEntityCallback.EVENT.invoker().interact(player, player.level(), player.getUsedItemHand(), victim, hit) != InteractionResult.PASS) {
			return;
		}
		if (victim instanceof Creeper creeper) {
			creeper.ignite();
		}
		// On fire first: the game then drops the meat already cooked.
		victim.igniteForSeconds(SECONDS_ON_FIRE);
		victim.hurtServer(player.level(), PlasmaAccident.damage(player.level(), player), DAMAGE * LanceState.power(session.heat));
		if (!victim.isAlive() && victim instanceof Animal) {
			ModCriteria.MACHINE_EVENT.trigger(player, "cooked_kill");
		}
	}

	/** Cooks what lies where the beam ends. */
	private static void smelt(ServerLevel level, Vec3 impact) {
		int left = ITEMS_PER_HIT;
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(impact, impact).inflate(0.7))) {
			ItemStack stack = entity.getItem();
			ItemStack cooked = left > 0 && !GravityGlove.isOnShow(entity) ? smelted(level, stack) : ItemStack.EMPTY;
			if (cooked.isEmpty()) {
				continue;
			}
			int count = Math.min(left, stack.getCount());
			ItemStack done = cooked.copyWithCount(cooked.getCount() * count);
			if (count == stack.getCount()) {
				entity.setItem(done);
			} else {
				// What is raw stays under the beam. It only shrinks once the cooked part is really in the world.
				ItemEntity other = new ItemEntity(level, entity.getX(), entity.getY(), entity.getZ(), done, 0, 0.1, 0);
				other.setDefaultPickUpDelay();
				if (!level.addFreshEntity(other)) {
					continue;
				}
				entity.setItem(stack.copyWithCount(stack.getCount() - count));
			}
			left -= count;
			level.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + 0.2, entity.getZ(), 5, 0.1, 0.1, 0.1, 0.01);
		}
	}

	/** What one item becomes in a furnace, or nothing. */
	private static ItemStack smelted(ServerLevel level, ItemStack stack) {
		SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
		return level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level).map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	// ---- Blocks

	private static void heat(Session session, ServerLevel level, BlockPos pos) {
		ServerPlayer player = session.player;
		if (pos.equals(session.refused)) {
			crack(session, null, 0);
			return;
		}
		session.refused = null;
		BlockState state = level.getBlockState(pos);
		if (!player.mayBuild() || !level.mayInteract(player, pos)) {
			crack(session, null, 0);
			return;
		}
		if (light(session, level, pos, state)) {
			return;
		}
		boolean vaporizes = state.is(ModTags.LANCE_VAPORIZES);
		float hardness = state.getDestroySpeed(level, pos);
		if (!vaporizes && !state.is(ModTags.LANCE_MELTS) || hardness < 0 || state.hasBlockEntity()) {
			crack(session, null, 0);
			return;
		}
		session.melting.values().removeIf(melt -> session.age - melt.last > MEMORY);
		Melt melt = session.melting.computeIfAbsent(pos.immutable(), key -> new Melt());
		melt.last = session.age;
		melt.done += LanceState.power(session.heat);
		float needed = Math.min(HARDEST, 4 + 5 * hardness);
		if (melt.done < needed) {
			crack(session, pos, (int) (melt.done / needed * 10));
			return;
		}
		session.melting.remove(pos);
		crack(session, null, 0);
		if (!allowed(session, level, pos, state)) {
			return;
		}
		melt(level, player, pos, state, vaporizes);
		PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, null);
	}

	/** Asks the other mods, such as those that protect a place, before anything changes there. */
	private static boolean allowed(Session session, ServerLevel level, BlockPos pos, BlockState state) {
		if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, session.player, pos, state, null)) {
			return true;
		}
		PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, session.player, pos, state, null);
		session.refused = pos.immutable();
		return false;
	}

	/** What ice leaves behind: nothing where water evaporates, as when the game melts it. */
	static BlockState meltedIce(ServerLevel level, BlockPos pos) {
		return (level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos) ? Blocks.AIR : Blocks.WATER).defaultBlockState();
	}

	/** Plain stone is gone. The rest drops what it always drops, but cooked. */
	static void melt(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, boolean vaporizes) {
		List<ItemStack> drops = vaporizes ? List.of() : Block.getDrops(state, level, pos, null, player, ItemStack.EMPTY);
		boolean ice = state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE);
		level.setBlock(pos, ice ? meltedIce(level, pos) : state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(player, state));
		boolean cookedSomething = false;
		for (ItemStack drop : drops) {
			ItemStack cooked = smelted(level, drop);
			cookedSomething |= !cooked.isEmpty();
			Block.popResource(level, pos, cooked.isEmpty() ? drop : cooked.copyWithCount(cooked.getCount() * drop.getCount()));
		}
		level.sendParticles(vaporizes ? ParticleTypes.SMOKE : ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, vaporizes ? 8 : 4, 0.25, 0.25, 0.25, 0.02);
		level.playSound(null, pos, ModSounds.LANCE_MELT, SoundSource.BLOCKS, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.3F);
		ModCriteria.MACHINE_EVENT.trigger(player, cookedSomething ? "lance_smelted" : "lance_melted");
	}

	/** Some things only wait for a flame. Never places any fire. */
	private static boolean light(Session session, ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof TntBlock) {
			if (allowed(session, level, pos, state) && TntBlock.prime(level, pos, session.player, session.lance)) {
				level.removeBlock(pos, false);
			}
			return true;
		}
		if (CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state)) {
			if (allowed(session, level, pos, state)) {
				level.setBlock(pos, state.setValue(BlockStateProperties.LIT, true), Block.UPDATE_ALL_IMMEDIATE);
				level.gameEvent(session.player, GameEvent.BLOCK_CHANGE, pos);
			}
			return true;
		}
		return false;
	}

	/** Shows how far a block is, to everyone. The game never sends a crack to the player whose number it bears. */
	private static void crack(Session session, @Nullable BlockPos pos, int stage) {
		int id = -2 - session.player.getId();
		if (session.cracked != null && !session.cracked.equals(pos)) {
			session.player.level().destroyBlockProgress(id, session.cracked, -1);
		}
		session.cracked = pos == null ? null : pos.immutable();
		if (pos != null) {
			session.player.level().destroyBlockProgress(id, pos, Math.clamp(stage, 0, 9));
		}
	}

	// ---- Energy and heat. Written from time to time only: each change sends the item to everyone around.

	private static boolean spend(Session session) {
		if (session.player.hasInfiniteMaterials()) {
			return true;
		}
		if (PlasmaLanceItem.getStored(session.lance) < session.energyDebt + USE) {
			return false;
		}
		session.energyDebt += USE;
		return true;
	}

	private static void write(Session session, boolean locked) {
		if (session.energyDebt > 0) {
			session.lance.set(team.reborn.energy.api.EnergyStorage.ENERGY_COMPONENT, Math.max(0, PlasmaLanceItem.getStored(session.lance) - session.energyDebt));
			session.energyDebt = 0;
		}
		session.lance.set(ModComponents.LANCE, new LanceState(session.heat, locked));
	}

	private static void forget(Session session) {
		crack(session, null, 0);
		session.melting.clear();
	}

	/** The button is up, or the player is gone in any way. */
	public static void end(ServerPlayer player) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session != null) {
			write(session, false);
			forget(session);
		}
	}

	private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, volume, pitch * (0.95F + player.getRandom().nextFloat() * 0.1F));
	}
}
