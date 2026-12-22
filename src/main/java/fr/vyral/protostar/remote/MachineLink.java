package fr.vyral.protostar.remote;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/** A machine remembered by a tablet: where it is, and what it was, to show it even when it is out of reach. */
public record MachineLink(GlobalPos place, Block block) {
	private static final Codec<MachineLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			GlobalPos.CODEC.fieldOf("place").forGetter(MachineLink::place),
			BuiltInRegistries.BLOCK.byNameCodec().fieldOf("block").forGetter(MachineLink::block)
	).apply(instance, MachineLink::new));
	public static final Codec<List<MachineLink>> LIST_CODEC = CODEC.listOf();
}
