package fr.vyral.protostar.machine;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.StructureCheck;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.plasma.ChamberPortBlock;
import fr.vyral.protostar.plasma.ChamberPortBlockEntity;
import fr.vyral.protostar.plasma.HeatBalance;
import fr.vyral.protostar.plasma.PlasmaAccident;
import fr.vyral.protostar.plasma.PlasmaCoreBlock;
import fr.vyral.protostar.recipe.PlasmaRecipe;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModRecipes;
import fr.vyral.protostar.registry.ModSounds;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A ring of plasma held by magnets, that vaporizes four ores at once. Its heat is a balance: the lever and the fusion
 * push it up, the crown and the ore pull it down. Everything it holds lives in the core, whatever happens to the walls.
 */
public final class PlasmaChamberBlockEntity extends MachineBlockEntity implements MultiblockCore {
	public static final int LANES = 4;
	public static final int HYDROGEN = 0;
	public static final int WATER = 1;
	public static final int HELIUM = 2;

	/** What the interface shows besides the usual: see {@link #dials}. */
	public static final int DIAL_KELVIN = 0;
	public static final int DIAL_SETTLING = 1;
	public static final int DIAL_STRAIN = 2;
	public static final int DIAL_LEVER = 3;
	public static final int DIAL_SPEED = 4;

	/** Buttons of the interface: one for each position of the lever, then the purge. */
	public static final int PURGE_BUTTON = HeatBalance.NOTCHES + 1;

	private static final long MILLIBUCKET = FluidConstants.BUCKET / 1000;
	private static final float BROKEN_COOLING = 100;
	private static final float PURGED_KELVIN = 2_000;
	private static final int RECOVERY_TICKS = 600;
	private static final int SETTLE_INTERVAL = 20;
	private static final int LONGEST_COUNTDOWN = 600;
	/** Farther than that, nobody could answer the alarm. */
	private static final double WITNESS_RANGE = 48;
	private static final float RED_HOT = 1_000;
	/** Light of the core: above each of these temperatures, one step more. */
	private static final float[] GLOW_STEPS = {RED_HOT, 4_000, 7_500};
	private static final float GLOW_HYSTERESIS = 300;

	private final StructureCheck check;
	private final Lane[] lanes = {new Lane(0), new Lane(1), new Lane(2), new Lane(3)};
	private boolean whole;
	/** Whether it was already whole when it was saved: waking up is not worth a fanfare. */
	private boolean knownWhole;
	private boolean poweredPorts;
	private boolean redstoneKnown;
	private Signal shownSignal = Signal.OFF;

	private float kelvin = HeatBalance.COLD;
	/** How close the accident is, from 0 to 1. */
	private float strain;
	private int notch;
	/** Ticks left before the chamber works again after an accident. */
	private int recovery;

	private float settling = HeatBalance.COLD;
	private int used;
	private int recovered;
	private float recoveredRest;
	private int clock;
	private boolean wasAlarmed;
	private boolean hushed;
	private int purging;

	public PlasmaChamberBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.PLASMA_CORE, MachineKind.PLASMA_CHAMBER, pos, state);
		check = new StructureCheck(ChamberBlueprint.PLAN, pos);
	}

	// ---- Structure

	@Override
	public Blueprint blueprint() {
		return ChamberBlueprint.PLAN;
	}

	@Override
	public boolean isWhole() {
		if (level != null && level.isClientSide()) {
			return visual() != Visual.NONE && visual().status() != MachineStatus.INCOMPLETE && visual().status() != MachineStatus.RECOVERING;
		}
		return whole;
	}

	public int missingParts() {
		return check.missing();
	}

	@Override
	public void partChanged(ServerLevel level, BlockPos pos) {
		if (check.look(level, pos)) {
			applyStructure(level);
		}
	}

	/** Opens or closes the chamber, depending on what was last seen of its parts. */
	private void applyStructure(ServerLevel level) {
		if (check.result() == StructureCheck.Result.COMPLETE && !whole) {
			// Something may have vanished in silence since it was last seen: look at everything again before closing.
			check.forget();
			check.tick(level);
		}
		StructureCheck.Result result = check.result();
		if (result == StructureCheck.Result.COMPLETE && !whole) {
			whole = true;
			connectPorts(level);
			redstoneKnown = false;
			if (!knownWhole) {
				sound(level, ModSounds.CHAMBER_CLOSED, 1, 1);
				celebrate(level, "chamber_built");
			}
			knownWhole = true;
			setChanged();
		} else if (result == StructureCheck.Result.BROKEN && (whole || knownWhole)) {
			whole = false;
			knownWhole = false;
			releasePorts(level, worldPosition);
			setChanged();
		}
	}

	/** Turns the ports outwards, and tells the cables, pipes and rails around that there is something to serve. */
	private void connectPorts(ServerLevel level) {
		shownSignal = status().signal();
		for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
			BlockPos pos = worldPosition.offset(cell.offset());
			if (cell.part() == ChamberBlueprint.PORT && level.getBlockState(pos).getBlock() instanceof ChamberPortBlock) {
				BlockState state = level.getBlockState(pos).setValue(ChamberPortBlock.FACING, cell.outward()).setValue(ChamberPortBlock.SIGNAL, shownSignal);
				level.setBlock(pos, state, Block.UPDATE_CLIENTS);
				if (level.getBlockEntity(pos) instanceof ChamberPortBlockEntity port) {
					port.belongTo(this);
				}
				level.updateNeighborsAt(pos, state.getBlock());
			}
		}
	}

	/** Turns the lamps off, and tells the cables that nothing is there any more. The core may already be gone. */
	public static void releasePorts(ServerLevel level, BlockPos core) {
		for (Blueprint.Cell cell : ChamberBlueprint.PLAN.cells()) {
			BlockPos pos = core.offset(cell.offset());
			if (cell.part() == ChamberBlueprint.PORT && Cluster.isPresent(level, pos) && level.getBlockState(pos).getBlock() instanceof ChamberPortBlock port) {
				level.setBlock(pos, level.getBlockState(pos).setValue(ChamberPortBlock.SIGNAL, Signal.OFF), Block.UPDATE_CLIENTS);
				level.updateNeighborsAt(pos, port);
			}
		}
	}

	private static BlockPos portOffset(Direction side) {
		return switch (side) {
			case UP -> new BlockPos(0, 1, 0);
			case DOWN -> new BlockPos(0, -1, 0);
			default -> new BlockPos(side.getStepX() * 2, -1, side.getStepZ() * 2);
		};
	}

	/** What leaves the machine leaves through its ports, and nowhere else. */
	@Override
	protected @Nullable BlockPos facePos(Direction side) {
		return whole ? worldPosition.offset(portOffset(side)) : null;
	}

	/** What may cross the sides changed: those who are plugged into the ports must know. */
	@Override
	protected void sidesChanged(Level level) {
		super.sidesChanged(level);
		forEachPort(level, (pos, port) -> level.updateNeighborsAt(pos, port));
	}

	@Override
	protected void comparatorChanged(ServerLevel level) {
		forEachPort(level, (pos, port) -> level.updateNeighbourForOutputSignal(pos, port));
	}

	private void forEachPort(Level level, BiConsumer<BlockPos, Block> action) {
		for (Direction side : Direction.values()) {
			BlockPos pos = worldPosition.offset(portOffset(side));
			if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof ChamberPortBlock port) {
				action.accept(pos, port);
			}
		}
	}

	/** One of the ports has a new neighbour, or a new signal. */
	public void redstoneChanged() {
		redstoneKnown = false;
	}

	private boolean stoppedByRedstone(ServerLevel level) {
		if (!redstoneKnown) {
			redstoneKnown = true;
			poweredPorts = false;
			for (Direction side : Direction.values()) {
				BlockPos port = worldPosition.offset(portOffset(side));
				poweredPorts |= Cluster.isPresent(level, port) && level.hasNeighborSignal(port);
			}
		}
		return poweredPorts;
	}

	private void showSignal(ServerLevel level) {
		Signal signal = status().signal();
		if (signal == shownSignal) {
			return;
		}
		shownSignal = signal;
		for (Direction side : Direction.values()) {
			BlockPos pos = worldPosition.offset(portOffset(side));
			if (Cluster.isPresent(level, pos) && level.getBlockState(pos).getBlock() instanceof ChamberPortBlock) {
				level.setBlock(pos, level.getBlockState(pos).setValue(ChamberPortBlock.SIGNAL, signal), Block.UPDATE_CLIENTS);
			}
		}
	}

	// ---- Work

	@Override
	protected void work(ServerLevel level) {
		clock++;
		used = 0;
		recovered = 0;
		recovery = Math.max(0, recovery - 1);
		purging = Math.max(0, purging - 1);
		if (check.tick(level)) {
			applyStructure(level);
		}
		if (check.result() == StructureCheck.Result.UNKNOWN) {
			// Half of it sleeps: nothing moves until it wakes up.
			return;
		}
		if (whole) {
			burn(level);
			if (kelvin > RED_HOT && clock % 10 == 0) {
				scorch(level);
			}
		} else {
			leak(level);
		}
		showGlow(level);
		showSignal(level);
	}

	/** Without its walls, the plasma simply goes out, in a lot of steam. */
	private void leak(ServerLevel level) {
		if (kelvin > HeatBalance.COLD) {
			if (kelvin > RED_HOT && clock % 2 == 0) {
				steam(level, 6);
			}
			if (clock % 20 == 0 && kelvin > RED_HOT) {
				sound(level, ModSounds.PURGE, 0.6F, 1.2F);
			}
			kelvin = Math.max(HeatBalance.COLD, kelvin - BROKEN_COOLING);
			markUnsaved();
		}
		strain = Math.max(0, strain + HeatBalance.strain(0));
		settling = HeatBalance.COLD;
		wasAlarmed = false;
		if (recovery > 0) {
			report(MachineStatus.RECOVERING, seconds(recovery));
		} else {
			report(MachineStatus.INCOMPLETE, check.missing());
		}
	}

	private void burn(ServerLevel level) {
		spreadInputs(LANES);
		boolean stopped = stoppedByRedstone(level);
		int asked = stopped || recovery > 0 ? 0 : notch;
		float fusion = HeatBalance.fusion(kelvin);
		long hydrogen = Math.round((1 + 4 * fusion) * MILLIBUCKET);
		boolean fuelled = tanks.get(HYDROGEN).amount >= hydrogen;
		int wanted = 0;
		float fed = 0;
		if (asked > 0 && fuelled) {
			wanted = Math.max(1, Math.round(HeatBalance.energyUse(asked) * modifiers.energyUse() * ProtostarConfig.get().energyCost()));
			used = (int) energy.consume(wanted);
			fed = (float) used / wanted;
			if (used > 0) {
				tanks.get(HYDROGEN).consume(hydrogen);
				makeHelium(level, Math.round(fusion * MILLIBUCKET));
			}
		}

		MachineStatus trouble = null;
		float least = 0;
		int busy = 0;
		float[] ores = new float[LANES];
		for (Lane lane : lanes) {
			MachineStatus reason = lane.prepare(level);
			if (reason != null && reason != MachineStatus.WAITING_INPUT) {
				trouble = reason;
			} else if (reason == null) {
				least = least == 0 ? lane.recipe.kelvin() : Math.min(least, lane.recipe.kelvin());
				if (kelvin > lane.recipe.kelvin()) {
					ores[busy++] = lane.recipe.kelvin();
				}
			}
		}
		ores = java.util.Arrays.copyOf(ores, busy);

		int jackets = check.count(ModBlocks.WATER_JACKET);
		long boiled = (long) Math.ceil(jackets * HeatBalance.jacketLoss(kelvin) * MILLIBUCKET);
		boolean dry = jackets > 0 && tanks.get(WATER).amount < Math.max(boiled, MILLIBUCKET);
		HeatBalance.Load load = new HeatBalance.Load(asked, fed, check.count(ModBlocks.RADIATOR), dry ? 0 : jackets, check.count(ModBlocks.THERMOPILE), modifiers.speed(), ores);
		if (!dry && boiled > 0) {
			tanks.get(WATER).consume(boiled);
		}
		recover(load.thermopiles());
		for (Lane lane : lanes) {
			lane.melt(level);
		}
		if (clock % SETTLE_INTERVAL == 0 || asked > 0 && settling == HeatBalance.COLD) {
			settling = HeatBalance.settle(kelvin, load);
		}
		float before = kelvin;
		kelvin = Math.clamp(kelvin + HeatBalance.change(kelvin, load), HeatBalance.COLD, HeatBalance.HOTTEST);
		if (kelvin != before) {
			markUnsaved();
		}
		if (before < HeatBalance.WORKING && kelvin >= HeatBalance.WORKING) {
			celebrate(level, "plasma_lit");
		}
		watch(level);
		if (whole) {
			reportWork(asked, stopped, fuelled, dry, wanted - used, trouble, least, busy);
		}
	}

	private void reportWork(int asked, boolean stopped, boolean fuelled, boolean dry, int missing, @Nullable MachineStatus trouble, float least, int busy) {
		int rounded = Math.round(kelvin / 100) * 100;
		if (recovery > 0) {
			report(MachineStatus.RECOVERING, seconds(recovery));
		} else if (kelvin > HeatBalance.LIMIT) {
			report(MachineStatus.OVERHEATING, countdown());
		} else if (stopped) {
			report(MachineStatus.REDSTONE_STOP, 0);
		} else if (asked == 0) {
			report(MachineStatus.LEVER_DOWN, 0);
		} else if (!fuelled) {
			report(MachineStatus.WAITING_HYDROGEN, 0);
		} else if (dry && kelvin > 9_000) {
			report(MachineStatus.DRY_JACKETS, 0);
		} else if (trouble != null && busy == 0) {
			report(trouble, 0);
		} else if (missing > 0) {
			report(used == 0 ? MachineStatus.NO_ENERGY : MachineStatus.LOW_ENERGY, missing);
		} else if (busy > 0) {
			report(MachineStatus.VAPORIZING, rounded);
		} else if (least > 0 && settling <= least) {
			report(MachineStatus.TOO_COLD, (int) least);
		} else if (kelvin < Math.max(HeatBalance.WORKING, least)) {
			report(MachineStatus.PREHEATING, rounded);
		} else {
			report(MachineStatus.PLASMA_READY, rounded);
		}
	}

	private static int seconds(int ticks) {
		return (ticks + 19) / 20;
	}

	/** Seconds left at the pace of the hottest moment to come: it can only be too careful. */
	private int countdown() {
		float pace = HeatBalance.strain(Math.max(kelvin, settling));
		return Math.min(LONGEST_COUNTDOWN, (int) Math.ceil((1 - strain) / Math.max(pace, 1E-6F) / 20));
	}

	private void makeHelium(ServerLevel level, long amount) {
		if (amount <= 0) {
			return;
		}
		// Like the oxygen of the electrolyzer, what nobody wants goes up the chimney.
		if (tanks.get(HELIUM).produce(FluidVariant.of(ModFluids.HELIUM), Math.min(amount, tanks.get(HELIUM).room()))) {
			celebrate(level, "first_helium");
		}
	}

	/** The energy that the thermopiles give back. Never dearer than the cheapest heat a player could have paid for. */
	private void recover(int thermopiles) {
		if (thermopiles == 0) {
			return;
		}
		recoveredRest += HeatBalance.recovered(kelvin, thermopiles) * Math.min(1, modifiers.energyUse()) * ProtostarConfig.get().energyCost();
		int full = (int) recoveredRest;
		recoveredRest -= full;
		recovered = (int) energy.produce(full);
	}

	/** Whoever is inside when the plasma lights up had time to leave. */
	private void scorch(ServerLevel level) {
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, cavity())) {
			victim.igniteForSeconds(3);
			victim.hurtServer(level, PlasmaAccident.damage(level, null), 2 + 4 * kelvin / HeatBalance.HOTTEST);
		}
	}

	private AABB cavity() {
		return new AABB(worldPosition).inflate(1, 0, 1).deflate(0.05);
	}

	private void showGlow(ServerLevel level) {
		int glow = getBlockState().getValue(PlasmaCoreBlock.GLOW);
		int wanted = 0;
		for (int step = 0; step < GLOW_STEPS.length; step++) {
			if (kelvin > GLOW_STEPS[step] - (glow > step ? GLOW_HYSTERESIS : 0)) {
				wanted = step + 1;
			}
		}
		if (wanted != glow) {
			level.setBlock(worldPosition, getBlockState().setValue(PlasmaCoreBlock.GLOW, wanted), Block.UPDATE_CLIENTS);
		}
	}

	private final class Lane {
		private final int slot;
		private float progress;
		private ItemStack cachedInput = ItemStack.EMPTY;
		private int cachedGeneration;
		private @Nullable PlasmaRecipe recipe;
		private ItemStack result = ItemStack.EMPTY;
		private boolean ready;

		private Lane(int slot) {
			this.slot = slot;
		}

		/** Returns null when only heat is missing, or the reason why this lane cannot work. */
		private @Nullable MachineStatus prepare(ServerLevel level) {
			ready = false;
			ItemStack input = getItem(slot);
			if (input.isEmpty()) {
				progress = 0;
				return MachineStatus.WAITING_INPUT;
			}
			if (cachedGeneration != ModRecipes.generation() || !ItemStack.isSameItemSameComponents(cachedInput, input)) {
				// Another item starts from scratch. After loading, nothing is cached yet: the saved progress still counts.
				if (!cachedInput.isEmpty() && !ItemStack.isSameItemSameComponents(cachedInput, input)) {
					progress = 0;
				}
				cachedGeneration = ModRecipes.generation();
				cachedInput = input.copyWithCount(1);
				recipe = level.recipeAccess().getRecipeFor(ModRecipes.VAPORIZING, new SingleRecipeInput(input), level).map(RecipeHolder::value).orElse(null);
				result = recipe == null ? ItemStack.EMPTY : recipe.assemble(new SingleRecipeInput(input));
			}
			if (recipe == null || result.isEmpty()) {
				return MachineStatus.NO_RECIPE;
			}
			if (!canFit(result, slot + LANES)) {
				return MachineStatus.OUTPUT_FULL;
			}
			ready = true;
			return null;
		}

		private void melt(ServerLevel level) {
			if (!ready || recipe == null) {
				return;
			}
			progress += HeatBalance.speed(kelvin, recipe.kelvin()) * modifiers.speed() * ProtostarConfig.get().machineSpeed() / recipe.time();
			if (progress >= 1) {
				progress = 0;
				addTo(slot + LANES, result);
				getItem(slot).shrink(1);
				setChanged();
				celebrate(level, result.getCount() >= 4 ? "ore_vaporized" : "item_vaporized");
			}
		}
	}

	// ---- Danger

	/** Follows the strain, and warns louder and louder. The accident is never less than a minute away from the first alarm. */
	private void watch(ServerLevel level) {
		float before = strain;
		strain = Math.clamp(strain + HeatBalance.strain(kelvin), 0F, 1F);
		boolean alarmed = kelvin > HeatBalance.LIMIT;
		if (strain == 0) {
			if (wasAlarmed) {
				wasAlarmed = false;
				celebrate(level, "plasma_rescued");
			}
			hushed = false;
			return;
		}
		if (strain >= 0.25F) {
			wasAlarmed = true;
		}
		if (!alarmed) {
			return;
		}
		if (strain >= 1) {
			accident(level);
			return;
		}
		// Whoever was there may leave in the middle of the alarm.
		if (strain >= 0.5F && (before < 0.5F || clock % 20 == 0) && nobodyAround(level)) {
			purge(level);
			return;
		}
		if (strain >= 0.85F) {
			if (!hushed) {
				hushed = true;
				tellAround(level, Component.translatable("message.protostar.chamber_sneeze"));
				sound(level, ModSounds.HUSH, 1.5F, 0.6F);
			}
		} else if (clock % (strain < 0.5F ? 40 : 20) == 0) {
			sound(level, ModSounds.KLAXON, 2, strain < 0.5F ? 1 : 1.12F);
		}
	}

	private boolean nobodyAround(ServerLevel level) {
		Vec3 center = Vec3.atCenterOf(worldPosition);
		return level.players().stream().noneMatch(player -> !player.isSpectator() && player.position().closerThan(center, WITNESS_RANGE));
	}

	private void tellAround(ServerLevel level, Component message) {
		Vec3 center = Vec3.atCenterOf(worldPosition);
		level.players().stream().filter(player -> player.position().closerThan(center, 24)).forEach(player -> player.sendOverlayMessage(message));
	}

	/** The chamber sneezes: some panes fly off, and nothing else is lost. */
	private void accident(ServerLevel level) {
		if (!ProtostarConfig.get().chamberAccidents()) {
			purge(level);
			return;
		}
		calm(HeatBalance.COLD);
		recovery = RECOVERY_TICKS;
		// It was not a rescue.
		wasAlarmed = false;
		PlasmaAccident.burst(level, worldPosition);
		reportNow(level, MachineStatus.RECOVERING, seconds(recovery));
		celebrate(level, "chamber_burst");
	}

	/** Opens every valve: the heat goes away as steam, with the work in progress. */
	public void purge(ServerLevel level) {
		if (kelvin <= RED_HOT && strain == 0) {
			return;
		}
		for (Lane lane : lanes) {
			lane.progress = 0;
		}
		calm(Math.min(kelvin, PURGED_KELVIN));
		wasAlarmed = false;
		purging = 40;
		PlasmaAccident.plume(level, worldPosition);
		sound(level, ModSounds.PURGE, 1.6F, 1);
		celebrate(level, "chamber_purged");
	}

	private void calm(float temperature) {
		kelvin = temperature;
		strain = 0;
		notch = 0;
		settling = HeatBalance.COLD;
		setChanged();
	}

	private void steam(ServerLevel level, int count) {
		level.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, count, 1.4, 0.5, 1.4, 0.06);
	}

	private void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume, pitch);
	}

	// ---- Controls

	@Override
	public boolean pressButton(ServerPlayer player, int button) {
		if (button >= 0 && button <= HeatBalance.NOTCHES) {
			setLever(button);
			return true;
		}
		if (button == PURGE_BUTTON) {
			purge(player.level());
			return true;
		}
		return false;
	}

	public void setLever(int position) {
		int wanted = Math.clamp(position, 0, HeatBalance.NOTCHES);
		if (wanted != notch) {
			notch = wanted;
			if (level instanceof ServerLevel serverLevel) {
				sound(serverLevel, ModSounds.LEVER, 0.8F, 0.8F + 0.12F * notch);
			}
			setChanged();
		}
	}

	public int lever() {
		return notch;
	}

	public float kelvin() {
		return kelvin;
	}

	/** Only for the commands and the tests. */
	public void setKelvin(float temperature) {
		kelvin = Math.clamp(temperature, HeatBalance.COLD, HeatBalance.HOTTEST);
		setChanged();
	}

	public float strain() {
		return strain;
	}

	/** Only for the commands and the tests. */
	public void setStrain(float value) {
		strain = Math.clamp(value, 0F, 1F);
		setChanged();
	}

	public int recovery() {
		return recovery;
	}

	@Override
	public int comparatorSignal() {
		return kelvin < RED_HOT ? 0 : Math.min(15, (int) (kelvin / 800));
	}

	// ---- What is shown and saved

	@Override
	public Component getDisplayName() {
		return Component.translatable("container.protostar.plasma_chamber");
	}

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return level != null && ModRecipes.canVaporize(level, stack);
	}

	@Override
	protected float intensity() {
		return (kelvin - HeatBalance.COLD) / (HeatBalance.HOTTEST - HeatBalance.COLD);
	}

	/** The strain, four times larger to be sent in fine steps. Below zero while it purges. */
	@Override
	protected float detail() {
		return purging > 0 ? -1 : strain * 4;
	}

	@Override
	protected float secondaryGauge() {
		return strain;
	}

	@Override
	protected float[] progress() {
		return new float[] {lanes[0].progress, lanes[1].progress, lanes[2].progress, lanes[3].progress};
	}

	@Override
	protected int energyRate() {
		return recovered - used;
	}

	@Override
	protected int[] dials() {
		return new int[] {Math.round(kelvin), Math.round(settling / 50) * 50, Math.round(strain * 1000), notch, Math.round(HeatBalance.speed(kelvin, HeatBalance.WORKING) * modifiers.speed() * 100)};
	}

	/** What is melting, or what is ready while nobody took it. */
	@Override
	protected List<ItemStack> displayedItems() {
		return List.of(shown(0), shown(1), shown(2), shown(3));
	}

	private ItemStack shown(int lane) {
		return getItem(lane).isEmpty() ? getItem(lane + LANES) : getItem(lane);
	}

	/**
	 * All zero for a cold chamber with its lever down: nothing to remember. New values go at the end only.
	 * The strain is left out on purpose: whoever comes back always gets the whole minute of alarm.
	 */
	@Override
	protected float[] saveWork() {
		return new float[] {kelvin - HeatBalance.COLD, notch, lanes[0].progress, lanes[1].progress, lanes[2].progress, lanes[3].progress, recovery};
	}

	@Override
	protected void loadWork(float[] work) {
		kelvin = Math.clamp(HeatBalance.COLD + work[0], HeatBalance.COLD, HeatBalance.HOTTEST);
		strain = 0;
		notch = Math.clamp(Math.round(work[1]), 0, HeatBalance.NOTCHES);
		for (int lane = 0; lane < LANES; lane++) {
			lanes[lane].progress = work[lane + 2];
		}
		recovery = Math.round(work[6]);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("whole", knownWhole);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		knownWhole = input.getBooleanOr("whole", false);
	}
}
