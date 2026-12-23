package fr.vyral.protostar.registry;

import com.mojang.serialization.Codec;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gadget.JetpackState;
import fr.vyral.protostar.gadget.LanceState;
import fr.vyral.protostar.gadget.SuitModules;
import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.MachineMemory;
import fr.vyral.protostar.remote.MachineLink;
import fr.vyral.protostar.star.StarLink;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModComponents {
	/** Settings, modules and work in progress of a machine that was broken. */
	public static final DataComponentType<MachineMemory> MACHINE_MEMORY = register("machine_memory", MachineMemory.CODEC);
	/** The sides copied by a tuning wrench. */
	public static final DataComponentType<FaceLayout> COPIED_FACES = register("copied_faces", FaceLayout.CODEC);

	/** The fuel of a jetpack, and what it is doing. */
	public static final DataComponentType<JetpackState> JETPACK = register("jetpack", JetpackState.CODEC);
	/** The machines that a tablet watches. */
	public static final DataComponentType<List<MachineLink>> MACHINE_LINKS = register("machine_links", MachineLink.LIST_CODEC);
	/** How hot a plasma lance is. */
	public static final DataComponentType<LanceState> LANCE = register("lance", LanceState.CODEC);

	/** The star in whose light something was forged. */
	public static final DataComponentType<StarLink> STAR_LINK = register("star_link", StarLink.CODEC);
	/** What hangs on a piece of stellar armour. */
	public static final DataComponentType<SuitModules> SUIT_MODULES = register("suit_modules", SuitModules.CODEC);

	/** The lens that a tuning wrench is about to aim. */
	public static final DataComponentType<BlockPos> AIMED_LENS = register("aimed_lens", BlockPos.CODEC);

	/** Which gate a core is, or the one that a thread is tied to. */
	public static final DataComponentType<java.util.UUID> GATE = register("gate", net.minecraft.core.UUIDUtil.CODEC);

	private ModComponents() {
	}

	public static void initialize() {
	}

	private static <T> DataComponentType<T> register(String name, Codec<T> codec) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Protostar.id(name), DataComponentType.<T>builder().persistent(codec).build());
	}
}
