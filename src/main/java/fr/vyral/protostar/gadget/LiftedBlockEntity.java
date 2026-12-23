package fr.vyral.protostar.gadget;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import fr.vyral.protostar.machine.BankBlock;
import fr.vyral.protostar.plasma.ChamberGlassBlock;
import fr.vyral.protostar.registry.ModEntities;
import fr.vyral.protostar.registry.ModSounds;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * A block in the air, with all it contains. It is a real entity, saved with the world: whatever happens to the player
 * who lifted it, it ends up on the ground as a block again.
 */
public final class LiftedBlockEntity extends Entity {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final EntityDataAccessor<BlockState> STATE = SynchedEntityData.defineId(LiftedBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
	private static final EntityDataAccessor<Boolean> HELD = SynchedEntityData.defineId(LiftedBlockEntity.class, EntityDataSerializers.BOOLEAN);
	/** Counts the turns, so that the clients can show each of them. */
	private static final EntityDataAccessor<Integer> TURNS = SynchedEntityData.defineId(LiftedBlockEntity.class, EntityDataSerializers.INT);
	private static final double GRAVITY = 0.05;
	private static final int SEARCH_RADIUS = 4;
	/** A block that never finds the ground is set down where it is, after this many ticks in the air. */
	private static final int LONGEST_FLIGHT = 1200;

	/** What the block entity had saved, such as the items of a chest. */
	private @Nullable CompoundTag content;
	private @Nullable EntityReference<Player> owner;
	/** Where it was lifted, to go back there if it falls out of the world. */
	private @Nullable GlobalPos home;
	/** Ticks since it was let go. */
	private int flight;
	/** Only a picture, for this many more ticks: the real block is written down somewhere else, and nothing can become of this one. Below 0 for a real one. */
	private int picture = -1;

	/** Only used by the client, to turn and lean smoothly. */
	private float shownTurn;
	private float lastShownTurn;
	private Vec3 lean = Vec3.ZERO;
	private Vec3 lastLean = Vec3.ZERO;

	public LiftedBlockEntity(EntityType<? extends LiftedBlockEntity> type, Level level) {
		super(type, level);
	}

	public static LiftedBlockEntity create(ServerLevel level, BlockPos pos, BlockState state, @Nullable CompoundTag content, Player owner) {
		LiftedBlockEntity entity = new LiftedBlockEntity(ModEntities.LIFTED_BLOCK, level);
		entity.entityData.set(STATE, loose(state));
		entity.entityData.set(HELD, true);
		entity.content = content;
		entity.owner = EntityReference.of(owner);
		entity.home = GlobalPos.of(level.dimension(), pos.immutable());
		entity.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		return entity;
	}

	/** Throws a block of the world in the air, with nobody behind it. Returns whether it left: otherwise it has not moved. */
	public static boolean launch(ServerLevel level, BlockPos pos, Vec3 speed) {
		return launch(level, pos, speed, 0);
	}

	/** Shows a block that flies, and nothing more: it is never saved, never lands, and holds nothing. */
	public static void picture(ServerLevel level, BlockState state, Vec3 from, Vec3 speed, int ticks) {
		LiftedBlockEntity entity = new LiftedBlockEntity(ModEntities.LIFTED_BLOCK, level);
		entity.entityData.set(STATE, loose(state));
		entity.picture = ticks;
		entity.snapTo(from.x, from.y, from.z);
		entity.setDeltaMovement(speed);
		level.addFreshEntity(entity);
	}

	/** @param lift how much higher it starts, to clear the ground that still stands around it */
	public static boolean launch(ServerLevel level, BlockPos pos, Vec3 speed, double lift) {
		BlockState state = level.getBlockState(pos);
		if (state.hasBlockEntity()) {
			return false;
		}
		LiftedBlockEntity entity = new LiftedBlockEntity(ModEntities.LIFTED_BLOCK, level);
		entity.entityData.set(STATE, loose(state));
		entity.home = GlobalPos.of(level.dimension(), pos.immutable());
		entity.snapTo(pos.getX() + 0.5, pos.getY() + lift, pos.getZ() + 0.5);
		entity.setDeltaMovement(speed);
		if (!level.addFreshEntity(entity)) {
			return false;
		}
		level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		return true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(STATE, Blocks.STONE.defaultBlockState());
		builder.define(HELD, false);
		builder.define(TURNS, 0);
	}

	/** Alone in the air, a pane has all its rims again. */
	private static BlockState loose(BlockState state) {
		return state.getBlock() instanceof ChamberGlassBlock ? state.getBlock().defaultBlockState() : state.getBlock() instanceof BankBlock ? BankBlock.alone(state) : state;
	}

	public BlockState state() {
		return entityData.get(STATE);
	}

	/** Whether it carries more than itself, such as the items of a chest. */
	public boolean hasContent() {
		return content != null;
	}

	public boolean isHeld() {
		return entityData.get(HELD);
	}

	void setHeld(boolean held) {
		entityData.set(HELD, held);
		flight = 0;
	}

	/** Whoever holds it last answers for where it lands. */
	void setOwner(Player player) {
		owner = EntityReference.of(player);
	}

	/** A quarter turn, flat or towards the player. */
	void turn(boolean tilt, Direction facing) {
		BlockState turned = tilt ? tilted(state(), facing.getClockWise().getAxis()) : state().rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
		entityData.set(STATE, turned);
		if (!tilt) {
			entityData.set(TURNS, entityData.get(TURNS) + 1);
		}
	}

	private static BlockState tilted(BlockState state, Direction.Axis axis) {
		if (state.hasProperty(BlockStateProperties.FACING)) {
			Direction facing = state.getValue(BlockStateProperties.FACING);
			return state.setValue(BlockStateProperties.FACING, facing.getAxis() == axis ? facing.getOpposite() : facing.getClockWise(axis));
		}
		if (state.hasProperty(BlockStateProperties.AXIS)) {
			return state.cycle(BlockStateProperties.AXIS);
		}
		return state.hasProperty(BlockStateProperties.HALF) ? state.cycle(BlockStateProperties.HALF) : state;
	}

	// ---- Movement

	@Override
	protected double getDefaultGravity() {
		return isHeld() ? 0 : GRAVITY;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 2);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			interpolationHandler.interpolate();
			animate();
			return;
		}
		if (isRemoved()) {
			// The void has just sent it home.
			return;
		}
		if (picture >= 0 && picture-- == 0) {
			discard();
			return;
		}
		applyGravity();
		Vec3 before = getDeltaMovement();
		move(MoverType.SELF, before);
		if (isHeld()) {
			return;
		}
		Vec3 after = getDeltaMovement();
		// Bounces a little against the walls, slides on the ground, then settles.
		double x = horizontalCollision && Math.abs(after.x) < Math.abs(before.x) * 0.5 ? before.x * -0.35 : after.x;
		double z = horizontalCollision && Math.abs(after.z) < Math.abs(before.z) * 0.5 ? before.z * -0.35 : after.z;
		double friction = onGround() ? 0.55 : 0.98;
		setDeltaMovement(x * friction, onGround() ? 0 : after.y * 0.98, z * friction);
		if (onGround() && getDeltaMovement().horizontalDistanceSqr() < 0.01 || ++flight > LONGEST_FLIGHT) {
			settle((ServerLevel) level());
		}
	}

	// ---- Becoming a block again

	/** Puts the block down, here or as close as possible. Only when there is no room at all does it fall as items. */
	void settle(ServerLevel level) {
		settle(level, BlockPos.containing(getX(), getY() + 0.5, getZ()));
	}

	private void settle(ServerLevel level, BlockPos wanted) {
		if (isRemoved()) {
			return;
		}
		if (picture >= 0) {
			discard();
			return;
		}
		Player player = holder(level);
		for (BlockPos spot : BlockPos.withinManhattan(wanted, SEARCH_RADIUS)) {
			if (fits(level, spot, player) && place(level, spot.immutable())) {
				discard();
				return;
			}
		}
		spill(level, wanted);
		discard();
	}

	/** The last player who held it. When they have left the game, someone with the same rights answers for them. */
	private @Nullable Player holder(ServerLevel level) {
		Player player = EntityReference.getPlayer(owner, level);
		return player != null || owner == null ? player : FakePlayer.get(level, new GameProfile(owner.getUUID(), "glove"));
	}

	/** It has gone through a gate: what falls out of this world comes back here, and not to a base that is far away. */
	public void arrived(ServerLevel level, BlockPos pos) {
		home = GlobalPos.of(level.dimension(), pos.immutable());
	}

	/** Back to where it was lifted, even if nobody is there any more: a block must never be lost with all it holds. */
	private void goHome(ServerLevel level) {
		ServerLevel there = home == null ? null : level.getServer().getLevel(home.dimension());
		if (there == null) {
			there = level;
		}
		BlockPos spot = home != null && there.dimension() == home.dimension() ? home.pos() : BlockPos.containing(getX(), level.getMinY(), getZ());
		// Wakes the place up for a moment. What changes there is saved when it falls asleep again.
		there.getChunk(spot);
		settle(there, spot);
	}

	@Override
	protected void onBelowWorld() {
		if (level() instanceof ServerLevel level) {
			goHome(level);
		}
	}

	/** Even a command cannot destroy what it holds. */
	@Override
	public void kill(ServerLevel level) {
		if (level.isInWorldBounds(blockPosition())) {
			settle(level);
		} else {
			goHome(level);
		}
	}

	private boolean fits(ServerLevel level, BlockPos spot, @Nullable Player player) {
		return level.isInWorldBounds(spot) && level.isLoaded(spot) && level.getWorldBorder().isWithinBounds(spot) && level.getBlockState(spot).canBeReplaced()
				&& (player == null || level.mayInteract(player, spot)) && state().canSurvive(level, spot) && level.isUnobstructed(state(), spot, CollisionContext.empty());
	}

	private boolean place(ServerLevel level, BlockPos spot) {
		BlockState state = state();
		if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
			state = state.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(spot).isSourceOfType(Fluids.WATER));
		}
		state = Block.updateFromNeighbourShapes(state, level, spot);
		if (state.isAir() || !level.setBlock(spot, state, Block.UPDATE_ALL)) {
			return false;
		}
		BlockEntity blockEntity = level.getBlockEntity(spot);
		if (content != null && blockEntity != null) {
			load(level, blockEntity);
			blockEntity.setChanged();
			level.sendBlockUpdated(spot, state, state, Block.UPDATE_CLIENTS);
			// Some blocks draw their shape from their content, such as a rail whose side was closed.
			level.neighborChanged(spot, state.getBlock(), null);
		}
		BlockSoundSet sounds = state.getSounds(level);
		sounds.placeSound().ifPresent(sound -> level.playSound(null, spot, sound, SoundSource.BLOCKS, (sounds.volume() + 1) / 2, sounds.pitch() * 0.8F));
		return true;
	}

	private void load(ServerLevel level, BlockEntity blockEntity) {
		try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(blockEntity.problemPath(), LOGGER)) {
			blockEntity.loadWithComponents(TagValueInput.create(reporter, level.registryAccess(), content));
		}
	}

	/** The same as breaking it with care: the whole block, and what it holds. What nobody can collect is lost, as always. */
	private void spill(ServerLevel level, BlockPos pos) {
		BlockState state = state();
		BlockEntity blockEntity = null;
		if (content != null && state.hasBlockEntity() && ((net.minecraft.world.level.block.EntityBlock) state.getBlock()).newBlockEntity(pos, state) instanceof BlockEntity created) {
			blockEntity = created;
			blockEntity.setLevel(level);
			load(level, blockEntity);
		}
		ItemStack careful = new ItemStack(Items.NETHERITE_PICKAXE);
		careful.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		for (ItemStack stack : Block.getDrops(state, level, pos, blockEntity, null, careful)) {
			Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
		}
		if (blockEntity != null) {
			blockEntity.preRemoveSideEffects(pos, state);
		}
	}

	/** Dust of the block, and a dull sound, when it hits something hard. */
	void crash(ServerLevel level, double speed) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state()), getX(), getY() + 0.5, getZ(), 24, 0.4, 0.4, 0.4, 0.1);
		level.playSound(null, blockPosition(), ModSounds.GLOVE_IMPACT, SoundSource.BLOCKS, (float) Math.min(1.2, 0.4 + speed * 0.5), 0.9F + random.nextFloat() * 0.2F);
	}

	// ---- Animation

	private void animate() {
		lastShownTurn = shownTurn;
		lastLean = lean;
		shownTurn += (entityData.get(TURNS) - shownTurn) * 0.35F;
		Vec3 motion = position().subtract(xo, yo, zo);
		lean = lean.lerp(isHeld() ? motion : Vec3.ZERO, 0.25);
	}

	/** How far the last turn still has to go, in quarters: 0 once it is finished. */
	public float turnLeft(float partialTick) {
		return entityData.get(TURNS) - (lastShownTurn + (shownTurn - lastShownTurn) * partialTick);
	}

	/** Which way the block hangs back while it is carried around. */
	public Vec3 lean(float partialTick) {
		return lastLean.lerp(lean, partialTick);
	}

	@Override
	public boolean shouldBeSaved() {
		return picture < 0 && super.shouldBeSaved();
	}

	/** Whether it only shows a block that is somewhere else. */
	public boolean isPicture() {
		return picture >= 0;
	}

	// ---- Nothing can hurt it

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean displayFireAnimation() {
		return false;
	}

	@Override
	protected Entity.MovementEmission getMovementEmission() {
		return Entity.MovementEmission.NONE;
	}

	@Override
	protected Component getTypeName() {
		return state().getBlock().getName();
	}

	// ---- Saving. Once read again, nobody holds it any more: it falls.

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("block", BlockState.CODEC, state());
		output.storeNullable("content", CompoundTag.CODEC, content);
		EntityReference.store(owner, output, "owner");
		output.storeNullable("home", GlobalPos.CODEC, home);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(STATE, input.read("block", BlockState.CODEC).orElse(Blocks.STONE.defaultBlockState()));
		content = input.read("content", CompoundTag.CODEC).orElse(null);
		owner = EntityReference.read(input, "owner");
		home = input.read("home", GlobalPos.CODEC).orElse(null);
	}
}
