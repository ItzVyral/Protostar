package fr.vyral.protostar.dome;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.cinema.Audience;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.StructureCheck;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlockEntities;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The console of the dome: it unfolds the ribs that its feet hold, lays the walkways, moves the shutters, and lends what it has in
 * reserve to the anchor right below it.
 */
public final class DomeCoreBlockEntity extends MachineBlockEntity implements MultiblockCore {
	public static final int SHUTTERS_BUTTON = 0;
	public static final int ARM_BUTTON = 1;
	/** How long it stays armed, in ticks. */
	public static final int ARMED = 1_200;
	/** What it must have in reserve to dare. */
	public static final double LEAST_RESERVE = 0.5;

	/** What the interface shows besides the usual. The two first ones have one bit for each side. */
	public static final int DIAL_RIBS = 0;
	public static final int DIAL_CANNONS = 1;
	public static final int DIAL_CLOSING = 2;
	public static final int DIAL_SHUT = 3;
	public static final int DIAL_USED = 4;
	/** 0 when nothing hangs above, otherwise the stage and one more. */
	public static final int DIAL_STAGE = 5;
	public static final int DIAL_MASS = 6;
	public static final int DIAL_STABILITY = 7;
	/** How much of the ribs has unfolded, out of a thousand. */
	public static final int DIAL_UNFOLDED = 8;
	/** Where it stands, on three dials: the interface looks for its star in the sky. */
	public static final int DIAL_PLACE = 9;
	/** The chance of a black hole, out of a thousand, or 0 when nothing can be tried. */
	public static final int DIAL_CHANCE = 12;
	/** What it would destroy if it escaped, in blocks. */
	public static final int DIAL_ZONE = 13;
	/** Ticks before it is not armed any more. */
	public static final int DIAL_ARMED = 14;
	/** Under a hole that it holds: one more than its appetite, out of a hundred. Otherwise 0. */
	public static final int DIAL_APPETITE = 15;
	/** What each side gives in a tick, at most, while the jet of a quasar falls on it. What the dome needs for itself stays. */
	private static final long OUTFLOW = 102_400;

	private static final double INTERFACE_RANGE = 20;
	/** What the lights take, and what the ribs take for each point of field that the star wants, per tick. */
	private static final double LIGHTS = 40;
	private static final double PART_OF_FIELD = 0.6;
	/** Walkways laid in one tick around a rib, then looked at in one tick once they are all there. */
	private static final int LAID = 7;
	private static final int CHECKED = 3;
	private static final int DRESS_INTERVAL = 10;
	/** How long the cinematic of the dome lasts, in ticks, and who is close enough to see it. */
	private static final int FILM = 320;
	private static final double FILM_RANGE = 90;
	/** How far its great noises are heard. */
	private static final float LOUD = 7;

	private final StructureCheck check;
	private boolean whole;
	private boolean knownWhole;
	private boolean asleep = true;
	private int clock;
	private final long[] ribs = new long[DomeShape.SIDES];
	private final long[] cannons = new long[DomeShape.SIDES];
	/** The next walkway to look at around each rib, and whether they were all looked at once. */
	private final int[] next = new int[DomeShape.SIDES];
	private final boolean[] laid = new boolean[DomeShape.SIDES];
	private boolean closing;
	private long since = Long.MIN_VALUE / 4;
	private boolean lit;
	private boolean filmSoon;
	private int armed;
	private int used;
	/** What the jet of a quasar gave during the last tick. */
	private long drunk;
	private boolean pours;
	private @Nullable DomeView shown;

	public DomeCoreBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.DOME_CORE, MachineKind.DOME_CORE, pos, state);
		check = new StructureCheck(DomeBlueprint.PLAN, pos);
		Arrays.fill(ribs, DomeView.NONE);
		Arrays.fill(cannons, DomeView.NONE);
	}

	// ---- Structure

	@Override
	public Blueprint blueprint() {
		return DomeBlueprint.PLAN;
	}

	@Override
	public boolean isWhole() {
		if (level != null && level.isClientSide()) {
			return visual().status() != MachineStatus.INCOMPLETE && visual().status() != MachineStatus.WAITING_INPUT;
		}
		return whole || asleep && knownWhole;
	}

	@Override
	public void partChanged(ServerLevel level, BlockPos pos) {
		if (check.look(level, pos)) {
			applyStructure(level);
		}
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
		if (complete && !knownWhole) {
			sound(level, worldPosition, ModSounds.CHAMBER_CLOSED, 2, 0.6F);
			StarAnchorBlockEntity.honour(level, anchor(), "dome_feet");
		}
		knownWhole = complete;
		setChanged();
	}

	private boolean feetAwake(ServerLevel level) {
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if (!Cluster.isPresent(level, worldPosition.offset(DomeBlueprint.foot(side)))) {
				return false;
			}
		}
		return true;
	}

	public BlockPos anchor() {
		return worldPosition.below();
	}

	/** The star that hangs above, or null. */
	private @Nullable StarState star(ServerLevel level) {
		return level.getBlockEntity(anchor()) instanceof StarAnchorBlockEntity anchor && !anchor.asleep() ? anchor.star() : null;
	}

	// ---- Work

	@Override
	protected void work(ServerLevel level) {
		clock++;
		used = 0;
		if (pours != drunk > 0) {
			pours = drunk > 0;
			sidesChanged(level);
		}
		drunk = 0;
		boolean awake = feetAwake(level);
		if (awake && check.tick(level)) {
			applyStructure(level);
		}
		asleep = !awake || check.anyUnknown();
		if (asleep) {
			report(MachineStatus.DOME_ASLEEP, 0);
			publish(level);
			return;
		}
		for (int side = 0; side < DomeShape.SIDES; side++) {
			look(level, side);
		}
		live(level);
		if (filmSoon) {
			// The last rib has just been given: everybody at its foot sees the whole dome close.
			filmSoon = false;
			publish(level);
			Audience.invite(level, anchor(), "dome", FILM, FILM_RANGE);
		}
		if (clock % DRESS_INTERVAL == 0) {
			dress(level);
		}
		publish(level);
	}

	/** What one foot holds, and what unfolds from it. */
	private void look(ServerLevel level, int side) {
		BlockState socket = level.getBlockState(worldPosition.offset(DomeBlueprint.socket(side)));
		boolean there = socket.is(ModBlocks.DOME_SOCKET);
		boolean rib = there && socket.getValue(DomeSocketBlock.RIB);
		boolean cannon = rib && socket.getValue(DomeSocketBlock.CANNON);
		long now = level.getGameTime();
		if (rib != (ribs[side] != DomeView.NONE)) {
			ribs[side] = rib ? now : DomeView.NONE;
			next[side] = 0;
			laid[side] = false;
			if (rib) {
				DomeIndex.keep(level, anchor(), side);
				sound(level, worldPosition.offset(DomeBlueprint.socket(side)), ModSounds.DOME_UNFOLDS, LOUD, 1);
				filmSoon = Arrays.stream(ribs).noneMatch(other -> other == DomeView.NONE);
			} else {
				DomeIndex.takeBack(level, anchor(), side);
			}
			setChanged();
		}
		boolean unfolded = rib && now - ribs[side] >= DomeShape.UNFOLDING;
		if (cannon != (cannons[side] != DomeView.NONE)) {
			// It waits for its rib.
			cannons[side] = cannon ? Math.max(now, ribs[side] + DomeShape.UNFOLDING) : DomeView.NONE;
			if (cannon) {
				sound(level, worldPosition.offset(DomeBlueprint.socket(side)), ModSounds.DOME_MOTOR, LOUD, 1.2F);
			}
			setChanged();
		}
		if (unfolded) {
			if (now - ribs[side] == DomeShape.UNFOLDING) {
				sound(level, worldPosition.offset(DomeBlueprint.socket(side)), ModSounds.DOME_SLAMS, LOUD, 0.8F);
			}
			lay(level, side);
		}
	}

	/** The walkways grow from the rib. Never where something stands already. Then each place is looked at again, now and then. */
	private void lay(ServerLevel level, int side) {
		List<BlockPos> places = DomeWalk.places(side);
		int most = laid[side] ? CHECKED : LAID;
		for (int looked = 0; looked < (laid[side] ? CHECKED : 4 * LAID) && most > 0; looked++) {
			BlockPos pos = anchor().offset(places.get(next[side]));
			if (Cluster.isPresent(level, pos) && !level.isOutsideBuildHeight(pos) && level.getBlockState(pos).isAir()) {
				level.setBlock(pos, ModBlocks.WALKWAY.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				most--;
			}
			if (++next[side] >= places.size()) {
				next[side] = 0;
				if (!laid[side]) {
					laid[side] = true;
					return;
				}
			}
		}
	}

	/** How many sides have both their rib and their cannon in place. */
	public int ready(long now) {
		int ready = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			ready += cannons[side] != DomeView.NONE && now - cannons[side] >= DomeShape.MOUNTING ? 1 : 0;
		}
		return ready;
	}

	private void live(ServerLevel level) {
		StarState star = star(level);
		long now = level.getGameTime();
		int ready = ready(now);
		int unfolded = 0;
		int empty = 0;
		int unarmed = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			unfolded += ribs[side] != DomeView.NONE && now - ribs[side] >= DomeShape.UNFOLDING ? 1 : 0;
			empty += ribs[side] == DomeView.NONE ? 1 : 0;
			unarmed += cannons[side] == DomeView.NONE ? 1 : 0;
		}
		long asked = 0;
		if (unfolded > 0) {
			double field = star == null || !star.phase().alight() ? 0 : StarBalance.fieldWanted(star.stage(), star.mass(), 0, false) * PART_OF_FIELD * ready;
			asked = Math.max(1, (long) Math.ceil((LIGHTS * unfolded + field) / DomeShape.SIDES * modifiers.energyUse() * ProtostarConfig.get().energyCost()));
		}
		boolean before = lit;
		if (asked > 0) {
			used = (int) energy.consume(asked);
		}
		lit = asked > 0 && used >= asked;
		if (before != lit) {
			sound(level, worldPosition, lit ? ModSounds.DOME_WAKES : ModSounds.DOME_SLEEPS, 4, 1);
			setChanged();
		}
		if (closing && !busy(level) && (!lit || unfolded < DomeShape.SIDES)) {
			move(level, false);
		}
		slam(level);
		disarm(level, star);
		StarAnchorBlockEntity holder = level.getBlockEntity(anchor()) instanceof StarAnchorBlockEntity anchor && star != null ? anchor : null;
		if (holder != null && star.quasar().lit() && holder.sayQuasar(this::report)) {
			// Nothing matters more, not even a rib that it has just cut.
		} else if (!whole) {
			report(MachineStatus.INCOMPLETE, check.missing());
		} else if (empty > 0) {
			report(MachineStatus.DOME_RIBS, empty);
		} else if (unfolded < DomeShape.SIDES) {
			report(MachineStatus.DOME_UNFOLDING, 0);
		} else if (!lit) {
			report(MachineStatus.DOME_DARK, 0);
		} else if (unarmed > 0) {
			report(MachineStatus.DOME_CANNONS, unarmed);
		} else if (armed > 0) {
			report(MachineStatus.DOME_ARMED, (armed + 19) / 20);
		} else if (star != null && star.phase() == StarPhase.SQUEEZING) {
			report(MachineStatus.HOLE_SQUEEZED, (Experiment.SQUEEZE - star.age() + 19) / 20);
		} else if (star != null && star.phase() == StarPhase.STRUGGLING) {
			report(MachineStatus.HOLE_FIGHTS, (int) Math.round(star.stability() * 100));
		} else if (holder != null && holder.sayQuasar(this::report)) {
			// It has said it.
		} else if (star == null || !star.phase().alight()) {
			report(MachineStatus.DOME_READY, 0);
		} else {
			report(MachineStatus.DOME_HOLDS, MachineStatus.burning(star));
		}
		if (ready == DomeShape.SIDES && lit && clock % 20 == 0) {
			StarAnchorBlockEntity.honour(level, anchor(), "dome_whole");
			if (energy.ratio() >= 0.5) {
				StarAnchorBlockEntity.honour(level, anchor(), "dome_reserve");
			}
			// What the console shows as sixty in a hundred.
			if (chance(level) >= 0.595) {
				StarAnchorBlockEntity.honour(level, anchor(), "dome_chance");
			}
		}
	}

	// ---- What it does for the star

	/** How much of the dome holds the star, between 0 and 1. */
	public double grip() {
		return level == null || !lit || asleep ? 0 : (double) ready(level.getGameTime()) / DomeShape.SIDES;
	}

	/** The anchor lacks energy: the reserve pays for it. Returns what it gave. */
	public long lend(long missing) {
		return grip() > 0 ? energy.consume(Math.min(missing, energy.amount())) : 0;
	}

	/** The lower jet of a quasar falls right on the console: this is where most of its energy goes. */
	public void drink(long given) {
		drunk = Math.max(1, given);
		energy.produce(given);
	}

	/** Only under a quasar, and never the half that the dome keeps for itself. */
	@Override
	protected long maxExtract() {
		return pours ? Math.clamp(energy.amount() - (long) (energy.capacity() * LEAST_RESERVE), 0, OUTFLOW) : 0;
	}

	// ---- The shutters

	/** @return whether they really move */
	public boolean move(ServerLevel level, boolean close) {
		if (close == closing) {
			return false;
		}
		if (close && (!lit || ready(level.getGameTime()) == 0 || Arrays.stream(ribs).anyMatch(rib -> rib == DomeView.NONE || level.getGameTime() - rib < DomeShape.UNFOLDING))) {
			return false;
		}
		closing = close;
		// Told to turn back halfway, each one starts from where it is.
		long passed = level.getGameTime() - since;
		since = passed < DomeShape.SHUTTING ? level.getGameTime() - (DomeShape.SHUTTING - passed) : level.getGameTime();
		sound(level, worldPosition, ModSounds.DOME_MOTOR, LOUD, 0.8F);
		setChanged();
		publish(level);
		return true;
	}

	/** One after the other, they reach their end: that is heard from the whole land. */
	private void slam(ServerLevel level) {
		long age = level.getGameTime() - since;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if (age == (long) side * DomeShape.SHUTTER_STEP + DomeShape.SHUTTER_TICKS) {
				Vec3 place = DomeShape.middle(anchor()).add(DomeShape.at(DomeWalk.angleOfSector(side), 50, 20));
				level.playSound(null, place.x, place.y, place.z, ModSounds.DOME_SLAMS, SoundSource.BLOCKS, LOUD, closing ? 0.6F : 0.75F);
			}
		}
	}

	// ---- The great dare

	/** What still forbids to arm it, or null. */
	public @Nullable Component unready(ServerLevel level) {
		StarState star = star(level);
		if (star == null || star.stage() != StarStage.BLUE_GIANT || star.phase() != StarPhase.BURNING) {
			return Component.translatable("message.protostar.arm.giant");
		}
		if (!lit || ready(level.getGameTime()) < DomeShape.SIDES) {
			return Component.translatable("message.protostar.arm.dome");
		}
		if (star.eruptAge() >= 0) {
			return Component.translatable("message.protostar.seed_eruption");
		}
		if (energy.ratio() < LEAST_RESERVE) {
			return Component.translatable("message.protostar.arm.reserve", (int) (energy.ratio() * 100));
		}
		return null;
	}

	/** The shutters close, and the heart of iron is awaited. Pressed again, it gives up. */
	public @Nullable Component arm(ServerLevel level) {
		if (armed > 0) {
			armed = 1;
			return null;
		}
		Component refusal = unready(level);
		if (refusal == null) {
			armed = ARMED;
			move(level, true);
			sound(level, worldPosition, ModSounds.DOME_ARMED, LOUD, 1);
			setChanged();
		}
		return refusal;
	}

	private void disarm(ServerLevel level, @Nullable StarState star) {
		if (armed <= 0) {
			return;
		}
		if (armed % 40 == 0) {
			sound(level, worldPosition, ModSounds.DOME_ARMED, 2, armed < 300 ? 1.3F : 1.1F);
		}
		if (--armed <= 0 || star == null || star.stage() != StarStage.BLUE_GIANT || !lit) {
			armed = 0;
			move(level, false);
		}
	}

	public boolean armed() {
		return armed > 0;
	}

	/** The heart has fallen in: from now on, the shutters stay closed. */
	public void fired(ServerLevel level) {
		armed = 0;
		move(level, true);
	}

	/** What the giant above would have as a chance right now. */
	public double chance(ServerLevel level) {
		StarState star = star(level);
		return star == null || star.stage() != StarStage.BLUE_GIANT ? 0 : Experiment.chance(star.mass(), energy.ratio(), star.stability());
	}

	/** One bit for each rib that stands with its cannon. */
	public int standing(long now) {
		int standing = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			standing |= cannons[side] != DomeView.NONE && now - cannons[side] >= DomeShape.MOUNTING ? 1 << side : 0;
		}
		return standing;
	}

	/** Nothing may be opened while something fights inside. */
	private boolean busy(ServerLevel level) {
		StarState star = star(level);
		return star != null && (star.phase() == StarPhase.SQUEEZING || star.phase() == StarPhase.STRUGGLING || star.phase() == StarPhase.TURNING && closing || star.phase() == StarPhase.ALARM && closing);
	}

	public boolean closing() {
		return closing;
	}

	public boolean lit() {
		return lit;
	}

	public boolean asleep() {
		return asleep;
	}

	// ---- What is seen

	private void publish(ServerLevel level) {
		boolean anything = Arrays.stream(ribs).anyMatch(rib -> rib != DomeView.NONE);
		if (!anything) {
			if (shown != null || clock % 100 == 1) {
				shown = null;
				DomeIndex.remove(level, anchor());
			}
			return;
		}
		if (shown != null && shown.lit() == lit && shown.asleep() == asleep && shown.closing() == closing && shown.since() == since && same(shown.ribs(), ribs) && same(shown.cannons(), cannons)) {
			return;
		}
		shown = new DomeView(anchor(), Arrays.stream(ribs).boxed().toList(), Arrays.stream(cannons).boxed().toList(), closing, since, lit, asleep);
		DomeIndex.put(level, shown);
	}

	private static boolean same(List<Long> one, long[] other) {
		for (int side = 0; side < other.length; side++) {
			if (one.get(side) != other[side]) {
				return false;
			}
		}
		return true;
	}

	private void dress(ServerLevel level) {
		for (int side = 0; side < DomeShape.SIDES; side++) {
			light(level, worldPosition, side, lit && ribs[side] != DomeView.NONE);
		}
	}

	private static void light(ServerLevel level, BlockPos core, int side, boolean shining) {
		BlockPos socket = core.offset(DomeBlueprint.socket(side));
		BlockState state = Cluster.isPresent(level, socket) ? level.getBlockState(socket) : Blocks.AIR.defaultBlockState();
		if (state.is(ModBlocks.DOME_SOCKET) && state.getValue(DomeSocketBlock.LIT) != shining) {
			level.setBlock(socket, state.setValue(DomeSocketBlock.LIT, shining), Block.UPDATE_CLIENTS);
		}
	}

	/** Its console is gone. */
	static void darken(ServerLevel level, BlockPos core) {
		for (int side = 0; side < DomeShape.SIDES; side++) {
			light(level, core, side, false);
		}
	}

	private void sound(ServerLevel level, BlockPos place, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, place, sound, SoundSource.BLOCKS, volume, pitch);
	}

	// ---- Controls

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player, (float) INTERFACE_RANGE);
	}

	@Override
	public boolean pressButton(ServerPlayer player, int button) {
		if (asleep) {
			player.sendOverlayMessage(MachineStatus.DOME_ASLEEP.hint(0));
			return false;
		}
		if (button == SHUTTERS_BUTTON) {
			if (armed > 0 || busy(player.level())) {
				player.sendOverlayMessage(Component.translatable("message.protostar.shutters_busy"));
				return false;
			}
			return move(player.level(), !closing);
		}
		if (button == ARM_BUTTON) {
			Component refusal = arm(player.level());
			if (refusal != null) {
				player.sendOverlayMessage(refusal);
			}
			return refusal == null;
		}
		return false;
	}

	/** For the commands and the tests: the reserve is full. */
	public void fillUp() {
		energy.setAmount(energy.capacity());
		setChanged();
	}

	/** For the commands and the tests: every rib and every cannon has been there for a long time. */
	public void ripen(ServerLevel level) {
		long past = level.getGameTime() - DomeShape.UNFOLDING - DomeShape.MOUNTING;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			if (ribs[side] != DomeView.NONE) {
				ribs[side] = Math.min(ribs[side], past);
			}
			if (cannons[side] != DomeView.NONE) {
				cannons[side] = Math.min(cannons[side], past + DomeShape.UNFOLDING);
			}
		}
		setChanged();
	}

	// ---- What is shown and saved

	@Override
	protected boolean accepts(int slot, ItemStack stack) {
		return false;
	}

	@Override
	protected float intensity() {
		return lit ? 1 : 0;
	}

	@Override
	protected float[] progress() {
		return new float[0];
	}

	@Override
	protected int energyRate() {
		return (int) drunk - used;
	}

	@Override
	public int comparatorSignal() {
		return energy.amount() == 0 ? 0 : 1 + (int) (energy.ratio() * 14);
	}

	@Override
	protected int[] dials() {
		long now = level == null ? 0 : level.getGameTime();
		int ribBits = 0;
		int cannonBits = 0;
		double unfolded = 0;
		for (int side = 0; side < DomeShape.SIDES; side++) {
			ribBits |= ribs[side] != DomeView.NONE ? 1 << side : 0;
			cannonBits |= cannons[side] != DomeView.NONE ? 1 << side : 0;
			unfolded += ribs[side] == DomeView.NONE ? 0 : Math.clamp((double) (now - ribs[side]) / DomeShape.UNFOLDING, 0, 1);
		}
		StarState star = level instanceof ServerLevel serverLevel ? star(serverLevel) : null;
		double chance = level instanceof ServerLevel serverLevel ? chance(serverLevel) : 0;
		int zone = star == null || !ProtostarConfig.get().starAccidents() || !ProtostarConfig.get().starTerrainDamage() ? 0
				: (int) Math.ceil(StarFury.of(StarStage.BLACK_HOLE, StarBalance.radius(StarStage.BLACK_HOLE, star.stage() == StarStage.BLACK_HOLE ? star.mass() : star.mass() * Experiment.KEPT)).reach());
		return new int[] {ribBits, cannonBits, closing ? 1 : 0, shown == null ? 0 : (int) (shown.closed(now) * 1_000), used, star == null ? 0 : star.stage().ordinal() + 1, star == null ? 0 : (int) (star.mass() * 10),
				star == null ? 0 : (int) (star.stability() * 1_000), (int) (unfolded * 1_000 / DomeShape.SIDES), anchor().getX(), anchor().getY(), anchor().getZ(),
				(int) Math.round(chance * 1_000), zone, armed, star == null || star.stage() != StarStage.BLACK_HOLE || !star.phase().alight() || grip() < 1 ? 0 : 1 + (int) (100 * Math.min(1, star.quasar().appetite()))};
	}

	@Override
	protected float[] saveWork() {
		return new float[0];
	}

	@Override
	protected void loadWork(float[] work) {
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("whole", knownWhole);
		output.store("ribs", Codec.LONG.listOf(), Arrays.stream(ribs).boxed().toList());
		output.store("cannons", Codec.LONG.listOf(), Arrays.stream(cannons).boxed().toList());
		output.putBoolean("closing", closing);
		output.putLong("since", since);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		knownWhole = input.getBooleanOr("whole", false);
		read(input, "ribs", ribs);
		read(input, "cannons", cannons);
		closing = input.getBooleanOr("closing", false);
		since = input.getLongOr("since", since);
	}

	private static void read(ValueInput input, String name, long[] times) {
		List<Long> saved = input.read(name, Codec.LONG.listOf()).orElse(List.of());
		for (int side = 0; side < times.length; side++) {
			times[side] = side < saved.size() ? saved.get(side) : DomeView.NONE;
		}
	}
}
