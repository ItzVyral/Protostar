package fr.vyral.protostar.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * What a broken machine remembers besides its energy and its items: settings, modules and work in progress.
 * Not stored at all when everything is at its default, so that new machines stack together.
 */
public record MachineMemory(FaceLayout faces, ItemContainerContents modules, List<Float> work) {
	public static final MachineMemory EMPTY = new MachineMemory(FaceLayout.OPEN, ItemContainerContents.EMPTY, List.of());
	public static final Codec<MachineMemory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			FaceLayout.CODEC.optionalFieldOf("faces", FaceLayout.OPEN).forGetter(MachineMemory::faces),
			ItemContainerContents.CODEC.optionalFieldOf("modules", ItemContainerContents.EMPTY).forGetter(MachineMemory::modules),
			Codec.FLOAT.listOf().optionalFieldOf("work", List.of()).forGetter(MachineMemory::work)
	).apply(instance, MachineMemory::new));
}
