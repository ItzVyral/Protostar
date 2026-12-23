package fr.vyral.protostar.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.world.item.ItemStack;

/** The little that other players must know about a machine to see it move. Rounded, so it is only sent when it matters. */
public record Visual(MachineStatus status, int statusValue, float intensity, float fill, boolean silent, List<ItemStack> items, List<Level> tanks, float detail) {
	/** How full a tank looks. */
	public record Level(FluidVariant fluid, float fill) {
		static final Codec<Level> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				FluidVariant.CODEC.fieldOf("fluid").forGetter(Level::fluid),
				Codec.FLOAT.fieldOf("fill").forGetter(Level::fill)
		).apply(instance, Level::new));
	}

	public static final Visual NONE = new Visual(MachineStatus.WAITING_INPUT, 0, 0, 0, false, List.of(), List.of(), 0);
	static final Codec<Visual> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.xmap(MachineStatus::byIndex, MachineStatus::ordinal).fieldOf("status").forGetter(Visual::status),
			Codec.INT.optionalFieldOf("value", 0).forGetter(Visual::statusValue),
			Codec.FLOAT.fieldOf("intensity").forGetter(Visual::intensity),
			Codec.FLOAT.fieldOf("fill").forGetter(Visual::fill),
			Codec.BOOL.optionalFieldOf("silent", false).forGetter(Visual::silent),
			ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Visual::items),
			Level.CODEC.listOf().optionalFieldOf("tanks", List.of()).forGetter(Visual::tanks),
			Codec.FLOAT.optionalFieldOf("detail", 0F).forGetter(Visual::detail)
	).apply(instance, Visual::new));

	@Override
	public boolean equals(Object other) {
		return other instanceof Visual that && status == that.status && statusValue == that.statusValue && intensity == that.intensity
				&& fill == that.fill && silent == that.silent && ItemStack.listMatches(items, that.items) && tanks.equals(that.tanks) && detail == that.detail;
	}

	@Override
	public int hashCode() {
		return status.hashCode() * 31 + Float.hashCode(intensity);
	}
}
