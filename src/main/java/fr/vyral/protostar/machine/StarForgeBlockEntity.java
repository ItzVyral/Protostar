package fr.vyral.protostar.machine;

import fr.vyral.protostar.gadget.GravityGlove;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.recipe.ForgingRecipe;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.registry.ModTags;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarDropEntity;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarLink;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarSight;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Throws pieces around a star, and calls them back when they are hot enough. What flies is only a picture: the pieces stay
 * locked in here until they have really become something else, so nothing that happens on the way can lose them.
 */
public final class StarForgeBlockEntity extends MachineBlockEntity {
	public static final double RANGE = 64;
	public static final int FLASKS = 4;
	public static final int RESULT = 5;
	public static final int BONUS = 6;

	/** The only button: throws the pieces, or calls them back. */
	public static final int LAUNCH_BUTTON = 0;

	/** What the interface shows besides the usual. */
	public static final int DIAL_PHASE = 0;
	public static final int DIAL_LAPS = 1;
	public static final int DIAL_NEEDED = 2;
	public static final int DIAL_DISTANCE = 3;

	public static final int IDLE = 0;
	public static final int RISING = 1;
	public static final int CIRCLING = 2;
	public static final int FALLING = 3;

	/** The way up, and the way back, in ticks. */
	public static final int TRIP = 40;
	/** The pieces fly this far above the surface. */
	public static final double ALTITUDE = 3;
	/** Two more laps may be dared, and each one tires the star more. */
	public static final int BONUS_LAPS = 2;
	private static final double LAP_MASS = 0.1;
	/** A hole gives some of itself. This is also how it loses weight. */
	private static final double HOLE_LAP_MASS = 1;
	/** Everything comes home before the hole gets too light to be one. */
	private static final double HOLE_LEAST_LEFT = StarBalance.HOLE_LEAST_MASS + 1.5;
	private static final double LAP_STABILITY = 0.02;
	private static final double[] BONUS_STABILITY = {0.06, 0.12};
	/** Too nervous to throw anything at. */
	private static final double CALM = 0.5;
	/** So nervous that everything comes home. */
	private static final double SCARED = 0.25;
	/** How long it waits for a star that is not awake yet, as after a reload, before it calls its pieces back. */
	private static final int PATIENCE = 200;
	private static final double DROP_REACH = 10;
	private static final double DROP_MOUTH = 1.1;
	private static final int LOOK_INTERVAL = 20;
	/** Between two looks at what lies on the claws. A pulse and a button always look again. */
	private static final int PLAN_INTERVAL = 4;
	/** The notes of the laps, always higher. */
	private static final float[] NOTES = {0.63F, 0.75F, 0.84F, 1, 1.26F, 1.5F, 1.68F, 2};

	private int phase = IDLE;
	private int age;
	private int laps;
	private int needed;
	private boolean powered;
	private int waited;
	private int clock;
	private @Nullable BlockPos anchor;
	private StarSight.Found seen = new StarSight.Found(null, 0, false);
	private Plan plan = Plan.no(MachineStatus.WAITING_INPUT, 0);
	/** Where it was when it was called back: in turns, or below 0 for the part of the way up. */
	private float left;
	private Flight shown = Flight.NONE;

	/** Only for the clients: the picture of what flies. @param since when this phase started, in the time of the game */
	public record Flight(int phase, long since, int needed, int lapTicks, @Nullable BlockPos anchor, int turns, float left) {
		static final Flight NONE = new Flight(IDLE, 0, 0, 120, null, 0, 0);
	}

	public StarForgeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.STAR_FORGE, MachineKind.STAR_FORGE, pos, state);
		clock = Math.floorMod(pos.hashCode(), LOOK_INTERVAL);
	}

	/** The middle of the four claws. */
	public static Vec3 cradle(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5);
	}

	// ---- Work

	@Override
	protected void work(ServerLevel level) {
		clock++;
		boolean signal = level.hasNeighborSignal(worldPosition);
		boolean pulse = signal && !powered;
		powered = signal;
		if (clock % LOOK_INTERVAL == 0 || seen.star() == null && clock % 5 == 0) {
			seen = StarSight.look(level, worldPosition, cradle(worldPosition), RANGE);
		}
		catchDrops(level);
		if ((phase == RISING || phase == CIRCLING) && !pulse && sleeping(level) && ++waited < PATIENCE) {
			// What was already paid must not be lost because this block was loaded first.
			report(MachineStatus.FORGE_LAP, laps + 1);
			return;
		}
		if (waited > 0) {
			waited = 0;
			// The clients went on without it.
			tellClients(level);
		}
		switch (phase) {
			case RISING -> {
				age++;
				if (troubled(level)) {
					turnBack(level);
				} else if (age >= TRIP) {
					enter(level, CIRCLING);
				}
				report(MachineStatus.FORGE_LAP, 1);
			}
			case CIRCLING -> circle(level, pulse);
			case FALLING -> {
				if (++age >= TRIP) {
					land(level);
				}
				report(MachineStatus.FORGE_BACK, 0);
			}
			default -> {
				if (clock % PLAN_INTERVAL == 0) {
					plan = plan(level);
				}
				report(plan.status, plan.value);
				if (pulse) {
					launch(level);
				}
			}
		}
		if (phase != IDLE) {
			markUnsaved();
		}
	}

	/** What the forge would do if somebody pressed the button now. */
	private record Plan(MachineStatus status, int value, @Nullable ForgingRecipe recipe) {
		static Plan no(MachineStatus reason, int value) {
			return new Plan(reason, value, null);
		}
	}

	private List<ItemStack> pieces() {
		List<ItemStack> pieces = new ArrayList<>(ForgingRecipe.SLOTS);
		for (int slot = 0; slot < ForgingRecipe.SLOTS; slot++) {
			pieces.add(getItem(slot));
		}
		return pieces;
	}

	private static @Nullable ForgingRecipe recipe(Level level, List<ItemStack> pieces) {
		ForgingRecipe.Input input = new ForgingRecipe.Input(pieces);
		for (RecipeHolder<ForgingRecipe> recipe : ModRecipes.forging(level)) {
			if (recipe.value().matches(input, level)) {
				return recipe.value();
			}
		}
		return null;
	}

	private Plan plan(ServerLevel level) {
		List<ItemStack> pieces = pieces();
		if (pieces.stream().allMatch(ItemStack::isEmpty)) {
			return Plan.no(MachineStatus.WAITING_INPUT, 0);
		}
		ForgingRecipe recipe = recipe(level, pieces);
		if (recipe == null) {
			return Plan.no(MachineStatus.FORGE_MISSING, 0);
		}
		// The way is only looked at from time to time, but the mood of the star changes faster.
		StarView star = seen.star() == null ? null : StarIndex.of(level).at(seen.star().anchor());
		if (star == null) {
			return Plan.no(seen.hidden() ? MachineStatus.LINE_BLOCKED : MachineStatus.NO_STAR_IN_SIGHT, 0);
		}
		if (star.stage() == StarStage.PROTOSTAR) {
			return Plan.no(MachineStatus.STAR_TOO_YOUNG, 0);
		}
		if (!recipe.suits(star.stage())) {
			return Plan.no(MachineStatus.NEEDS_HOLE, 0);
		}
		if (star.phase() != StarPhase.BURNING || star.stability() < CALM) {
			return Plan.no(MachineStatus.STAR_TIRED, Math.round(star.stability() * 100));
		}
		if (star.stage() == StarStage.BLACK_HOLE && star.mass() < StarBalance.HOLE_FORGE_MASS) {
			return Plan.no(MachineStatus.HOLE_TOO_LIGHT, (int) star.mass());
		}
		if (!hasRoom(recipe, pieces, star)) {
			return Plan.no(MachineStatus.OUTPUT_FULL, 0);
		}
		return new Plan(MachineStatus.FORGE_READY, 0, recipe);
	}

	private static int copies(ForgingRecipe recipe, @Nullable StarView star) {
		return recipe.doubled() && star != null && star.generous() ? 2 : 1;
	}

	private ItemStack result(ForgingRecipe recipe, List<ItemStack> pieces, @Nullable StarView star) {
		ItemStack made = recipe.assemble(new ForgingRecipe.Input(pieces));
		made.setCount(made.getCount() * copies(recipe, star));
		if (made.is(ModTags.STELLAR) && star != null && level instanceof ServerLevel serverLevel) {
			made.set(ModComponents.STAR_LINK, StarLink.to(serverLevel, star));
		}
		return made;
	}

	private boolean hasRoom(ForgingRecipe recipe, List<ItemStack> pieces, @Nullable StarView star) {
		return canFit(result(recipe, pieces, star), RESULT) && canFit(new ItemStack(recipe.bonus(), BONUS_LAPS), BONUS);
	}

	/** Returns the reason why nothing left, or null. */
	private @Nullable MachineStatus launch(ServerLevel level) {
		plan = plan(level);
		if (plan.recipe == null || seen.star() == null) {
			return plan.status;
		}
		anchor = seen.star().anchor();
		StarAnchorBlockEntity ring = ring(level);
		if (ring != null && ring.star().stabilityLeft() < CALM) {
			anchor = null;
			return MachineStatus.STAR_TIRED;
		}
		if (ring != null && ring.star().stage() == StarStage.BLACK_HOLE && ring.star().massLeft() < StarBalance.HOLE_FORGE_MASS) {
			anchor = null;
			return MachineStatus.HOLE_TOO_LIGHT;
		}
		laps = 0;
		needed = plan.recipe.laps();
		enter(level, RISING);
		reportNow(level, MachineStatus.FORGE_LAP, 1);
		sound(level, ModSounds.FORGE_LAUNCH, 1.2F, 1);
		celebrate(level, "forge_launched");
		return null;
	}

	private void circle(ServerLevel level, boolean pulse) {
		age++;
		StarAnchorBlockEntity ring = ring(level);
		if (ring == null || troubled(level) || pulse) {
			turnBack(level);
			return;
		}
		if (age >= lapTicks(level)) {
			age = 0;
			laps++;
			double cost = laps <= needed ? LAP_STABILITY : BONUS_STABILITY[Math.min(laps - needed, BONUS_STABILITY.length) - 1];
			ring.star().eat(new StarState.Meal(ring.star().stage() == StarStage.BLACK_HOLE ? -HOLE_LAP_MASS : -LAP_MASS, 0, -cost));
			ring.setChanged();
			sound(level, laps == needed ? ModSounds.FORGE_READY : ModSounds.FORGE_LAP, 2, NOTES[Math.min(laps, NOTES.length) - 1]);
			if (laps >= needed + BONUS_LAPS) {
				celebrate(level, "forge_greedy");
				turnBack(level);
				return;
			}
			tellClients(level);
		}
		report(MachineStatus.FORGE_LAP, laps + 1);
	}

	/** The star it turns around, when it can be reached. */
	private @Nullable StarAnchorBlockEntity ring(ServerLevel level) {
		return anchor != null && Cluster.isPresent(level, anchor) && level.getBlockEntity(anchor) instanceof StarAnchorBlockEntity ring && ring.star() != null && !ring.asleep() ? ring : null;
	}

	/** The star is still there, but its chunk or the ring around it is not loaded yet. */
	private boolean sleeping(ServerLevel level) {
		if (anchor == null) {
			return false;
		}
		return !Cluster.isPresent(level, anchor) || level.getBlockEntity(anchor) instanceof StarAnchorBlockEntity ring && ring.star() != null && ring.asleep();
	}

	/** The star is not in a state to play: everything comes home as it left. */
	private boolean troubled(ServerLevel level) {
		StarAnchorBlockEntity ring = ring(level);
		return ring == null || ring.star().phase() != StarPhase.BURNING || ring.star().stabilityLeft() < SCARED
				|| ring.star().stage() == StarStage.BLACK_HOLE && ring.star().massLeft() < HOLE_LEAST_LEFT;
	}

	private int lapTicks(ServerLevel level) {
		StarView star = anchor == null ? null : StarIndex.of(level).at(anchor);
		return star == null ? 120 : star.lapTicks();
	}

	private void turnBack(ServerLevel level) {
		left = phase == RISING ? -(float) age / TRIP : laps + (float) age / lapTicks(level);
		enter(level, FALLING);
		reportNow(level, MachineStatus.FORGE_BACK, 0);
		sound(level, ModSounds.FORGE_CALL, 1.5F, 1);
	}

	private void enter(ServerLevel level, int next) {
		phase = next;
		age = 0;
		setChanged();
		tellClients(level);
	}

	private void tellClients(ServerLevel level) {
		level.getChunkSource().blockChanged(worldPosition);
	}

	/** Everything happens here at once: before, nothing had changed. */
	private void land(ServerLevel level) {
		List<ItemStack> pieces = pieces();
		ForgingRecipe recipe = laps >= needed ? recipe(level, pieces) : null;
		StarView star = anchor == null ? null : StarIndex.of(level).at(anchor);
		Vec3 cradle = cradle(worldPosition);
		boolean suited = recipe != null && (recipe.stage().isEmpty() || star != null && recipe.suits(star.stage()));
		if (suited && recipe.laps() <= laps && hasRoom(recipe, pieces, star)) {
			ItemStack made = result(recipe, pieces, star);
			int[] slots = recipe.match(new ForgingRecipe.Input(pieces));
			int flasks = 0;
			for (int piece = 0; piece < slots.length; piece++) {
				ItemStack used = getItem(slots[piece]);
				flasks += used.is(ModItems.STAR_AMPOULE) || used.is(ModItems.PLASMA_AMPOULE) ? recipe.pieces().get(piece).count() : 0;
				used.shrink(recipe.pieces().get(piece).count());
				if (used.isEmpty()) {
					super.setItem(slots[piece], ItemStack.EMPTY);
				}
			}
			addTo(RESULT, made);
			int bonus = Math.min(BONUS_LAPS, laps - recipe.laps());
			if (bonus > 0) {
				addTo(BONUS, new ItemStack(recipe.bonus(), bonus));
			}
			giveBack(level, flasks);
			level.sendParticles(ParticleTypes.LAVA, cradle.x, cradle.y, cradle.z, 24, 0.2, 0.1, 0.2, 0);
			sound(level, ModSounds.FORGE_LANDING, 1.5F, 1);
			celebrate(level, made.is(ModItems.STAR_STEEL) ? "steel_forged" : made.is(ModItems.EXOTIC_MATTER) ? "exotic_forged" : "piece_forged");
		} else {
			level.sendParticles(ParticleTypes.CLOUD, cradle.x, cradle.y, cradle.z, 16, 0.25, 0.05, 0.25, 0.04);
			sound(level, ModSounds.FORGE_LANDING, 0.8F, 1.4F);
		}
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cradle.x, cradle.y, cradle.z, 20, 0.3, 0.1, 0.3, 0.4);
		laps = 0;
		needed = 0;
		anchor = null;
		enter(level, IDLE);
	}

	/** The glass of the ampoules is used again. */
	private void giveBack(ServerLevel level, int flasks) {
		if (flasks == 0) {
			return;
		}
		ItemStack empties = getItem(FLASKS);
		int room = empties.isEmpty() ? 64 : empties.getMaxStackSize() - empties.getCount();
		int kept = Math.min(flasks, room);
		if (kept > 0) {
			addTo(FLASKS, new ItemStack(ModItems.EMPTY_AMPOULE, kept));
		}
		if (flasks > kept) {
			Block.popResourceFromFace(level, worldPosition, net.minecraft.core.Direction.UP, new ItemStack(ModItems.EMPTY_AMPOULE, flasks - kept));
		}
	}

	// ---- Drops

	/** The claws are magnets: the drops that fall around come by themselves, as long as an empty ampoule waits for them. */
	private void catchDrops(ServerLevel level) {
		if (clock % 2 != 0 || getItem(FLASKS).isEmpty() || flaskSlot() < 0) {
			return;
		}
		Vec3 cradle = cradle(worldPosition).add(0, 0.3, 0);
		for (StarDropEntity drop : level.getEntitiesOfClass(StarDropEntity.class, new AABB(cradle, cradle).inflate(DROP_REACH), drop -> !drop.isRemoved() && !GravityGlove.isHeld(drop))) {
			Vec3 towards = cradle.subtract(drop.getBoundingBox().getCenter());
			double distance = towards.length();
			if (distance > DROP_REACH) {
				continue;
			}
			if (distance < DROP_MOUTH) {
				bottle(level, drop);
				if (getItem(FLASKS).isEmpty() || flaskSlot() < 0) {
					return;
				}
			} else {
				drop.setDeltaMovement(drop.getDeltaMovement().scale(0.86).add(towards.scale(0.05 / distance)).add(0, distance > 2 && drop.onGround() ? 0.08 : 0.02, 0));
				drop.needsSync = true;
			}
		}
	}

	private void bottle(ServerLevel level, StarDropEntity drop) {
		int slot = flaskSlot();
		if (slot < 0) {
			return;
		}
		drop.discard();
		removeItem(FLASKS, 1);
		addTo(slot, new ItemStack(ModItems.STAR_AMPOULE));
		setChanged();
		drop.caught(level);
		celebrate(level, "drop_bottled");
	}

	/** Where a full ampoule goes: with the others, or in the first free place. Below 0 when there is none. */
	private int flaskSlot() {
		ItemStack full = new ItemStack(ModItems.STAR_AMPOULE);
		int free = -1;
		for (int slot = 0; slot < ForgingRecipe.SLOTS; slot++) {
			if (getItem(slot).is(ModItems.STAR_AMPOULE)) {
				return canFit(full, slot) ? slot : -1;
			}
			free = free < 0 && getItem(slot).isEmpty() ? slot : free;
		}
		// Never beside pieces that have no use for it: it would spoil their recipe.
		return free >= 0 && mayLay(level, this, free, full) ? free : -1;
	}

	private void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume * (modifiers.silent() ? 0.3F : 1), pitch);
	}

	// ---- Controls

	@Override
	public boolean pressButton(ServerPlayer player, int button) {
		if (button != LAUNCH_BUTTON) {
			return false;
		}
		ServerLevel level = player.level();
		if (phase == IDLE) {
			if (seen.star() != null && !level.mayInteract(player, seen.star().anchor())) {
				player.sendOverlayMessage(Component.translatable("message.protostar.hammer_not_yours"));
				return false;
			}
			MachineStatus refusal = launch(level);
			if (refusal != null) {
				player.sendOverlayMessage(refusal.hint(statusValueFor(refusal)));
			}
			return refusal == null;
		}
		if (phase == FALLING) {
			return false;
		}
		turnBack(level);
		return true;
	}

	private int statusValueFor(MachineStatus reason) {
		return seen.star() == null ? 0 : reason == MachineStatus.STAR_TIRED ? Math.round(seen.star().stability() * 100) : reason == MachineStatus.HOLE_TOO_LIGHT ? (int) seen.star().mass() : 0;
	}

	public boolean flying() {
		return level != null && level.isClientSide() ? shown.phase != IDLE : phase != IDLE;
	}

	public Flight flight() {
		return shown;
	}

	/** For the tests: skips to the end of the current lap, or of the current trip. */
	public void hurry(ServerLevel level) {
		age = Math.max(age, (phase == CIRCLING ? lapTicks(level) : TRIP) - 1);
	}

	public int phase() {
		return phase;
	}

	public int laps() {
		return laps;
	}

	// ---- What it takes

	/** What flies stays in here, and nobody may touch it. */
	@Override
	public boolean locked(int slot) {
		return slot < ForgingRecipe.SLOTS && flying();
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return locked(slot) ? ItemStack.EMPTY : super.removeItem(slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return locked(slot) ? ItemStack.EMPTY : super.removeItemNoUpdate(slot);
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return level != null && mayLay(level, this, slot, stack);
	}

	/** Each kind of piece has a place of its own, and only what may still become something is taken: a hopper never blocks it. */
	public static boolean mayLay(Level level, Container forge, int slot, ItemStack stack) {
		if (slot == FLASKS) {
			return stack.is(ModItems.EMPTY_AMPOULE);
		}
		if (slot >= ForgingRecipe.SLOTS || forge.getItem(slot).isEmpty() && forge instanceof StarForgeBlockEntity own && own.flying()) {
			// Once the pieces have left, nothing new may join them: only more of the same, for the next time.
			return false;
		}
		List<ItemStack> pieces = new ArrayList<>();
		for (int other = 0; other < ForgingRecipe.SLOTS; other++) {
			ItemStack there = forge.getItem(other);
			if (other != slot && !there.isEmpty() && ItemStack.isSameItem(there, stack)) {
				return false;
			}
			pieces.add(other == slot ? stack : there);
		}
		return ModRecipes.forging(level).stream().anyMatch(recipe -> recipe.value().mayBecome(pieces));
	}

	// ---- What is shown and saved

	@Override
	protected float intensity() {
		return phase == IDLE ? 0 : phase == CIRCLING ? Math.min(1, 0.4F + 0.6F * laps / Math.max(1, needed)) : 0.4F;
	}

	@Override
	protected float[] progress() {
		return new float[] {phase == CIRCLING && level instanceof ServerLevel serverLevel ? Math.round(32F * age / lapTicks(serverLevel)) / 32F : 0};
	}

	@Override
	protected int energyRate() {
		return 0;
	}

	@Override
	public int comparatorSignal() {
		return phase == IDLE ? 0 : Math.min(15, laps);
	}

	@Override
	protected int[] dials() {
		return new int[] {phase, laps, needed, seen.star() == null ? 0 : (int) Math.round(seen.distance())};
	}

	/** The four pieces, then what is ready. */
	@Override
	protected List<ItemStack> displayedItems() {
		List<ItemStack> shown = pieces();
		shown.add(getItem(RESULT));
		return shown;
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}

	/** Broken and carried away, it holds its pieces as before. Only a world that sleeps finds them where they were in the sky. */
	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (phase != IDLE) {
			output.putInt("flight", phase);
			output.putInt("flight_age", age);
			output.putInt("laps", laps);
			output.putInt("laps_needed", needed);
			output.storeNullable("star", BlockPos.CODEC, anchor);
		}
		output.putBoolean("powered", powered);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		phase = Math.clamp(input.getIntOr("flight", IDLE), IDLE, FALLING);
		age = Math.max(0, input.getIntOr("flight_age", 0));
		laps = Math.max(0, input.getIntOr("laps", 0));
		needed = Math.max(0, input.getIntOr("laps_needed", 0));
		powered = input.getBooleanOr("powered", false);
		anchor = input.read("star", BlockPos.CODEC).orElse(null);
	}

	@Override
	protected void writeMore(ValueOutput output) {
		if (phase != IDLE && level instanceof ServerLevel serverLevel) {
			output.putInt("phase", phase);
			output.putLong("since", serverLevel.getGameTime() - age);
			output.putInt("needed", needed);
			output.putInt("lap_ticks", lapTicks(serverLevel));
			output.putInt("turns", laps);
			output.putFloat("left", left);
			output.storeNullable("anchor", BlockPos.CODEC, anchor);
		}
	}

	@Override
	protected void readMore(ValueInput input) {
		shown = new Flight(input.getIntOr("phase", IDLE), input.getLongOr("since", 0), input.getIntOr("needed", 0), Math.max(1, input.getIntOr("lap_ticks", 120)),
				input.read("anchor", BlockPos.CODEC).orElse(null), input.getIntOr("turns", 0), input.getFloatOr("left", 0));
	}
}
