package fr.vyral.protostar.machine;

import fr.vyral.protostar.cinema.Audience;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.dome.DomeCoreBlockEntity;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.Experiment;
import fr.vyral.protostar.dome.FightView;
import fr.vyral.protostar.dome.Laboratory;
import fr.vyral.protostar.hole.Devourer;
import fr.vyral.protostar.hole.HoleFight;
import fr.vyral.protostar.hole.Precession;
import fr.vyral.protostar.hole.WhiteHoles;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.StructureCheck;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModFluids;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.Eruption;
import fr.vyral.protostar.star.Ignition;
import fr.vyral.protostar.star.PylonHeadBlock;
import fr.vyral.protostar.star.Pylons;
import fr.vyral.protostar.star.Quasar;
import fr.vyral.protostar.star.QuasarShards;
import fr.vyral.protostar.star.Rhythm;
import fr.vyral.protostar.star.RingBlueprint;
import fr.vyral.protostar.star.StarAccident;
import fr.vyral.protostar.star.StarAnchorBlock;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarDropEntity;
import fr.vyral.protostar.star.StarEater;
import fr.vyral.protostar.star.StarFood;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarSeed;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import fr.vyral.protostar.star.StarTicket;
import fr.vyral.protostar.star.StarView;
import fr.vyral.protostar.star.Survivors;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The heart of the ring: it gathers what the ignition needs, holds the star, feeds it and listens to it. Everything about
 * the star lives here. The {@link StarIndex} only shows it to those who are far away.
 */
public final class StarAnchorBlockEntity extends MachineBlockEntity implements MultiblockCore {
	public static final int FEEDERS = 3;
	public static final int HYDROGEN = 0;
	public static final int HELIUM = 1;

	/** What a star costs, all at once, at the very moment it is born. */
	public static final long IGNITION_ENERGY = 3_000_000;
	public static final int IGNITION_HYDROGEN = 48;
	public static final int IGNITION_HELIUM = 6;
	/** While a star burns, the anchor keeps little: a power cut must matter. */
	private static final long BURNING_CAPACITY = 40_000;

	/** Buttons of the interface. The valve and the squeeze have one for each position. */
	public static final int IGNITE_BUTTON = 0;
	public static final int VENT_BUTTON = 1;
	public static final int HELIUM_BUTTON = 2;
	public static final int VALVE_BUTTONS = 10;
	public static final int SQUEEZE_BUTTONS = 20;

	/** What the interface shows besides the usual: see {@link #dials}. */
	public static final int DIAL_PHASE = 0;
	public static final int DIAL_AGE = 1;
	public static final int DIAL_MASS = 2;
	public static final int DIAL_KELVIN = 3;
	public static final int DIAL_STABILITY = 4;
	public static final int DIAL_VALVE = 5;
	public static final int DIAL_SQUEEZE = 6;
	public static final int DIAL_HELIUM = 7;
	public static final int DIAL_SETTLED_MASS = 8;
	public static final int DIAL_SETTLED_KELVIN = 9;
	public static final int DIAL_FIELD = 10;
	public static final int DIAL_LIGHT = 11;
	public static final int DIAL_AMPOULES = 12;
	public static final int DIAL_STAGE = 13;
	/** Three more stocks for the ignition, each out of a thousand. */
	public static final int DIAL_READY = 14;
	/** Where it stands, on three dials: the interface looks for its star in the sky. */
	public static final int DIAL_PLACE = 17;
	/** How far from the anchor its end would destroy everything, in blocks. 0 when it would not. */
	public static final int DIAL_DANGER = 20;

	private static final long MILLIBUCKET = FluidConstants.BUCKET / 1000;
	private static final int PUBLISH_INTERVAL = 10;
	private static final int SKY_INTERVAL = 20;
	private static final int FEED_INTERVAL = 10;
	private static final int HEADS_INTERVAL = 20;
	/** The honours of a birth wait for the end of the show: a message over the first light would spoil it. */
	private static final int BIRTH_HONOURS = 200;
	private static final int RETRY_TICKS = 100;
	/** Beyond what its end would destroy: whoever has run far enough to be safe still sees it, and it does not wait for them. */
	private static final double WITNESS_RANGE = 96;
	private static final double CELEBRATION_RANGE = 128;
	private static final double INTERFACE_RANGE = 40;
	/** The free space that a star needs around its middle, in blocks. */
	private static final int CLEARANCE = 7;
	/** Up to the top of the heaviest yellow dwarf. */
	private static final int ROOM_ABOVE = 27;
	private static final double LEAST_DISTANCE = 160;
	private static final int LENS_MEMORY = 40;
	/** The most that one lens gathers, per tick. */
	private static final double LENS = 160;
	private static final double GREAT_LENS = 640;
	/** What a whole eruption costs, and what each drop picked up gives back. */
	private static final double ERUPTION_STABILITY = 0.3;
	private static final double HARVEST_STABILITY = 0.02;
	/** The noise comes first, then the drops. */
	private static final int PENDING_DELAY = 30;
	private static final int PENDING_INTERVAL = 5;
	/** This many lenses together make music, and this many turns of it make a drop. */
	private static final int CHORD_LENSES = 6;
	private static final int CHORD_TURNS = 40;
	/** A hole kept for a whole hour without a single alarm. Said again every minute, for those who come home late. */
	private static final int KEPT_TICKS = 72_000;
	private static final int KEPT_INTERVAL = 1_200;
	/** The least that a hole gains from anything, and what really calms it: exotic matter, or a star of the Nether. */
	private static final double LEAST_BITE = 0.002;
	private static final double SOOTHING = 0.2;
	private static final int FIGHT_SYNC = 5;
	private static final int COME_BACK = 100;
	/** While it fights, its disc burns with what it tears from the walls. */
	private static final double FIGHT_KELVIN = 34_000;
	private static final double VENTED_GRIP = 0.35;
	/** Where the show of a pulsar starts, once the dark is over. */
	private static final int PULSAR_SHOW = 160;
	private static final int TEAR_STEP = 18;
	private static final int ESCAPE_FILM = 240;
	private static final int JOLT_WARNING = 600;
	private static final int JOLT_TICKS = 160;
	private static final int JOLT_HOLD = 40;
	private static final double JOLT_COST = 0.3;
	/** To catch a hole that its quasar tore loose: the helm held straight up for this long. It strikes at these moments. */
	private static final int LAST_HOLD = 360;
	private static final int[] LAST_STRIKES = {200, 420};
	/** The length of its cinematic, from the omen on, and how long its axis stays straight once it is lit, in ticks. */
	private static final int QUASAR_FILM = 346;
	private static final int QUASAR_CALM = QUASAR_FILM - Quasar.OMEN + 20;
	private static final int QUASAR_MINUTE = 1_200;
	/** From this angle on, the console speaks of nothing else. */
	private static final double LEANING = 4;
	/** Under a whole dome, a hole eats by the mouthful: this often, and this much at most. */
	private static final int GORGE_INTERVAL = 5;
	private static final int MOUTHFUL = 8;
	private static final double LEAST_ROOM = 0.01;
	/** From here on, the console speaks of its appetite. */
	private static final double PECKISH = 0.05;
	/** A pulsar that loses less than this has nothing to complain about. */
	private static final double GOOD_ENOUGH = 0.1;

	private final StructureCheck check;
	private boolean whole;
	private boolean knownWhole;
	private boolean asleep = true;
	private int clock;
	private int used;
	private double wantedField;
	private double hold = 1;
	private int blockedSky;
	private boolean skyKnown;
	private int ampoules;
	private int retry;
	private static final int WHITE_HOLE_INTERVAL = 20;
	/** While another hole eats in the same world, the alarm of this one stops here, in ticks before the end. */
	private static final int ONE_MEAL_AT_A_TIME = 200;
	/** Who is this close sees the birth through the eyes of the cinematic. */
	private static final double FILM_RANGE = 48;
	/** Since when an alarm waits for somebody to hear it, or below 0. */
	private long waiting = -1;
	private int heliumRest;
	private boolean wasReady;
	/** Somebody dared: from the heart of iron to the last lock. */
	private @Nullable Experiment experiment;
	private final HoleFight.Orders orders = new HoleFight.Orders();
	/** Before the fight goes on, once somebody is back. */
	private int pause;
	private int joltWait;
	private int joltAge = -1;
	private int joltSide;
	private int joltHeld;
	/** The jet of its quasar has come down and tore it loose: its ring is not enough any more, somebody must hold it. */
	private boolean tornLoose;
	/** What the lenses took from the light since the last tick: the console drinks the rest. */
	private double taken;

	private int valve = 1;
	private int squeeze;
	private boolean helium;
	private @Nullable StarState star;
	private @Nullable StarView shown;
	/** The lenses that see the star, with the time of their last visit. */
	private final Map<BlockPos, Long> lenses = new HashMap<>();
	private long lastMeal = Long.MIN_VALUE / 2;
	/** Only for a giant: whether somebody is there to catch what it throws. */
	private boolean witness;
	/** What something thrown in is about to throw out. */
	private int pendingDrops;
	private int pendingIn;
	private int pendingWay;
	/** Only for a pulsar, during this turn of its beam: the part of its light that was taken, and the lenses in rhythm. */
	private double caught;
	private int tuned;
	/** The same for the turn before, then how many whole turns every lens has been in rhythm. */
	private double missed;
	private int outOfTune;
	private int chord;

	public StarAnchorBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.STAR_ANCHOR, MachineKind.STAR_ANCHOR, pos, state);
		check = new StructureCheck(RingBlueprint.PLAN, pos);
	}

	// ---- Structure

	@Override
	public Blueprint blueprint() {
		return RingBlueprint.PLAN;
	}

	/** While a part of the ring sleeps, it stays what it was: a pylon that nobody sees is not a broken one. */
	@Override
	public boolean isWhole() {
		if (level != null && level.isClientSide()) {
			return visual() != Visual.NONE && visual().status() != MachineStatus.INCOMPLETE && visual().status() != MachineStatus.PYLONS_LOST;
		}
		return whole || asleep && knownWhole;
	}

	@Override
	public void partChanged(ServerLevel level, BlockPos pos) {
		if (check.look(level, pos)) {
			applyStructure(level);
		}
	}

	/** Whether every pylon is really there, and seen. */
	private boolean ringAwake(ServerLevel level) {
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			if (!Cluster.isPresent(level, worldPosition.offset(Pylons.FEET.get(pylon)))) {
				return false;
			}
		}
		return true;
	}

	private void applyStructure(ServerLevel level) {
		if (check.anyUnknown()) {
			return;
		}
		boolean complete = check.result() == StructureCheck.Result.COMPLETE;
		if (complete == whole) {
			return;
		}
		whole = complete;
		if (complete) {
			skyKnown = false;
			if (!knownWhole) {
				sound(level, ModSounds.CHAMBER_CLOSED, 1.5F, 0.8F);
				honour(level, "ring_built");
			}
		}
		knownWhole = complete;
		setChanged();
	}

	/** One bit for each pylon whose nine blocks are in place. */
	public int standingPylons() {
		int standing = 0;
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			boolean stands = true;
			for (int height = 0; height < Pylons.HEIGHT; height++) {
				stands &= check.fits(RingBlueprint.cell(pylon, height));
			}
			standing |= stands ? 1 << pylon : 0;
		}
		return standing;
	}

	// ---- Work

	@Override
	protected void work(ServerLevel level) {
		clock++;
		used = 0;
		waiting = star != null && star.phase() == StarPhase.ALARM ? waiting : -1;
		retry = Math.max(0, retry - 1);
		boolean awake = ringAwake(level);
		if (awake && check.tick(level)) {
			applyStructure(level);
		}
		boolean slept = asleep;
		asleep = !awake || check.anyUnknown();
		if (asleep) {
			if (star != null && star.phase() == StarPhase.ALARM) {
				star.setAge(0);
			} else if (star != null && star.phase() == StarPhase.COLLAPSING) {
				StarAccident.release(level, worldPosition);
				star.enter(StarPhase.ALARM);
			}
			if (star != null) {
				// Nobody holds it any more: it goes out by itself.
				star.quasar().calm();
			}
			report(MachineStatus.STAR_ASLEEP, 0);
			publish(level, !slept);
			return;
		}
		energy.setCapacity(star != null && star.phase() != StarPhase.IGNITING ? BURNING_CAPACITY : kind().capacity());
		if (star == null) {
			prepare(level);
		} else {
			switch (star.phase()) {
				case IGNITING -> ignite(level, star);
				case COLLAPSING -> collapse(level, star);
				case TURNING -> turn(level, star);
				case SQUEEZING -> squeeze(level, star);
				case STRUGGLING -> struggle(level, star);
				default -> burn(level, star);
			}
		}
		if (clock % HEADS_INTERVAL == 0) {
			dressHeads(level);
		}
		publish(level, slept);
	}

	/** Shows the star to the whole level, only when it looks different. */
	private void publish(ServerLevel level, boolean atOnce) {
		if (star == null) {
			if (shown != null) {
				shown = null;
			} else if (clock % 100 == 1) {
				StarIndex.forget(level, worldPosition);
			}
			return;
		}
		StarView now = view(level, star);
		if (shown == null || atOnce || now.phase() != shown.phase() || now.asleep() != shown.asleep() || now.stage() != shown.stage() || now.pylons() != shown.pylons() || now.quasar().stage() != shown.quasar().stage() || now.quasar().stage() == Quasar.Stage.BURNING && clock % FIGHT_SYNC == 0 && !now.looksLike(shown) || !now.motion().equals(shown.motion()) || clock % PUBLISH_INTERVAL == 0 && !now.looksLike(shown)) {
			shown = now;
			StarIndex.put(level, now);
		}
	}

	private StarView view(ServerLevel level, StarState star) {
		// Nothing is counted from the start of a quiet life: it must not look new after every sleep.
		boolean same = star.phase() == StarPhase.BURNING && shown != null && shown.phase() == StarPhase.BURNING;
		long since = same ? shown.since() : waiting >= 0 ? waiting : level.getGameTime() - star.age();
		Quasar.Look quasar = asleep ? Quasar.Look.NONE : star.quasar().look();
		// The disc turns white: that is only what is seen of it, and it is not hotter for its owner.
		return new StarView(worldPosition, star.name(), star.stage(), (float) star.mass(), quasar.stage() == Quasar.Stage.CALM ? (float) star.kelvin() : star.stage().hottest(), (float) star.stability(), star.phase(), since, star.seed(),
				asleep && shown != null ? shown.pylons() : standingPylons(), squeeze, asleep || waiting >= 0, danger(StarFury.of(star.stage(), star.radius())), motion(level, star), quasar);
	}

	private StarView.Motion motion(ServerLevel level, StarState star) {
		long time = level.getGameTime();
		StarView.Motion before = shown == null ? StarView.Motion.NONE : shown.motion();
		// The same beam, one turn later, is still the same beam: the players already know where it is.
		long beat = star.stage() != StarStage.PULSAR ? 0 : time - star.turned();
		if (star.spin() == before.spin() && Math.floorMod(beat - before.beat(), (long) Rhythm.period(star.spin())) == 0) {
			beat = before.beat();
		}
		return new StarView.Motion(beat, star.spin(), star.eruptAge() < 0 ? -1 : time - star.eruptAge(), star.eruptAge() < 0 ? 0 : star.direction(), star.next());
	}

	/** Where the middle of its star is, or would be. */
	public Vec3 middle() {
		if (star == null) {
			return StarView.centre(worldPosition);
		}
		Vec3 middle = Vec3.atCenterOf(worldPosition).add(0, StarBalance.height(star.stage(), star.mass()), 0);
		HoleFight fight = experiment == null ? null : experiment.fight();
		return fight == null ? middle : middle.add(fight.x() * Laboratory.SLIDE, 0, fight.z() * Laboratory.SLIDE);
	}

	/** What the end of such a star would destroy around the anchor, in blocks: 0 when this world forbids it. */
	private static float danger(StarFury fury) {
		return ProtostarConfig.get().starAccidents() && ProtostarConfig.get().starTerrainDamage() ? (float) fury.reach() : 0;
	}

	// ---- Before the star

	private record Obstacle(MachineStatus reason, int value) {
	}

	/** The first thing that forbids the ignition, or null when everything is ready. */
	private @Nullable Obstacle obstacle(ServerLevel level) {
		if (!whole) {
			return new Obstacle(MachineStatus.INCOMPLETE, check.missing());
		}
		BlockPos middle = worldPosition.above(StarView.HEIGHT);
		if (middle.getY() + ROOM_ABOVE > level.getMaxY()) {
			return new Obstacle(MachineStatus.SKY_TOO_LOW, middle.getY() + ROOM_ABOVE - level.getMaxY());
		}
		if (!skyKnown || clock % SKY_INTERVAL == 0) {
			skyKnown = true;
			blockedSky = blockedSky(level, middle);
		}
		if (blockedSky > 0) {
			return new Obstacle(MachineStatus.SKY_BLOCKED, blockedSky);
		}
		int others = 0;
		for (StarView other : StarIndex.of(level).stars()) {
			if (other.anchor().equals(worldPosition) || other.phase() == StarPhase.FADING || other.phase() == StarPhase.BURST) {
				continue;
			}
			others++;
			double distance = Math.sqrt(other.anchor().distSqr(worldPosition));
			if (distance < LEAST_DISTANCE) {
				return new Obstacle(MachineStatus.STAR_TOO_CLOSE, (int) Math.ceil(LEAST_DISTANCE - distance));
			}
		}
		if (others >= ProtostarConfig.get().starLimit()) {
			return new Obstacle(MachineStatus.TOO_MANY_STARS, ProtostarConfig.get().starLimit());
		}
		if (energy.amount() < IGNITION_ENERGY) {
			return new Obstacle(MachineStatus.ANCHOR_CHARGING, (int) (energy.amount() * 100 / IGNITION_ENERGY));
		}
		int hydrogen = missingBuckets(HYDROGEN, IGNITION_HYDROGEN);
		if (hydrogen > 0) {
			return new Obstacle(MachineStatus.NEEDS_HYDROGEN, hydrogen);
		}
		int heliumMissing = missingBuckets(HELIUM, IGNITION_HELIUM);
		if (heliumMissing > 0) {
			return new Obstacle(MachineStatus.NEEDS_HELIUM, heliumMissing);
		}
		return ampoules < Pylons.COUNT ? new Obstacle(MachineStatus.NEEDS_AMPOULES, Pylons.COUNT - ampoules) : null;
	}

	private int missingBuckets(int tank, int wanted) {
		return (int) Math.ceilDiv(Math.max(0, wanted * FluidConstants.BUCKET - tanks.get(tank).amount), FluidConstants.BUCKET);
	}

	/** The blocks that stand where the star will be. The client finds the same ones to show them in red. */
	public static boolean inTheWay(BlockPos middle, BlockPos pos) {
		return pos.distSqr(middle) <= CLEARANCE * CLEARANCE;
	}

	public static Iterable<BlockPos> sky(BlockPos anchor) {
		BlockPos middle = anchor.above(StarView.HEIGHT);
		return BlockPos.betweenClosed(middle.offset(-CLEARANCE, -CLEARANCE, -CLEARANCE), middle.offset(CLEARANCE, CLEARANCE, CLEARANCE));
	}

	private int blockedSky(ServerLevel level, BlockPos middle) {
		int blocked = 0;
		for (BlockPos pos : sky(worldPosition)) {
			if (inTheWay(middle, pos) && Cluster.isPresent(level, pos) && !level.getBlockState(pos).isAir()) {
				blocked++;
			}
		}
		return blocked;
	}

	private void prepare(ServerLevel level) {
		countAmpoules(level);
		Obstacle obstacle = obstacle(level);
		if (obstacle == null && !wasReady) {
			honour(level, "anchor_ready");
		}
		wasReady = obstacle == null;
		report(obstacle == null ? MachineStatus.STAR_READY : obstacle.reason, obstacle == null ? 0 : obstacle.value);
	}

	private void countAmpoules(ServerLevel level) {
		ampoules = 0;
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			BlockPos head = Pylons.head(worldPosition, pylon);
			BlockState state = Cluster.isPresent(level, head) ? level.getBlockState(head) : null;
			ampoules += state != null && state.getBlock() instanceof PylonHeadBlock && state.getValue(PylonHeadBlock.PRIMED) ? 1 : 0;
		}
	}

	/** The great moment. Returns what forbids it, or null when it has started. */
	private @Nullable Obstacle start(ServerLevel level) {
		countAmpoules(level);
		skyKnown = false;
		Obstacle obstacle = asleep ? new Obstacle(MachineStatus.STAR_ASLEEP, 0) : obstacle(level);
		if (obstacle == null) {
			star = StarState.igniting(level.getRandom().nextInt());
			squeeze = 0;
			setBurning(level, true);
			StarTicket.renew(level, worldPosition);
			reportNow(level, MachineStatus.IGNITING, Ignition.BIRTH / 20);
			publish(level, true);
			Audience.invite(level, worldPosition, "ignition", Ignition.BIRTH + Ignition.SETTLED, FILM_RANGE);
			setChanged();
		}
		return obstacle;
	}

	private void ignite(ServerLevel level, StarState star) {
		star.setAge(star.age() + 1);
		int age = star.age();
		if (clock % StarTicket.RENEWAL == 0) {
			StarTicket.renew(level, worldPosition);
		}
		countAmpoules(level);
		Obstacle obstacle = obstacle(level);
		if (obstacle != null) {
			fail(level, obstacle);
			return;
		}
		lightHeads(level, Math.min(Pylons.COUNT, 1 + age / Ignition.PYLON_STEP));
		if (age >= Ignition.BIRTH) {
			birth(level, star);
			return;
		}
		report(MachineStatus.IGNITING, seconds(Ignition.BIRTH - age));
		markUnsaved();
	}

	/** Everything is paid for here, and only here. */
	private void birth(ServerLevel level, StarState star) {
		energy.consume(IGNITION_ENERGY);
		tanks.get(HYDROGEN).consume(IGNITION_HYDROGEN * FluidConstants.BUCKET);
		tanks.get(HELIUM).consume(IGNITION_HELIUM * FluidConstants.BUCKET);
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			setHead(level, pylon, false, true);
		}
		ampoules = 0;
		star.enter(StarPhase.BURNING);
		star.set(StarBalance.BIRTH_MASS, StarBalance.BIRTH_KELVIN, StarBalance.BIRTH_STABILITY);
		reportNow(level, MachineStatus.STAR_BURNING, MachineStatus.burning(star));
		publish(level, true);
		setChanged();
	}

	/** Something has just gone missing: nothing was paid yet, so nothing is lost. */
	private void fail(ServerLevel level, @Nullable Obstacle reason) {
		endStar(level);
		retry = RETRY_TICKS;
		sound(level, ModSounds.STAR_FAILED, 3, 1);
		tellAround(level, reason == null ? Component.translatable("message.protostar.ignition_stopped") : Component.translatable("message.protostar.ignition_failed", reason.reason.text(reason.value)));
		StarIndex.remove(level, worldPosition);
		shown = null;
	}

	// ---- The star

	private void burn(ServerLevel level, StarState star) {
		if (star.phase() == StarPhase.ALARM && experiment != null && experiment.fight() != null) {
			lastChance(level, star, experiment.fight());
			return;
		}
		star.setAge(star.age() + 1);
		if (star.grown() && clock % SKY_INTERVAL == 0 && watched(level)) {
			star.toldGrown();
			int zone = (int) Math.ceil(danger(StarFury.of(star.stage(), star.radius())));
			Component told = zone > 0 ? Component.translatable("message.protostar.star_grown", zone) : Component.translatable("message.protostar.star_grown.gentle");
			Vec3 here = Vec3.atCenterOf(worldPosition);
			level.players().stream().filter(player -> player.position().closerThan(here, WITNESS_RANGE)).forEach(player -> player.sendSystemMessage(told));
		}
		if (star.phase() == StarPhase.BURNING && star.age() == BIRTH_HONOURS) {
			honour(level, "star_lit");
		}
		if (star.stage() == StarStage.BLACK_HOLE && star.phase() == StarPhase.BURNING && star.age() >= KEPT_TICKS && star.age() % KEPT_INTERVAL == 0) {
			honour(level, "hole_kept");
		}
		int standing = Integer.bitCount(standingPylons());
		long wantedHydrogen = Math.round(StarBalance.hydrogenUse(star.stage(), valve) * MILLIBUCKET);
		long hydrogen = tanks.get(HYDROGEN).consume(wantedHydrogen);
		boolean heated = helium && burnHelium();
		wantedField = StarBalance.fieldWanted(star.stage(), star.mass(), squeeze, star.shuddering()) * modifiers.energyUse() * ProtostarConfig.get().energyCost();
		long asked = Math.max(1, (long) Math.ceil(wantedField));
		used = (int) energy.consume(asked);
		DomeCoreBlockEntity dome = level.getBlockEntity(worldPosition.above()) instanceof DomeCoreBlockEntity core ? core : null;
		if (dome != null && used < asked) {
			used += (int) dome.lend(asked - used);
		}
		hold = StarBalance.hold(used, asked, standing, Pylons.COUNT);
		var stage = star.stage();
		double before = star.stability();
		star.live(new StarState.Supply((double) hydrogen / MILLIBUCKET, heated, squeeze, hold, hydrogen < wantedHydrogen ? 0 : valve, missed, dome == null ? 0 : dome.grip()), level.getRandom());
		if (tornLoose) {
			catchIt(level, star, before);
		}
		if (star.stage() == StarStage.PULSAR && star.turned() == 0) {
			endTurn(level, star);
		}
		markUnsaved();
		if (star.stage() != stage) {
			honour(level, "stage_" + star.stage().id());
			sound(level, ModSounds.STAR_CHOIR, 6, 0.8F);
			tellAround(level, Component.translatable("message.protostar.new_stage", Component.translatable(star.stage().translationKey())));
		}
		if (star.stage() == StarStage.BLACK_HOLE && dome != null && dome.grip() >= 1) {
			if (clock % GORGE_INTERVAL == 0) {
				gorgeFromSlots(level, star);
			}
		} else if (clock % FEED_INTERVAL == 0) {
			feedFromSlots(level);
		}
		if (star.stage() == StarStage.BLACK_HOLE && clock % WHITE_HOLE_INTERVAL == 0) {
			// Also for the holes that were born before there were any white ones.
			WhiteHoles.open(level, worldPosition, star.seed());
		}
		StarEater.tick(level, this, star.phase());
		gorge(level, star, dome, (double) hydrogen / MILLIBUCKET);
		jolt(level, star, dome);
		erupt(level, star);
		if (StarBalance.goesOut(star.mass(), star.kelvin())) {
			goOut(level);
			return;
		}
		if (star.phase() == StarPhase.ALARM ? alarm(level, star) : slipping(level, star)) {
			return;
		}
		if (standing < Pylons.COUNT) {
			report(MachineStatus.PYLONS_LOST, Pylons.COUNT - standing);
		} else if (used < asked) {
			report(MachineStatus.WEAK_FIELD, (int) (asked - used));
		} else if (star.eruptAge() >= 0) {
			report(star.eruptAge() < Eruption.WARNING ? MachineStatus.ERUPTION_SOON : MachineStatus.ERUPTING, seconds(Eruption.WARNING - star.eruptAge()));
		} else if (star.stage() == StarStage.PULSAR && StarBalance.missedChange(missed, star.spin()) < 0 && missed > GOOD_ENOUGH) {
			report(outOfTune > 0 ? MachineStatus.OUT_OF_TUNE : MachineStatus.BEAM_WASTED, outOfTune > 0 ? outOfTune : (int) Math.round(missed * 100));
		} else if ((star.quasar().lit() || star.quasar().gorgedIn() >= 0) && sayQuasar(this::report)) {
			// It has said it.
		} else if (star.stage() == StarStage.BLACK_HOLE) {
			report(star.hungry() ? MachineStatus.HOLE_HUNGRY : star.mass() > StarBalance.HOLE_HEAVY ? MachineStatus.HOLE_HEAVY : MachineStatus.STAR_BURNING,
					star.hungry() ? (int) Math.round(star.stability() * 100) : star.mass() > StarBalance.HOLE_HEAVY ? (int) star.mass() : MachineStatus.burning(star));
		} else if (hydrogen < wantedHydrogen || valve == 0 && star.stage() != StarStage.PULSAR) {
			report(MachineStatus.STARVING, (int) Math.round(star.mass()));
		} else {
			report(MachineStatus.STAR_BURNING, MachineStatus.burning(star));
		}
	}

	// ---- Becoming something else

	/**
	 * A seed has fallen into the star.
	 *
	 * @return whether it has taken. Otherwise the star says why, and gives it back
	 */
	public boolean plant(ServerLevel level, StarSeed seed) {
		Component refusal = star == null ? Component.translatable("message.protostar.seed_young") : seed == StarSeed.IRON_HEART ? tooDangerous(level, star) : refusal(level, star, seed);
		if (refusal != null) {
			tellAround(level, refusal);
			sound(level, ModSounds.STAR_FAILED, 3, 1.3F);
			return false;
		}
		if (seed == StarSeed.IRON_HEART) {
			dare(level, star);
			return true;
		}
		star.turnInto(seed.stage());
		pendingDrops = 0;
		lenses.clear();
		sound(level, ModSounds.STAR_TURNING, 8, 1);
		reportNow(level, MachineStatus.TURNING, StarBalance.turningTicks(seed.stage()) / 20);
		publish(level, true);
		setChanged();
		return true;
	}

	private @Nullable Component refusal(ServerLevel level, StarState star, StarSeed seed) {
		if (star.stage() != seed.from()) {
			return Component.translatable(seed.from() == StarStage.BLUE_GIANT ? "message.protostar.seed_giant" : "message.protostar.seed_young");
		}
		if (star.eruptAge() >= 0) {
			return Component.translatable("message.protostar.seed_eruption");
		}
		if (star.mass() < seed.mass()) {
			return Component.translatable("message.protostar.seed_light", (int) star.mass(), (int) seed.mass());
		}
		int kelvin = (int) Math.round(star.kelvin());
		if (seed.hot() ? kelvin < seed.kelvin() : kelvin > seed.kelvin()) {
			return Component.translatable(seed.hot() ? "message.protostar.seed_cold" : "message.protostar.seed_hot", kelvin, (int) seed.kelvin());
		}
		if (star.phase() != StarPhase.BURNING || star.stability() < seed.stability()) {
			return Component.translatable("message.protostar.seed_nervous", (int) (star.stability() * 100), (int) (seed.stability() * 100));
		}
		return seed.stage() == StarStage.PULSAR ? null : noRoom(level, seed.stage());
	}

	// ---- The controlled explosion

	private @Nullable DomeCoreBlockEntity dome(ServerLevel level) {
		return level.getBlockEntity(worldPosition.above()) instanceof DomeCoreBlockEntity dome ? dome : null;
	}

	/** What forbids to throw a heart of iron in, or null. */
	private @Nullable Component tooDangerous(ServerLevel level, StarState star) {
		if (star.stage() != StarStage.BLUE_GIANT) {
			return Component.translatable("message.protostar.seed_giant");
		}
		if (star.eruptAge() >= 0) {
			return Component.translatable("message.protostar.seed_eruption");
		}
		DomeCoreBlockEntity dome = dome(level);
		if (dome == null || !dome.armed()) {
			return Component.translatable("message.protostar.seed_unarmed");
		}
		return star.phase() != StarPhase.BURNING ? Component.translatable("message.protostar.seed_nervous", (int) (star.stability() * 100), 1) : noRoom(level, StarStage.BLACK_HOLE);
	}

	/** The heart has fallen in. Its luck is drawn here, once and for all. */
	private void dare(ServerLevel level, StarState star) {
		DomeCoreBlockEntity dome = dome(level);
		RandomSource random = level.getRandom();
		experiment = new Experiment(random.nextInt(), star.mass(), dome == null ? 0 : dome.chance(level), random.nextDouble(), random.nextDouble());
		if (dome != null) {
			dome.fired(level);
		}
		star.calmDown();
		star.enter(StarPhase.SQUEEZING);
		pendingDrops = 0;
		sound(level, ModSounds.STAR_TURNING, 8, 0.8F);
		tellAround(level, Component.translatable("message.protostar.squeeze"));
		honour(level, "heart_thrown");
		publish(level, true);
		setChanged();
	}

	private void wakeDome(ServerLevel level) {
		if (clock % StarTicket.RENEWAL == 0) {
			StarTicket.renew(level, worldPosition, DomeShape.WIDE + 8);
		}
	}

	/** It bulges five times, each time towards another rib. Whoever pushes it back learns the helm, and earns some luck. */
	private void squeeze(ServerLevel level, StarState star) {
		if (experiment == null) {
			star.enter(StarPhase.BURNING);
			return;
		}
		wakeDome(level);
		boolean frozen = !attended(level);
		if (!frozen) {
			star.setAge(star.age() + 1);
			int age = star.age();
			int bulge = Experiment.bulge(age);
			int side = bulge < 0 ? -1 : Experiment.bulgeSide(experiment.seed(), bulge);
			if (bulge >= 0 && Experiment.bulgeAge(age) == 0) {
				tellAround(level, Component.translatable("message.protostar.bulge", towards(side)));
				Laboratory.sound(level, rib(side), ModSounds.STAR_RISING, 6, 1.2F);
			}
			Laboratory.helms(level, worldPosition, orders.clear());
			if (experiment.push(age, side >= 0 && orders.pushes[side] > 0)) {
				tellAround(level, Component.translatable("message.protostar.bulge_pushed", (int) Math.round(experiment.chance() * 100)));
				sound(level, ModSounds.LOCK_CLOSES, 4, 1.5F);
				honour(level, "bulge_pushed");
				Laboratory.tell(level, FightView.squeezing(worldPosition, age, experiment, orders.pushes, false));
			} else if (bulge >= 0 && Experiment.bulgeAge(age) == Experiment.BULGE_TICKS - 1 && !experiment.pushedBack()) {
				Laboratory.sound(level, rib(side), ModSounds.HOLE_STRIKES, 5, 1.3F);
			}
			markUnsaved();
		}
		if (clock % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.squeezing(worldPosition, star.age(), experiment, orders.pushes, frozen));
		}
		StarEater.tick(level, this, star.phase());
		report(MachineStatus.HOLE_SQUEEZED, seconds(Experiment.SQUEEZE - star.age()));
		if (star.age() >= Experiment.SQUEEZE) {
			Laboratory.tell(level, FightView.over(worldPosition));
			star.turnInto(StarStage.BLACK_HOLE);
			sound(level, ModSounds.STAR_TURNING, 8, 1);
			publish(level, true);
			Audience.invite(level, worldPosition, "draw", StarBalance.HOLE_TURNING_TICKS, DomeShape.WIDE + 8);
			setChanged();
		}
	}

	/** In the dark, one second too long, what was drawn long ago comes true. @return whether it is not a hole */
	private boolean reveal(ServerLevel level, StarState star) {
		switch (experiment.decide()) {
			case HOLE -> {
				return false;
			}
			case PULSAR -> {
				star.set(Math.min(star.mass(), StarBalance.PULSAR_SEED_MASS), star.kelvin(), Math.max(star.stability(), 0.5));
				star.turnInto(StarStage.PULSAR);
				star.setAge(PULSAR_SHOW);
				tellAround(level, Component.translatable("message.protostar.outcome.pulsar"));
				experiment = null;
				openDome(level);
				publish(level, true);
			}
			case CONTAINED -> contained(level, star);
		}
		setChanged();
		return true;
	}

	/** It blows up, and the dome holds: no crater, no wound. It costs the star, and two ribs. */
	private void contained(ServerLevel level, StarState star) {
		int first = Math.floorMod(experiment.seed() >> 4, DomeShape.SIDES);
		for (int side : new int[] {first, (first + 3) % DomeShape.SIDES}) {
			Laboratory.tear(level, this, side);
		}
		Survivors.protectAll(level, Vec3.atCenterOf(worldPosition), CELEBRATION_RANGE, 200);
		StarView last = view(level, star);
		// Its fire is that of a much smaller star: the rest of it stayed in the walls.
		StarView small = new StarView(last.anchor(), last.name(), StarStage.YELLOW_DWARF, 30, 9_000, 0, StarPhase.BURST, level.getGameTime(), last.seed(), last.pylons(), 0, false, 0);
		tellAround(level, Component.translatable("message.protostar.outcome.contained"));
		sound(level, ModSounds.STAR_BURST, 10, 0.7F);
		honour(level, "explosion_contained");
		endStar(level);
		openDome(level);
		StarIndex.farewell(level, small, StarPhase.BURST);
	}

	private void openDome(ServerLevel level) {
		DomeCoreBlockEntity dome = dome(level);
		if (dome != null) {
			dome.move(level, false);
		}
	}

	/** It is born, and it does not want to stay. */
	private void unleash(ServerLevel level, StarState star) {
		star.become(StarStage.BLACK_HOLE);
		HoleFight fight = experiment.start();
		star.set(experiment.mass() * Experiment.KEPT, FIGHT_KELVIN, fight.grip());
		star.enter(StarPhase.STRUGGLING);
		pause = 0;
		sound(level, ModSounds.STAR_CHOIR, 6, 0.5F);
		tellAround(level, Component.translatable("message.protostar.temper", Component.translatable("temper.protostar." + fight.temper().id())));
		honour(level, "stage_" + StarStage.BLACK_HOLE.id());
		reportNow(level, MachineStatus.HOLE_FIGHTS, (int) Math.round(fight.grip() * 100));
		publish(level, true);
		setChanged();
	}

	/** Whatever those who hold it are doing right now. */
	private HoleFight.Orders listen(ServerLevel level, StarState star, HoleFight fight) {
		orders.clear();
		Laboratory.helms(level, worldPosition, orders);
		HoleFight.Attack hunger = fight.attack(HoleFight.Kind.HUNGER);
		if (hunger != null && clock % 4 == 0) {
			orders.bites = Laboratory.bites(level, this);
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if (fight.slag(side) > 1 && (clock + side) % 4 == 0 && !Laboratory.hasSlag(level, worldPosition, side)) {
				orders.cleared |= 1 << side;
			}
		}
		DomeCoreBlockEntity dome = dome(level);
		orders.standing = dome == null ? 0 : dome.standing(level.getGameTime());
		wantedField = StarBalance.fieldWanted(StarStage.BLACK_HOLE, star.mass(), 0, false) * modifiers.energyUse() * ProtostarConfig.get().energyCost();
		long asked = Math.max(1, (long) Math.ceil(wantedField));
		used = (int) energy.consume(asked);
		used += dome == null ? 0 : (int) dome.lend(asked - used);
		orders.energy = (double) used / asked;
		return orders;
	}

	private void struggle(ServerLevel level, StarState star) {
		HoleFight fight = experiment == null ? null : experiment.fight();
		if (fight == null) {
			star.enter(StarPhase.BURNING);
			return;
		}
		wakeDome(level);
		boolean frozen = !attended(level);
		if (frozen) {
			// Nobody is there: it waits for them, and gives them five seconds.
			pause = COME_BACK;
		} else if (pause > 0) {
			pause--;
		} else {
			star.setAge(star.age() + 1);
			boolean told = false;
			for (HoleFight.Event event : fight.tick(listen(level, star, fight))) {
				happen(level, star, fight, event);
				told = true;
			}
			if (this.star != star || star.phase() != StarPhase.STRUGGLING) {
				return;
			}
			star.set(star.mass(), FIGHT_KELVIN, fight.grip());
			if (told) {
				Laboratory.tell(level, FightView.fighting(worldPosition, experiment, fight, orders.pushes, false));
			}
			markUnsaved();
		}
		if (clock % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.fighting(worldPosition, experiment, fight, orders.pushes, frozen || pause > 0));
		}
		StarEater.tick(level, this, star.phase());
		report(MachineStatus.HOLE_FIGHTS, (int) Math.round(fight.grip() * 100));
	}

	private Component towards(int side) {
		return Component.translatable("towards.protostar." + Math.floorMod(side, DomeShape.SIDES));
	}

	/** Half way up a rib, where one hears it from. */
	private Vec3 rib(int side) {
		return DomeShape.middle(worldPosition).add(DomeShape.at(DomeShape.angle(side), 46, DomeShape.CANNON_HEIGHT));
	}

	private void happen(ServerLevel level, StarState star, HoleFight fight, HoleFight.Event event) {
		int side = Math.max(0, event.side());
		switch (event.what()) {
			case ANNOUNCED -> {
				switch (event.kind()) {
					case DRIFT -> Laboratory.sound(level, rib(side), ModSounds.HOLE_LUNGES, 7, 1.3F);
					case HUNGER -> Laboratory.sound(level, middle(), ModSounds.HOLE_STARVES, 7, 1);
					case SLAG -> {
						Laboratory.throwSlag(level, worldPosition, side, middle());
						Laboratory.sound(level, middle(), ModSounds.STAR_FAILED, 6, 0.7F);
					}
					case WAVE -> Laboratory.sound(level, middle(), ModSounds.HOLE_TIGHTENS, 8, 1);
				}
			}
			case STRUCK -> {
				switch (event.kind()) {
					case DRIFT -> Laboratory.sound(level, rib(side), ModSounds.HOLE_LUNGES, 8, 0.8F);
					case HUNGER -> Laboratory.sound(level, middle(), ModSounds.HOLE_STARVES, 8, 0.7F);
					case SLAG -> Laboratory.landSlag(level, worldPosition, side);
					case WAVE -> {
						Laboratory.sound(level, middle(), ModSounds.HOLE_STRIKES, 9, 0.8F);
						if (Laboratory.strike(level, worldPosition, middle())) {
							fight.thrown();
						}
					}
				}
			}
			case ANSWERED -> sound(level, event.kind() == HoleFight.Kind.HUNGER ? ModSounds.STAR_GULP : ModSounds.LOCK_CLOSES, 5, 1.3F);
			case OVERHEATED -> Laboratory.sound(level, rib(side), ModSounds.CANNON_BURNS, 6, 0.8F);
			case BLINDED -> Laboratory.sound(level, rib(side), ModSounds.DOME_SLEEPS, 6, 1.2F);
			case RIB_TORN -> {
				Laboratory.tear(level, this, side);
				tellAround(level, Component.translatable("message.protostar.fight.torn"));
			}
			case LOCK_OPENS -> tellAround(level, Component.translatable("message.protostar.fight.lock"));
			case LOCKED -> {
				tellAround(level, Component.translatable("message.protostar.fight.locked", event.side() + 1, HoleFight.WAVES));
				sound(level, ModSounds.LOCK_CLOSES, 8, 0.8F + 0.15F * event.side());
				honour(level, "hole_lock");
			}
			case LOCK_MISSED -> {
				tellAround(level, Component.translatable("message.protostar.fight.lock_missed"));
				sound(level, ModSounds.STAR_FAILED, 5, 0.7F);
			}
			case WAVE_STARTS -> {
			}
			case WON -> tamed(level, star, fight);
			case LOST -> loose(level, star, fight);
		}
	}

	/** Eight beams meet, and it is held for good, or nearly. */
	private void tamed(ServerLevel level, StarState star, HoleFight fight) {
		experiment = null;
		star.set(star.mass(), StarBalance.HOLE_BIRTH_KELVIN, fight.grip());
		star.enter(StarPhase.BURNING);
		star.setAge(BIRTH_HONOURS);
		star.feast();
		StarIndex.tell(level, new StarPayloads.Ate(worldPosition, StarFood.Show.NOVA, new Vec3(0, 1, 0)));
		sound(level, ModSounds.STAR_CHOIR, 8, 0.7F);
		tellAround(level, Component.translatable("message.protostar.fight.won"));
		honour(level, "hole_tamed");
		Laboratory.sweep(level, worldPosition);
		Laboratory.tell(level, FightView.over(worldPosition));
		openDome(level);
		reportNow(level, MachineStatus.STAR_BURNING, MachineStatus.burning(star));
		publish(level, true);
		setChanged();
	}

	/** It has slipped out of their hands. Whoever fought it knows why. */
	private void loose(ServerLevel level, StarState star, HoleFight fight) {
		star.set(star.mass(), FIGHT_KELVIN, 0);
		tellAround(level, Component.translatable("message.protostar.fight.lost", Component.translatable("message.protostar.fight.cause." + fight.worst().id())));
		if (!ProtostarConfig.get().starAccidents()) {
			Laboratory.sweep(level, worldPosition);
			openDome(level);
			goOut(level);
			return;
		}
		star.enter(StarPhase.ALARM);
		StarAccident.prepare(level);
		reportNow(level, MachineStatus.STAR_ALARM, StarBalance.ALARM_TICKS / 20);
		publish(level, true);
		setChanged();
	}

	/** The alarm rings, and somebody still holds the helm: with the hole in the middle, the grip comes back. */
	private void lastChance(ServerLevel level, StarState star, HoleFight fight) {
		wakeDome(level);
		star.setAge(star.age() + 1);
		if (attended(level)) {
			fight.rescue(listen(level, star, fight));
			star.set(star.mass(), FIGHT_KELVIN, fight.grip());
		}
		if (clock % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.fighting(worldPosition, experiment, fight, orders.pushes, false));
		}
		StarEater.tick(level, this, star.phase());
		if (star.stability() >= StarBalance.RESCUED) {
			fight.resume();
			star.enter(StarPhase.STRUGGLING);
			sound(level, ModSounds.STAR_CHOIR, 4, 1);
			tellAround(level, Component.translatable("message.protostar.fight.caught"));
			publish(level, true);
			return;
		}
		markUnsaved();
		alarm(level, star);
	}

	// ---- Once it is held

	/** A heavy hole tries again, now and then. Announced long before, always towards one rib. */
	private void jolt(ServerLevel level, StarState star, @Nullable DomeCoreBlockEntity dome) {
		boolean hard = ProtostarConfig.get().hard();
		if (dome == null || dome.grip() <= 0 || star.phase() != StarPhase.BURNING || star.stage() != StarStage.BLACK_HOLE || star.quasar().lit() || star.mass() <= (hard ? 70 : 90) || !watched(level)) {
			if (joltAge >= 0) {
				joltAge = -1;
				Laboratory.tell(level, FightView.over(worldPosition));
			}
			return;
		}
		if (joltAge < 0) {
			if (++joltWait < (hard ? 6 : 10) * 60 * 20) {
				return;
			}
			joltWait = 0;
			joltAge = 0;
			joltHeld = 0;
			joltSide = level.getRandom().nextInt(DomeShape.SIDES);
			tellAround(level, Component.translatable("message.protostar.jolt", towards(joltSide), JOLT_WARNING / 20));
			Laboratory.sound(level, rib(joltSide), ModSounds.HOLE_LUNGES, 7, 1.2F);
		}
		joltAge++;
		Laboratory.helms(level, worldPosition, orders.clear());
		joltHeld += joltAge > JOLT_WARNING - 40 && orders.pushes[joltSide] > 0 ? 1 : 0;
		if (joltAge % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.jolting(worldPosition, joltSide, joltAge, orders.pushes));
		}
		if (joltAge == JOLT_WARNING) {
			Laboratory.sound(level, rib(joltSide), ModSounds.HOLE_LUNGES, 8, 0.8F);
		}
		boolean held = joltHeld >= JOLT_HOLD;
		if (held || joltAge >= JOLT_WARNING + JOLT_TICKS) {
			joltAge = -1;
			Laboratory.tell(level, FightView.over(worldPosition));
			if (held) {
				sound(level, ModSounds.LOCK_CLOSES, 5, 1.2F);
				tellAround(level, Component.translatable("message.protostar.jolt_held"));
			} else {
				star.eat(new StarState.Meal(0, 0, -JOLT_COST));
				Laboratory.sound(level, rib(joltSide), ModSounds.HOLE_STRIKES, 8, 0.9F);
				tellAround(level, Component.translatable("message.protostar.jolt_missed"));
			}
		}
	}

	/** For the commands and the tests: the next jolt is announced now. */
	public void joltNow() {
		joltWait = Integer.MAX_VALUE / 2;
	}

	/** The rib that a held hole is about to jump at, or -1. */
	public int joltSide() {
		return joltAge < 0 ? -1 : joltSide;
	}

	// ---- The quasar

	/** Whether the dome and the hole can take it. */
	private static boolean mayLight(StarState star, @Nullable DomeCoreBlockEntity dome) {
		return dome != null && dome.grip() >= 1 && star.mass() >= Quasar.LEAST_MASS && star.stability() >= Quasar.LEAST_STABILITY;
	}

	/** What the hole was given, and what that lights. */
	private void gorge(ServerLevel level, StarState star, @Nullable DomeCoreBlockEntity dome, double hydrogen) {
		Quasar quasar = star.quasar();
		if (star.stage() != StarStage.BLACK_HOLE || star.phase() != StarPhase.BURNING) {
			if (quasar.burning()) {
				Laboratory.tell(level, FightView.over(worldPosition));
			}
			quasar.calm();
			return;
		}
		switch (quasar.tick(star.mass(), StarBalance.worth(hydrogen), mayLight(star, dome), attended(level))) {
			case NONE -> {
			}
			case GORGING -> {
				tellAround(level, Component.translatable("message.protostar.quasar.gorging", Quasar.GORGING / 20));
				Laboratory.sound(level, middle(), ModSounds.STAR_RISING, 7, 0.7F);
			}
			case OMEN -> {
				tellAround(level, Component.translatable("message.protostar.quasar.omen"));
				Laboratory.sound(level, middle(), ModSounds.QUASAR_OMEN, 9, 1);
				publish(level, true);
				Audience.invite(level, worldPosition, "quasar", QUASAR_FILM, DomeShape.WIDE + 40);
			}
			case LIT -> {
				StarAccident.prepare(level);
				quasar.steer(new Precession(level.getRandom().nextInt(), star.mass(), ProtostarConfig.get().hard() ? Precession.Rules.HARD : Precession.Rules.NORMAL));
				tellAround(level, Component.translatable("message.protostar.quasar.lit"));
				sound(level, ModSounds.QUASAR_LIT, 14, 1);
				sound(level, ModSounds.STAR_JET, 10, 0.6F);
				publish(level, true);
			}
			case BROKEN -> {
				tellAround(level, Component.translatable("message.protostar.quasar.broken"));
				sound(level, ModSounds.STAR_FAILED, 5, 0.8F);
				publish(level, true);
			}
			case OUT -> {
				Laboratory.tell(level, FightView.over(worldPosition));
				tellAround(level, Component.translatable("message.protostar.quasar.out"));
				sound(level, ModSounds.QUASAR_OUT, 8, 1);
				publish(level, true);
			}
		}
		if (quasar.stage() == Quasar.Stage.OMEN) {
			Laboratory.lift(level, worldPosition);
		}
		if (quasar.burning() && dome != null) {
			dome.drink((long) Math.max(0, light() - taken));
		}
		if (quasar.burning()) {
			quasar.remember((int) light());
			reward(level, quasar.age());
		}
		taken = 0;
		if (quasar.axis() != null) {
			steer(level, star, dome, quasar.axis());
		}
	}

	/** What each minute is worth, and what goes into the upper jet. */
	private void reward(ServerLevel level, int age) {
		if (star != null && star.quasar().axis() != null) {
			Laboratory.ride(level, middle(), Precession.up(star.quasar().axis()));
		}
		if (age == 20) {
			honour(level, "quasar_lit");
		}
		if (age % QUASAR_MINUTE != 0 || age == 0) {
			return;
		}
		QuasarShards.launch(level, worldPosition);
		tellAround(level, Component.translatable("message.protostar.quasar.shard", age / QUASAR_MINUTE));
		honour(level, "quasar_minute");
		if (age / QUASAR_MINUTE >= 5) {
			honour(level, "quasar_five");
		}
	}

	/** Its axis turns like a top, and somebody holds the helm, or not. */
	private void steer(ServerLevel level, StarState star, @Nullable DomeCoreBlockEntity dome, Precession axis) {
		wakeDome(level);
		Laboratory.helms(level, worldPosition, orders.clear());
		orders.standing = dome == null || !dome.lit() ? 0 : dome.standing(level.getGameTime());
		// Everybody has the time to look at it first, and to come back from the film.
		for (Precession.Event event : axis.tick(orders, star.quasar().fed() && star.quasar().age() > QUASAR_CALM)) {
			int side = Math.max(0, event.side());
			switch (event.what()) {
				case LICKS -> {
					tellAround(level, Component.translatable("message.protostar.quasar.licks", towards(side)));
					Laboratory.sound(level, rib(side), ModSounds.DOME_ARMED, 8, 1.4F);
				}
				case OVERHEATED -> Laboratory.sound(level, rib(side), ModSounds.CANNON_BURNS, 6, 0.8F);
				case CUT -> {
					Laboratory.sound(level, rib(side), ModSounds.QUASAR_CUTS, 9, 1);
					if (event.side() >= 0) {
						Laboratory.tear(level, this, side);
					}
					tellAround(level, Component.translatable("message.protostar.quasar.cut", axis.cut(), Precession.MOST_CUT));
				}
				case FALLS -> {
					jetFalls(level, star, axis.bearing());
					return;
				}
			}
		}
		if (axis.licking() % StarTicket.RENEWAL == 1) {
			// The land around may be needed soon.
			keepAwake(level);
		}
		if (axis.licking() > 0 && axis.licking() % 20 == 0) {
			Laboratory.sound(level, rib(axis.side()), ModSounds.DOME_ARMED, 6, 1.4F);
		}
		if (clock % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.leaning(worldPosition, axis, orders.pushes, star.quasar().fed()));
		}
	}

	/** Nothing holds the jet any more: it cuts the land, and the hole is loose. The alarm starts right after, whole. */
	private void jetFalls(ServerLevel level, StarState star, double bearing) {
		star.quasar().calm();
		Laboratory.tell(level, FightView.over(worldPosition));
		if (!ProtostarConfig.get().starAccidents()) {
			// In a world without accidents, it only goes out.
			tellAround(level, Component.translatable("message.protostar.quasar.out"));
			publish(level, true);
			return;
		}
		double reach = danger(StarFury.of(star.stage(), star.radius()));
		if (reach > 0) {
			StarAccident.trench(level, worldPosition, bearing, reach, star.seed(), (int) (middle().y - worldPosition.getY()));
		}
		sound(level, ModSounds.STAR_JET, 12, 0.5F);
		tornLoose = true;
		star.set(star.mass(), star.kelvin(), 0);
	}

	/** The last chance: what its ring does is not enough, only a helm held straight up brings it back. A purge always does. */
	private void catchIt(ServerLevel level, StarState star, double before) {
		if (star.phase() != StarPhase.ALARM) {
			tornLoose = false;
			Laboratory.tell(level, FightView.over(worldPosition));
			return;
		}
		wakeDome(level);
		Laboratory.helms(level, worldPosition, orders.clear());
		double step = StarBalance.RESCUED / LAST_HOLD;
		star.set(star.mass(), star.kelvin(), Math.clamp(before + (orders.raised > 0 ? step : -step / 2), 0, 1));
		int strike = -1;
		for (int at : LAST_STRIKES) {
			strike = strike < 0 && at >= star.age() ? at - star.age() : strike;
			if (star.age() == at - HoleFight.Kind.WAVE.warning()) {
				Laboratory.sound(level, middle(), ModSounds.HOLE_TIGHTENS, 8, 1);
			} else if (star.age() == at) {
				Laboratory.sound(level, middle(), ModSounds.HOLE_STRIKES, 9, 0.8F);
				Laboratory.strike(level, worldPosition, middle());
			}
		}
		if (clock % FIGHT_SYNC == 0) {
			Laboratory.tell(level, FightView.lastChance(worldPosition, star.age(), star.stability() / StarBalance.RESCUED, strike));
		}
	}

	/** Says what is going on with the appetite of the hole. @return whether there is something to say */
	public boolean sayQuasar(BiConsumer<MachineStatus, Integer> report) {
		if (star == null || star.stage() != StarStage.BLACK_HOLE || star.phase() != StarPhase.BURNING) {
			return false;
		}
		Quasar quasar = star.quasar();
		if (quasar.axis() != null && quasar.fed() && quasar.axis().angle() >= LEANING) {
			report.accept(MachineStatus.QUASAR_LEANS, quasar.axis().side());
		} else if (quasar.burning()) {
			report.accept(quasar.outIn() >= 0 ? MachineStatus.QUASAR_FADES : MachineStatus.QUASAR_BURNS, quasar.outIn() >= 0 ? seconds(quasar.outIn()) : (int) light());
		} else if (quasar.lit()) {
			report.accept(MachineStatus.QUASAR_OMEN, seconds(quasar.litIn()));
		} else if (quasar.appetite() >= 1 && star.mass() < Quasar.LEAST_MASS) {
			report.accept(MachineStatus.QUASAR_TOO_LIGHT, (int) star.mass());
		} else if (quasar.appetite() >= 1 && star.stability() < Quasar.LEAST_STABILITY) {
			report.accept(MachineStatus.QUASAR_TOO_NERVOUS, (int) (star.stability() * 100));
		} else if (quasar.gorgedIn() >= 0) {
			report.accept(MachineStatus.QUASAR_SOON, seconds(quasar.gorgedIn()));
		} else if (quasar.appetite() >= PECKISH) {
			report.accept(MachineStatus.HOLE_APPETITE, (int) (100 * Math.min(1, quasar.appetite())));
		} else {
			return false;
		}
		return true;
	}

	/** For the commands and the tests: a hole that could be lit, and that is fed by itself for some ticks. @return whether it is one */
	public boolean gorgeNow(ServerLevel level, int ticks) {
		if (star == null || star.stage() != StarStage.BLACK_HOLE || star.phase() != StarPhase.BURNING) {
			return false;
		}
		star.set(Math.max(star.mass(), Quasar.LEAST_MASS), star.kelvin(), Math.max(star.stability(), 0.9));
		star.quasar().serve(ticks);
		return true;
	}

	public @Nullable Experiment experiment() {
		return experiment;
	}

	/** For the commands and the tests: the heart falls in, whatever the console says. */
	public boolean dareNow(ServerLevel level) {
		if (star == null || star.stage() != StarStage.BLUE_GIANT || star.phase() != StarPhase.BURNING) {
			return false;
		}
		dare(level, star);
		return true;
	}

	/** The whole ball that the heaviest giant would fill, or the flat place that the disc of a hole sweeps. */
	private @Nullable Component noRoom(ServerLevel level, StarStage stage) {
		BlockPos middle = worldPosition.above((int) StarBalance.height(stage, StarBalance.MOST_MASS));
		boolean flat = stage == StarStage.BLACK_HOLE;
		int room = flat ? StarBalance.HOLE_ROOM : StarBalance.GIANT_ROOM;
		int high = flat ? StarBalance.HOLE_ROOM_HIGH : room;
		if (middle.getY() + high > level.getMaxY()) {
			return Component.translatable("message.protostar.seed_low", middle.getY() + high - level.getMaxY());
		}
		int blocked = 0;
		BlockPos first = null;
		// Hundreds of thousands of places, nearly all of them in sections where there is nothing at all.
		SectionPos from = SectionPos.of(middle.offset(-room, -high, -room));
		SectionPos to = SectionPos.of(middle.offset(room, high, room));
		for (int x = from.x(); x <= to.x(); x++) {
			for (int z = from.z(); z <= to.z(); z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				for (int y = Math.max(from.y(), level.getMinSectionY()); chunk != null && y <= Math.min(to.y(), level.getMaxSectionY()); y++) {
					LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(y));
					if (section.hasOnlyAir()) {
						continue;
					}
					for (BlockPos pos : BlockPos.betweenClosed(SectionPos.of(x, y, z).origin(), SectionPos.of(x, y, z).origin().offset(15, 15, 15))) {
						if (Math.abs(pos.getY() - middle.getY()) <= high && pos.distSqr(flat ? middle.atY(pos.getY()) : middle) <= room * room
								&& isInTheWay(section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15))) {
							blocked++;
							first = first == null ? pos.immutable() : first;
						}
					}
				}
			}
		}
		return first == null ? null : Component.translatable("message.protostar.seed_blocked", blocked, first.getX() + " " + first.getY() + " " + first.getZ());
	}

	/** The walkways of a dome were laid by somebody who knew how big a star gets. */
	private static boolean isInTheWay(BlockState state) {
		return !state.isAir() && !state.is(ModBlocks.WALKWAY);
	}

	/** Nothing can go wrong during these seconds: its stability waits, and the ring stays awake. */
	private void turn(ServerLevel level, StarState star) {
		star.setAge(star.age() + 1);
		if (clock % StarTicket.RENEWAL == 0) {
			StarTicket.renew(level, worldPosition);
		}
		markUnsaved();
		int turning = StarBalance.turningTicks(star.next());
		report(MachineStatus.TURNING, seconds(turning - star.age()));
		if (experiment != null && star.next() == StarStage.BLACK_HOLE && star.age() == StarBalance.HOLE_REVEAL && reveal(level, star)) {
			return;
		}
		if (star.age() < turning) {
			return;
		}
		if (experiment != null && star.next() == StarStage.BLACK_HOLE) {
			unleash(level, star);
			return;
		}
		StarStage stage = star.next();
		star.become(stage);
		star.enter(StarPhase.BURNING);
		// It was lit long ago: only its age as something new is counted from here.
		star.setAge(BIRTH_HONOURS);
		missed = 0;
		chord = 0;
		sound(level, ModSounds.STAR_CHOIR, 6, stage == StarStage.PULSAR ? 1.4F : 0.6F);
		tellAround(level, Component.translatable("message.protostar.new_stage", Component.translatable(stage.translationKey())));
		honour(level, "stage_" + stage.id());
		reportNow(level, MachineStatus.STAR_BURNING, MachineStatus.burning(star));
		publish(level, true);
		setChanged();
	}

	// ---- Eruptions

	/** Announced long before, always in one direction, and never when nobody is there to enjoy it. */
	private void erupt(ServerLevel level, StarState star) {
		if (star.phase() != StarPhase.BURNING) {
			if (star.eruptAge() >= 0) {
				star.calmDown();
			}
			pendingDrops = 0;
			return;
		}
		if (pendingDrops > 0 && --pendingIn <= 0) {
			pendingIn = PENDING_INTERVAL;
			pendingDrops--;
			throwDrop(level, star, pendingWay, false);
		}
		if (star.stage() != StarStage.BLUE_GIANT) {
			return;
		}
		if (clock % 20 == 0 || star.eruptAge() >= 0) {
			witness = watched(level);
		}
		// Without them, the drops still come from what is thrown in: nothing could be forged otherwise.
		if (witness && ProtostarConfig.get().starEruptions() && star.waitForEruption(level.getRandom())) {
			announce(level, star);
			return;
		}
		int before = star.eruptAge();
		star.erupt();
		int age = star.eruptAge();
		if (before < 0 || age < Eruption.WARNING) {
			return;
		}
		if (age == Eruption.WARNING) {
			tellAround(level, Component.translatable("message.protostar.eruption_now", Component.translatable("direction.protostar." + star.direction())));
			sound(level, ModSounds.STAR_JET, 8, 1);
		}
		if ((age - Eruption.WARNING) % Eruption.DROP_INTERVAL == 0 && age < Eruption.END && witness) {
			star.eat(new StarState.Meal(0, 0, -ERUPTION_STABILITY / Eruption.DROPS));
			throwDrop(level, star, star.direction(), true);
		}
	}

	private void announce(ServerLevel level, StarState star) {
		tellAround(level, Component.translatable("message.protostar.eruption", Eruption.WARNING / 20, Component.translatable("direction.protostar." + star.direction())));
		sound(level, ModSounds.STAR_RISING, 6, 1);
		publish(level, true);
	}

	/** For the commands and the tests: the next one starts now. Returns false when this star never erupts. */
	public boolean eruptNow(ServerLevel level) {
		if (star == null || star.stage() != StarStage.BLUE_GIANT || star.phase() != StarPhase.BURNING) {
			return false;
		}
		star.announce(level.getRandom());
		announce(level, star);
		return true;
	}

	/** Something has just gone off inside: it hiccups, and loses a few drops. */
	public void provoke(ServerLevel level, int drops) {
		// Nothing comes out of a hole, however hard it is shaken.
		if (star != null && star.phase() == StarPhase.BURNING && star.stage() != StarStage.BLACK_HOLE && star.provoke()) {
			pendingDrops = drops;
			pendingIn = PENDING_DELAY;
			pendingWay = level.getRandom().nextInt(Pylons.COUNT);
			setChanged();
		}
	}

	/** @param harvest whether the giant itself is happy to see it picked up */
	private void throwDrop(ServerLevel level, StarState star, int way, boolean harvest) {
		Vec3 from = middle().add(Eruption.mouth(way).scale(star.radius() + 0.6));
		Vec3 landing = Eruption.landing(worldPosition, way, level.getRandom());
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(landing.x), (int) Math.floor(landing.z));
		StarDropEntity drop = StarDropEntity.launch(level, from, Eruption.launch(from, new Vec3(landing.x, ground, landing.z), 0.18 + level.getRandom().nextDouble() * 0.2));
		if (drop != null && harvest) {
			drop.setGiant(worldPosition);
		}
	}

	/** One of its drops was bottled in time: the giant breathes better. */
	public void harvested() {
		if (star != null && star.stage() == StarStage.BLUE_GIANT) {
			star.eat(new StarState.Meal(0, 0, HARVEST_STABILITY));
			setChanged();
		}
	}

	// ---- The beam of a pulsar

	/**
	 * A lens waits for the beam: it counts among those that share it.
	 *
	 * @return the energy that a whole beam would hold for it, or below 0 when there is no beam to wait for
	 */
	public double waitForBeam(ServerLevel level, BlockPos lens) {
		if (star == null || asleep || waiting >= 0 || !star.phase().alight() || star.stage() != StarStage.PULSAR) {
			return -1;
		}
		remember(level, lens);
		return Math.min(StarLensBlockEntity.PULSE, light() * Rhythm.period(star.spin()) / lenses.size());
	}

	/**
	 * The beam has passed over a lens.
	 *
	 * @param energy what it took, before the distance made it weaker
	 */
	public void beamTaken(double energy, boolean inRhythm) {
		if (star != null) {
			caught += energy / Math.max(1, light() * Rhythm.period(star.spin()));
			tuned += inRhythm ? 1 : 0;
		}
	}

	/** The beam points north again: what was lost during the whole turn shakes the star during the next one. */
	private void endTurn(ServerLevel level, StarState star) {
		missed = Math.clamp(1 - caught, 0, 1);
		outOfTune = Math.max(0, lenses.size() - tuned);
		if (lenses.size() >= CHORD_LENSES && outOfTune == 0) {
			chord++;
			honour(level, "chord");
			if (chord % CHORD_TURNS == 0) {
				throwDrop(level, star, level.getRandom().nextInt(Pylons.COUNT), false);
			}
		} else {
			chord = 0;
		}
		caught = 0;
		tuned = 0;
	}

	private void remember(ServerLevel level, BlockPos lens) {
		long now = level.getGameTime();
		lenses.put(lens.immutable(), now);
		if (now % LENS_MEMORY == 0) {
			lenses.values().removeIf(seen -> now - seen > LENS_MEMORY);
		}
	}

	/** Half a millibucket per tick: the odd grain is counted, so that nothing is burnt for free. */
	private boolean burnHelium() {
		heliumRest += (int) Math.round(StarBalance.HELIUM_USE * 2 * MILLIBUCKET);
		long wanted = heliumRest / 2;
		heliumRest %= 2;
		return tanks.get(HELIUM).consume(wanted) == wanted;
	}

	/** Returns whether the alarm has just started, or the star has left. */
	private boolean slipping(ServerLevel level, StarState star) {
		if (star.stability() > 0) {
			return false;
		}
		if (!ProtostarConfig.get().starAccidents()) {
			goOut(level);
			return true;
		}
		honourYoung(level, star);
		star.enter(StarPhase.ALARM);
		StarAccident.prepare(level);
		reportNow(level, MachineStatus.STAR_ALARM, StarBalance.ALARM_TICKS / 20);
		publish(level, true);
		return true;
	}

	private boolean alarm(ServerLevel level, StarState star) {
		if (star.stability() >= StarBalance.RESCUED) {
			star.enter(StarPhase.BURNING);
			if (tornLoose) {
				tornLoose = false;
				Laboratory.tell(level, FightView.over(worldPosition));
			}
			sound(level, ModSounds.STAR_CHOIR, 4, 1);
			tellAround(level, Component.translatable("message.protostar.star_rescued"));
			honour(level, "star_rescued");
			publish(level, true);
			return false;
		}
		if (watched(level)) {
			waiting = -1;
		} else {
			// Nobody could answer: the whole countdown waits for the next witness, and gives nothing in the meantime.
			star.setAge(0);
			waiting = waiting < 0 ? level.getGameTime() : waiting;
		}
		if (star.stage() == StarStage.BLACK_HOLE && star.age() > StarBalance.ALARM_TICKS - ONE_MEAL_AT_A_TIME && Devourer.isBusy(level)) {
			star.setAge(StarBalance.ALARM_TICKS - ONE_MEAL_AT_A_TIME);
		}
		if (star.age() >= StarBalance.ALARM_TICKS) {
			star.enter(StarPhase.COLLAPSING);
			experiment = null;
			Laboratory.tell(level, FightView.over(worldPosition));
			if (dome(level) != null && star.stage() == StarStage.BLACK_HOLE) {
				Audience.invite(level, worldPosition, "escape", ESCAPE_FILM, DomeShape.WIDE + 40);
			}
			keepAwake(level);
			StarAccident.pull(level, worldPosition, danger(StarFury.of(star.stage(), star.radius())));
			reportNow(level, MachineStatus.COLLAPSING, Collapse.TICKS / 20);
			publish(level, true);
			return true;
		}
		report(MachineStatus.STAR_ALARM, seconds(StarBalance.ALARM_TICKS - star.age()));
		return true;
	}

	/** All the land that its end will touch: it comes during the last seconds, and not at the worst moment. */
	private void keepAwake(ServerLevel level) {
		StarTicket.renew(level, worldPosition, danger(StarFury.of(star.stage(), star.radius())));
	}

	private void collapse(ServerLevel level, StarState star) {
		star.setAge(star.age() + 1);
		if (clock % StarTicket.RENEWAL == 0) {
			keepAwake(level);
		}
		report(MachineStatus.COLLAPSING, seconds(Collapse.TICKS - star.age()));
		if (star.stage() == StarStage.BLACK_HOLE && star.age() % TEAR_STEP == 0 && star.age() / TEAR_STEP <= DomeShape.SIDES && star.age() > 0) {
			// One rib after the other, it takes the dome with it.
			Laboratory.tear(level, this, star.age() / TEAR_STEP * 3 % DomeShape.SIDES);
		}
		if (star.age() < Collapse.TICKS) {
			return;
		}
		StarView last = view(level, star);
		endStar(level);
		if (last.stage() == StarStage.BLACK_HOLE) {
			StarAccident.release(level, worldPosition);
			// It does not blow up: it gets loose. If nothing can be written down, it must not eat, and only goes out.
			if (!Devourer.start(level, last)) {
				StarIndex.farewell(level, last, StarPhase.FADING);
			}
			return;
		}
		StarAccident.burst(level, last);
		StarIndex.farewell(level, last, StarPhase.BURST);
	}

	/** No anger, no debris: the light simply goes. */
	private void goOut(ServerLevel level) {
		if (star == null) {
			return;
		}
		honourYoung(level, star);
		StarView last = view(level, star);
		endStar(level);
		StarIndex.farewell(level, last, StarPhase.FADING);
		sound(level, ModSounds.STAR_FAILED, 4, 0.6F);
		tellAround(level, Component.translatable("message.protostar.star_out"));
		honour(level, "star_out");
	}

	/** A star that gets in trouble before its honours was lit all the same. */
	private void honourYoung(ServerLevel level, StarState star) {
		if (star.phase() == StarPhase.BURNING && star.age() < BIRTH_HONOURS) {
			honour(level, "star_lit");
		}
	}

	private void endStar(ServerLevel level) {
		if (experiment != null) {
			experiment = null;
			Laboratory.tell(level, FightView.over(worldPosition));
			Laboratory.sweep(level, worldPosition);
		}
		star = null;
		shown = null;
		tornLoose = false;
		lenses.clear();
		energy.setCapacity(kind().capacity());
		setBurning(level, false);
		dressHeads(level);
		setChanged();
	}

	/** Whether somebody is close enough to fight. Otherwise everything under the dome waits for them. */
	private boolean attended(ServerLevel level) {
		Vec3 here = Vec3.atCenterOf(worldPosition);
		return level.players().stream().anyMatch(player -> !player.isSpectator() && player.position().closerThan(here, WITNESS_RANGE));
	}

	private boolean watched(ServerLevel level) {
		Vec3 here = Vec3.atCenterOf(worldPosition);
		double range = WITNESS_RANGE + (star == null ? 0 : danger(StarFury.of(star.stage(), star.radius())));
		return level.players().stream().anyMatch(player -> !player.isSpectator() && player.position().closerThan(here, range));
	}

	// ---- What the ring shows

	private void setBurning(ServerLevel level, boolean burning) {
		BlockState state = getBlockState();
		if (state.hasProperty(StarAnchorBlock.BURNING) && state.getValue(StarAnchorBlock.BURNING) != burning) {
			level.setBlock(worldPosition, state.setValue(StarAnchorBlock.BURNING, burning), Block.UPDATE_CLIENTS);
		}
	}

	/** The first heads of the round shine, whatever they hold. */
	private void lightHeads(ServerLevel level, int count) {
		for (int pylon = 0; pylon < count; pylon++) {
			BlockPos head = Pylons.head(worldPosition, pylon);
			if (Cluster.isPresent(level, head) && level.getBlockState(head).getBlock() instanceof PylonHeadBlock) {
				setHead(level, head, level.getBlockState(head).getValue(PylonHeadBlock.PRIMED), true);
			}
		}
	}

	/** The heads shine as long as they hold something. Checked again now and then, for those that were replaced. */
	private void dressHeads(ServerLevel level) {
		boolean alight = star != null && star.phase() != StarPhase.IGNITING;
		if (star != null && star.phase() == StarPhase.IGNITING) {
			return;
		}
		int standing = standingPylons();
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			BlockPos head = Pylons.head(worldPosition, pylon);
			if (Cluster.isPresent(level, head) && level.getBlockState(head).getBlock() instanceof PylonHeadBlock) {
				setHead(level, pylon, level.getBlockState(head).getValue(PylonHeadBlock.PRIMED), alight && (standing >> pylon & 1) != 0);
			}
		}
	}

	/** Its anchor is gone: nothing holds anything any more. */
	public static void darkenHeads(ServerLevel level, BlockPos anchor) {
		for (int pylon = 0; pylon < Pylons.COUNT; pylon++) {
			BlockPos head = Pylons.head(anchor, pylon);
			if (Cluster.isPresent(level, head) && level.getBlockState(head).getBlock() instanceof PylonHeadBlock) {
				setHead(level, head, level.getBlockState(head).getValue(PylonHeadBlock.PRIMED), false);
			}
		}
	}

	private void setHead(ServerLevel level, int pylon, boolean primed, boolean lit) {
		setHead(level, Pylons.head(worldPosition, pylon), primed, lit);
	}

	private static void setHead(ServerLevel level, BlockPos head, boolean primed, boolean lit) {
		BlockState state = Cluster.isPresent(level, head) ? level.getBlockState(head) : null;
		if (state == null || !(state.getBlock() instanceof PylonHeadBlock)) {
			return;
		}
		BlockState wanted = state.setValue(PylonHeadBlock.PRIMED, primed).setValue(PylonHeadBlock.LIT, lit);
		if (wanted != state) {
			level.setBlock(head, wanted, Block.UPDATE_CLIENTS);
		}
	}

	private void tellAround(ServerLevel level, Component message) {
		Vec3 here = Vec3.atCenterOf(worldPosition);
		level.players().stream().filter(player -> player.position().closerThan(here, CELEBRATION_RANGE)).forEach(player -> player.sendOverlayMessage(message));
	}

	/** A star is seen from further than any machine: so are its great moments. */
	public void honour(ServerLevel level, String event) {
		honour(level, worldPosition, event);
	}

	public static void honour(ServerLevel level, BlockPos anchor, String event) {
		Vec3 here = Vec3.atCenterOf(anchor);
		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(here, CELEBRATION_RANGE)) {
				ModCriteria.MACHINE_EVENT.trigger(player, event);
			}
		}
	}

	private void sound(ServerLevel level, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume, pitch);
	}

	private static int seconds(int ticks) {
		return Math.max(0, (ticks + 19) / 20);
	}

	// ---- Food

	/** @param from the side where it came in, seen from the middle of the star */
	public void feed(ServerLevel level, StarFood food, int count, Vec3 from) {
		if (star == null || !star.phase().alight()) {
			return;
		}
		star.feast();
		star.eat((star.stage() == StarStage.BLACK_HOLE ? swallowed(food.meal()) : food.meal()).times(count));
		if (food.show() == StarFood.Show.BOOM) {
			provoke(level, 1);
		}
		long now = level.getGameTime();
		if (food.show() != StarFood.Show.PUFF || now - lastMeal > 4) {
			lastMeal = now;
			StarIndex.tell(level, new StarPayloads.Ate(worldPosition, food.show(), from));
		}
		honour(level, "star_fed");
		if (star.stage() == StarStage.BLACK_HOLE) {
			honour(level, "hole_fed");
		}
		if (food.show() == StarFood.Show.CREEPER) {
			honour(level, "creeper_swallowed");
		}
		setChanged();
	}

	/** A hole does not care what it eats: everything makes it heavier. Only what is made to calm a star still soothes it. */
	public static StarState.Meal swallowed(StarState.Meal meal) {
		return new StarState.Meal(Math.max(LEAST_BITE, Math.abs(meal.mass())), Math.max(0, meal.kelvin()), meal.stability() >= SOOTHING ? meal.stability() : 0);
	}

	public void nameStar(ServerLevel level, String name) {
		if (star != null) {
			star.setName(name.length() > StarView.LONGEST_NAME ? name.substring(0, StarView.LONGEST_NAME) : name);
			honour(level, "star_named");
			publish(level, true);
		}
	}

	/** As much as it wants: what the rails of a whole factory bring goes down in one go. */
	private void gorgeFromSlots(ServerLevel level, StarState star) {
		for (int slot = 0; slot < FEEDERS; slot++) {
			ItemStack stack = getItem(slot);
			double room = star.quasar().room(star.mass());
			if (stack.isEmpty() || StarEater.holdsSomething(stack)) {
				continue;
			}
			double worth = StarEater.worth(level, this, stack);
			// What is worth more than it can take waits until it has made some room.
			if (room >= Math.min(worth, LEAST_ROOM)) {
				ItemStack bite = removeItem(slot, (int) Math.clamp(room / worth, 1, MOUTHFUL));
				StarIndex.tell(level, new StarPayloads.Rising(worldPosition, bite.copyWithCount(1)));
				StarEater.swallow(level, this, bite, new Vec3(0, -1, 0));
				return;
			}
		}
	}

	private void feedFromSlots(ServerLevel level) {
		for (int slot = 0; slot < FEEDERS; slot++) {
			ItemStack stack = getItem(slot);
			if (stack.isEmpty() || StarEater.holdsSomething(stack)) {
				continue;
			}
			ItemStack one = removeItem(slot, 1);
			StarIndex.tell(level, new StarPayloads.Rising(worldPosition, one.copy()));
			StarEater.swallow(level, this, one, new Vec3(0, -1, 0));
			return;
		}
	}

	// ---- Light

	/**
	 * What a lens may take this tick. All the lenses together never get more than the star gives: one more only shortens
	 * the share of the others.
	 */
	public double lightFor(ServerLevel level, BlockPos lens, double distance) {
		if (star == null || asleep || waiting >= 0 || !star.phase().alight() || star.stage() == StarStage.PULSAR) {
			return 0;
		}
		remember(level, lens);
		double share = Math.min(star.quasar().burning() ? StarLensBlockEntity.THROUGHPUT : star.stage() == StarStage.BLUE_GIANT || star.stage() == StarStage.BLACK_HOLE ? GREAT_LENS : LENS, light() / lenses.size());
		taken += share;
		return share * reach(distance);
	}

	/** What the distance leaves of the light. */
	public static double reach(double distance) {
		return Math.clamp(1.25 - distance / 80, 0.45, 1);
	}

	/** Every second or so, for those that know nothing of it: what the last turn of the beam was worth. */
	public double missed() {
		return missed;
	}

	public double light() {
		if (star == null || !star.phase().alight()) {
			return 0;
		}
		double quiet = StarBalance.light(star.stage(), star.mass(), star.kelvin(), squeeze, star.spin());
		return (star.quasar().burning() ? Math.max(quiet, Quasar.light(star.mass(), star.quasar().appetite(), squeeze)) : quiet) * ProtostarConfig.get().generatorOutput();
	}

	// ---- Controls

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player, (float) INTERFACE_RANGE);
	}

	@Override
	public boolean pressButton(ServerPlayer player, int button) {
		ServerLevel level = player.level();
		if (asleep) {
			player.sendOverlayMessage(MachineStatus.STAR_ASLEEP.hint(0));
			return false;
		}
		if (button == IGNITE_BUTTON) {
			return pressIgnite(level, player);
		}
		if (button == VENT_BUTTON) {
			return vent(level);
		}
		if (button == HELIUM_BUTTON) {
			helium = !helium;
			click(level, helium ? 1.2F : 0.9F);
			return true;
		}
		if (button >= VALVE_BUTTONS && button <= VALVE_BUTTONS + StarBalance.NOTCHES) {
			setValve(button - VALVE_BUTTONS);
			click(level, 0.8F + 0.1F * valve);
			return true;
		}
		if (button >= SQUEEZE_BUTTONS && button <= SQUEEZE_BUTTONS + StarBalance.NOTCHES) {
			setSqueeze(button - SQUEEZE_BUTTONS);
			click(level, 0.7F + 0.12F * squeeze);
			return true;
		}
		return false;
	}

	private boolean pressIgnite(ServerLevel level, ServerPlayer player) {
		if (star != null && star.phase() == StarPhase.IGNITING) {
			fail(level, null);
			return true;
		}
		if (star != null || retry > 0) {
			return false;
		}
		Obstacle obstacle = start(level);
		if (obstacle != null) {
			player.sendOverlayMessage(obstacle.reason.text(obstacle.value));
		}
		return obstacle == null;
	}

	/** Lets a quarter of the star go. It always works, even in the last second of the alarm. */
	public boolean vent(ServerLevel level) {
		if (star == null || !star.phase().alight() || star.phase() == StarPhase.SQUEEZING || star.phase() == StarPhase.STRUGGLING) {
			return false;
		}
		star.vent();
		if (experiment != null && experiment.fight() != null) {
			// It gets its breath back, and so do they.
			experiment.fight().setGrip(VENTED_GRIP);
		}
		sound(level, ModSounds.PURGE, 4, 0.6F);
		StarIndex.tell(level, new StarPayloads.Ate(worldPosition, StarFood.Show.STEAM, new Vec3(0, 1, 0)));
		honour(level, "star_vented");
		setChanged();
		return true;
	}

	private void click(ServerLevel level, float pitch) {
		sound(level, ModSounds.LEVER, 0.8F, pitch);
		setChanged();
	}

	public void setValve(int position) {
		valve = Math.clamp(position, 0, StarBalance.NOTCHES);
	}

	public void setSqueeze(int position) {
		squeeze = Math.clamp(position, 0, StarBalance.NOTCHES);
	}

	public void setHelium(boolean open) {
		helium = open;
	}

	public @Nullable StarState star() {
		return star;
	}

	public boolean asleep() {
		return asleep;
	}

	/** For the commands and the tests: the same as the button. Returns the reason why it did not start, or null. */
	public @Nullable Component light(ServerLevel level) {
		if (star != null) {
			return Component.translatable("commands.protostar.star_already");
		}
		Obstacle obstacle = start(level);
		return obstacle == null ? null : obstacle.reason.text(obstacle.value);
	}

	/** For the tests: a young star at once, without paying for it. */
	public StarState bear(ServerLevel level) {
		star = StarState.igniting(level.getRandom().nextInt());
		star.enter(StarPhase.BURNING);
		setBurning(level, true);
		setChanged();
		return star;
	}

	/** For the commands: out, without a noise. */
	public void extinguish(ServerLevel level) {
		if (star != null && star.phase() == StarPhase.IGNITING) {
			fail(level, null);
		} else {
			StarAccident.release(level, worldPosition);
			goOut(level);
		}
	}

	/** For the commands and the tests: fills everything that the ignition needs. */
	public void fillUp() {
		energy.setAmount(kind().capacity());
		tanks.get(HYDROGEN).setContent(new MachineTank.Content(FluidVariant.of(ModFluids.HYDROGEN), 64 * FluidConstants.BUCKET));
		tanks.get(HELIUM).setContent(new MachineTank.Content(FluidVariant.of(ModFluids.HELIUM), 8 * FluidConstants.BUCKET));
		setChanged();
	}

	// ---- What is shown and saved

	@Override
	public Component getDisplayName() {
		return star != null && !star.name().isEmpty() ? Component.literal(star.name()) : Component.translatable("container.protostar.star_anchor");
	}

	/** It eats everything, except what holds something: that must be emptied first. */
	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return !StarEater.holdsSomething(stack);
	}

	@Override
	protected float intensity() {
		return star != null ? 1 : Math.min(1, (float) energy.amount() / IGNITION_ENERGY);
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return -used;
	}

	@Override
	public int comparatorSignal() {
		return star == null || !star.phase().alight() ? 0 : 1 + (int) (star.stability() * 14);
	}

	/** A pulsar only loses weight: nothing holds it but what it is fed. */
	private int settledMass() {
		if (star != null && star.stage() == StarStage.BLACK_HOLE) {
			return valve > 0 ? (int) StarBalance.MOST_MASS : (int) star.mass();
		}
		return star != null && star.stage() == StarStage.PULSAR ? 0 : (int) StarBalance.settledMass(valve);
	}

	@Override
	protected int[] dials() {
		boolean lit = star != null;
		return new int[] {lit ? star.phase().ordinal() + 1 : 0, lit ? star.age() / 10 * 10 : 0, lit ? (int) Math.round(star.mass() * 10) : 0, lit ? (int) Math.round(star.kelvin() / 10) * 10 : 0,
				lit ? (int) Math.round(star.stability() * 1_000) : 0, valve, squeeze, helium ? 1 : 0, settledMass(),
				lit ? (int) Math.round(StarBalance.settledKelvin(star.stage(), star.mass(), squeeze, helium && tanks.get(HELIUM).amount > 0,
						tanks.get(HYDROGEN).amount > 0 ? StarBalance.hydrogenUse(star.stage(), valve) : 0) / 10) * 10 : 0,
				lit ? (int) Math.ceil(wantedField) : 0, (int) light(), ampoules, lit ? star.stage().ordinal() : 0,
				(int) Math.min(1_000, energy.amount() * 1_000 / IGNITION_ENERGY), (int) Math.min(1_000, tanks.get(HYDROGEN).amount * 1_000 / (IGNITION_HYDROGEN * FluidConstants.BUCKET)),
				(int) Math.min(1_000, tanks.get(HELIUM).amount * 1_000 / (IGNITION_HELIUM * FluidConstants.BUCKET)),
				worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
				// Before the ignition, what the newborn star would do.
				(int) Math.ceil(danger(lit ? StarFury.of(star.stage(), star.radius()) : StarFury.of(StarStage.PROTOSTAR, StarBalance.radius(StarBalance.BIRTH_MASS))))};
	}

	/** The settings travel with the anchor. The star does not: it stays in the sky, or it goes. */
	@Override
	protected float[] saveWork() {
		return new float[] {valve - 1, squeeze, helium ? 1 : 0};
	}

	@Override
	protected void loadWork(float[] work) {
		setValve(Math.round(work[0]) + 1);
		setSqueeze(Math.round(work[1]));
		helium = work[2] > 0.5F;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("whole", knownWhole);
		output.storeNullable("star", StarState.CODEC, star);
		output.storeNullable("experiment", Experiment.CODEC, experiment);
		if (tornLoose) {
			output.putBoolean("torn_loose", true);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		knownWhole = input.getBooleanOr("whole", false);
		whole = false;
		star = input.read("star", StarState.CODEC).orElse(null);
		experiment = star == null ? null : input.read("experiment", Experiment.CODEC).orElse(null);
		tornLoose = star != null && input.getBooleanOr("torn_loose", false);
	}

	/** Whatever happens to it, the blocks that were flying are shown again where they really are. */
	@Override
	public void setRemoved() {
		if (level instanceof ServerLevel serverLevel && star != null && star.phase() == StarPhase.COLLAPSING) {
			StarAccident.release(serverLevel, worldPosition);
		}
		super.setRemoved();
	}
}
