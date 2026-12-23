package fr.vyral.protostar.machine;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.registry.ModFluids;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.material.Fluids;

/** Everything the shared machine code must know about a machine: slots, energy limits, allowed settings. */
public enum MachineKind {
	FIREBOX_GENERATOR(20_000, 0, 160,
			List.of(new SlotSpec(SlotSpec.Role.FUEL, 56, 52)),
			List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.ENERGY, FaceMode.CLOSED),
			EnumSet.allOf(UpgradeType.class)),
	ROLLER_MILL(10_000, 160, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 44, 36), new SlotSpec(SlotSpec.Role.OUTPUT, 116, 36), new SlotSpec(SlotSpec.Role.OUTPUT, 134, 36)),
			Modes.SOLID,
			EnumSet.allOf(UpgradeType.class)),
	COIL_FURNACE(10_000, 160, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 63, 18), new SlotSpec(SlotSpec.Role.INPUT, 90, 18), new SlotSpec(SlotSpec.Role.INPUT, 117, 18),
					new SlotSpec(SlotSpec.Role.OUTPUT, 63, 56), new SlotSpec(SlotSpec.Role.OUTPUT, 90, 56), new SlotSpec(SlotSpec.Role.OUTPUT, 117, 56)),
			Modes.SOLID,
			EnumSet.allOf(UpgradeType.class)),
	/** Its input and output modes are about energy, since it holds no item. */
	BATTERY(200_000, 320, 320,
			List.of(),
			List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.OUTPUT, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.CAPACITY)),
	/** Holds any fluid or gas, one at a time. */
	FLUID_TANK(0, 0, 0,
			List.of(),
			List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.OUTPUT, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.CAPACITY),
			List.of(new TankSpec(TankSpec.Role.STORAGE, 16, fluid -> true))),
	HOSE_PUMP(10_000, 160, 0,
			List.of(),
			Modes.FLUID,
			EnumSet.allOf(UpgradeType.class),
			List.of(new TankSpec(TankSpec.Role.OUTPUT, 4, fluid -> true))),
	ELECTROLYZER(20_000, 320, 0,
			List.of(),
			Modes.FLUID,
			EnumSet.allOf(UpgradeType.class),
			List.of(new TankSpec(TankSpec.Role.INPUT, 4, MachineKind::isWater), new TankSpec(TankSpec.Role.OUTPUT, 8, fluid -> true),
					new TankSpec(TankSpec.Role.OUTPUT, 8, fluid -> true))),
	CENTRIFUGE(20_000, 320, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 63, 18), new SlotSpec(SlotSpec.Role.INPUT, 117, 18),
					new SlotSpec(SlotSpec.Role.OUTPUT, 63, 56), new SlotSpec(SlotSpec.Role.OUTPUT, 117, 56)),
			List.of(FaceMode.values()),
			EnumSet.allOf(UpgradeType.class),
			List.of(new TankSpec(TankSpec.Role.INPUT, 4, fluid -> fluid.isOf(ModFluids.OXYGEN)), new TankSpec(TankSpec.Role.INPUT, 4, fluid -> fluid.isOf(ModFluids.CONTAMINATED_WATER)),
					new TankSpec(TankSpec.Role.OUTPUT, 4, fluid -> true), new TankSpec(TankSpec.Role.OUTPUT, 4, fluid -> true))),
	/** The core of a multiblock: its sides are the ports around it. */
	PLASMA_CHAMBER(100_000, 320, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 74, 19), new SlotSpec(SlotSpec.Role.INPUT, 92, 19), new SlotSpec(SlotSpec.Role.INPUT, 74, 37), new SlotSpec(SlotSpec.Role.INPUT, 92, 37),
					new SlotSpec(SlotSpec.Role.OUTPUT, 132, 19), new SlotSpec(SlotSpec.Role.OUTPUT, 150, 19), new SlotSpec(SlotSpec.Role.OUTPUT, 132, 37), new SlotSpec(SlotSpec.Role.OUTPUT, 150, 37)),
			List.of(FaceMode.values()),
			EnumSet.allOf(UpgradeType.class),
			List.of(new TankSpec(TankSpec.Role.INPUT, 8, fluid -> fluid.isOf(ModFluids.HYDROGEN)), new TankSpec(TankSpec.Role.INPUT, 8, fluid -> fluid.isOf(Fluids.WATER)),
					new TankSpec(TankSpec.Role.OUTPUT, 8, fluid -> true))),
	/** The heart of the ring that holds a star. Its slots are the way up for those who do not like to throw. */
	STAR_ANCHOR(4_000_000, 640, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 151, 19), new SlotSpec(SlotSpec.Role.INPUT, 151, 37), new SlotSpec(SlotSpec.Role.INPUT, 151, 55)),
			Modes.TAKES_ALL,
			EnumSet.of(UpgradeType.EFFICIENCY, UpgradeType.SILENCE),
			List.of(new TankSpec(TankSpec.Role.INPUT, 64, fluid -> fluid.isOf(ModFluids.HYDROGEN)), new TankSpec(TankSpec.Role.INPUT, 8, fluid -> fluid.isOf(ModFluids.HELIUM)))),
	/** Gathers the light of a star, and passes it on. */
	STAR_LENS(16_000, 0, 1_280,
			List.of(),
			List.of(FaceMode.OPEN, FaceMode.ENERGY, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.CAPACITY, UpgradeType.SILENCE)),
	/** Throws pieces around a star. The four first slots are its claws, the fifth one keeps empty ampoules. */
	STAR_FORGE(0, 0, 0,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 10, 20), new SlotSpec(SlotSpec.Role.INPUT, 28, 20), new SlotSpec(SlotSpec.Role.INPUT, 10, 38), new SlotSpec(SlotSpec.Role.INPUT, 28, 38),
					new SlotSpec(SlotSpec.Role.INPUT, 19, 57), new SlotSpec(SlotSpec.Role.OUTPUT, 121, 22), new SlotSpec(SlotSpec.Role.OUTPUT, 143, 22)),
			List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.OUTPUT, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.SILENCE)),
	/** One end of a passage. What is laid in the first slots leaves for the other end, where it waits in the last ones. */
	GATE_CORE(400_000, 640, 640,
			List.of(new SlotSpec(SlotSpec.Role.INPUT, 40, 19), new SlotSpec(SlotSpec.Role.INPUT, 40, 37), new SlotSpec(SlotSpec.Role.INPUT, 40, 55),
					new SlotSpec(SlotSpec.Role.OUTPUT, 151, 19), new SlotSpec(SlotSpec.Role.OUTPUT, 151, 37), new SlotSpec(SlotSpec.Role.OUTPUT, 151, 55)),
			Modes.SOLID,
			EnumSet.of(UpgradeType.SILENCE)),
	/** Its tank only sees the gases go by. */
	OUTFALL(0, 0, 0,
			List.of(),
			List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.SILENCE),
			List.of(new TankSpec(TankSpec.Role.INPUT, 1, OutfallBlockEntity::carries))),
	/** The console of the dome. What it keeps holds a heavy giant for about twenty minutes when nothing else does. */
	DOME_CORE(12_000_000, 5_120, 0,
			List.of(),
			List.of(FaceMode.OPEN, FaceMode.ENERGY, FaceMode.CLOSED),
			EnumSet.of(UpgradeType.EFFICIENCY, UpgradeType.SILENCE));

	/** In a class of its own, because an enum cannot use its own constants while it is being built. */
	private static final class Modes {
		static final List<FaceMode> SOLID = List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.OUTPUT, FaceMode.ENERGY, FaceMode.CLOSED);
		static final List<FaceMode> TAKES_ALL = List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.ENERGY, FaceMode.FLUID, FaceMode.CLOSED);
		static final List<FaceMode> FLUID = List.of(FaceMode.OPEN, FaceMode.INPUT, FaceMode.OUTPUT, FaceMode.ENERGY, FaceMode.FLUID, FaceMode.CLOSED);
	}

	public static final int UPGRADE_SLOTS = 4;
	private static final MachineKind[] VALUES = values();
	public static final Codec<MachineKind> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)), MachineKind::id);
	public static final StreamCodec<RegistryFriendlyByteBuf, MachineKind> STREAM_CODEC =
			StreamCodec.of((buffer, kind) -> buffer.writeByte(kind.ordinal()), buffer -> VALUES[buffer.readByte()]);

	private final long capacity;
	private final long maxInsert;
	private final long maxExtract;
	private final List<SlotSpec> slots;
	private final List<FaceMode> faceModes;
	private final Set<UpgradeType> upgrades;
	private final List<TankSpec> tanks;

	MachineKind(long capacity, long maxInsert, long maxExtract, List<SlotSpec> slots, List<FaceMode> faceModes, Set<UpgradeType> upgrades) {
		this(capacity, maxInsert, maxExtract, slots, faceModes, upgrades, List.of());
	}

	MachineKind(long capacity, long maxInsert, long maxExtract, List<SlotSpec> slots, List<FaceMode> faceModes, Set<UpgradeType> upgrades, List<TankSpec> tanks) {
		this.tanks = tanks;
		this.capacity = capacity;
		this.maxInsert = maxInsert;
		this.maxExtract = maxExtract;
		this.slots = slots;
		this.faceModes = faceModes;
		this.upgrades = upgrades;
	}

	/** Clean or not: an electrolyzer drinks both, and pays for the second one. */
	private static boolean isWater(FluidVariant fluid) {
		return fluid.isOf(Fluids.WATER) || fluid.isOf(ModFluids.CONTAMINATED_WATER);
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public long capacity() {
		return capacity;
	}

	public long maxInsert() {
		return maxInsert;
	}

	public long maxExtract() {
		return maxExtract;
	}

	public List<SlotSpec> slots() {
		return slots;
	}

	public List<TankSpec> tanks() {
		return tanks;
	}

	public List<FaceMode> faceModes() {
		return faceModes;
	}

	public boolean supports(UpgradeType type) {
		return upgrades.contains(type);
	}

	public FaceMode nextMode(FaceMode mode, boolean backwards) {
		int index = Math.max(0, faceModes.indexOf(mode));
		return faceModes.get(Math.floorMod(index + (backwards ? -1 : 1), faceModes.size()));
	}
}
