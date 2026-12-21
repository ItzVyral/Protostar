package fr.vyral.protostar.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;

/**
 * A fluid or a gas held by a machine. Like energy, what exceeds the capacity after a module
 * is removed stays inside: it can leave, but nothing more can come in.
 */
public final class MachineTank extends SingleVariantStorage<FluidVariant> {
	/** What is saved with the machine, and kept when it is broken. */
	public record Content(FluidVariant fluid, long amount) {
		public static final Content EMPTY = new Content(FluidVariant.blank(), 0);
		public static final Codec<Content> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				FluidVariant.CODEC.fieldOf("fluid").forGetter(Content::fluid),
				Codec.LONG.fieldOf("amount").forGetter(Content::amount)
		).apply(instance, Content::new));
	}

	private final TankSpec spec;
	private final Runnable onChange;
	private int multiplier = 1;

	MachineTank(TankSpec spec, Runnable onChange) {
		this.spec = spec;
		this.onChange = onChange;
	}

	public TankSpec spec() {
		return spec;
	}

	void setMultiplier(int multiplier) {
		this.multiplier = multiplier;
	}

	@Override
	protected FluidVariant getBlankVariant() {
		return FluidVariant.blank();
	}

	@Override
	protected long getCapacity(FluidVariant fluid) {
		return spec.buckets() * FluidConstants.BUCKET * multiplier;
	}

	@Override
	protected boolean canInsert(FluidVariant fluid) {
		return spec.accepted().test(fluid);
	}

	@Override
	protected void onFinalCommit() {
		onChange.run();
	}

	public long room() {
		return Math.max(0, getCapacity(variant) - amount);
	}

	public float ratio() {
		return Math.min(1F, (float) amount / getCapacity(variant));
	}

	/** Fluid made by the machine itself. All or nothing, so that a recipe never loses a part of its result. */
	public boolean produce(FluidVariant fluid, long produced) {
		if (!isResourceBlank() && !variant.equals(fluid) || room() < produced) {
			return false;
		}
		variant = fluid;
		amount += produced;
		onChange.run();
		return true;
	}

	/** Takes what is available, up to the given quantity, for the machine's own work. */
	public long consume(long wanted) {
		long used = Math.min(amount, wanted);
		if (used > 0) {
			amount -= used;
			if (amount == 0) {
				variant = FluidVariant.blank();
			}
			onChange.run();
		}
		return used;
	}

	public Content content() {
		return amount == 0 ? Content.EMPTY : new Content(variant, amount);
	}

	void setContent(Content content) {
		variant = content.amount() > 0 ? content.fluid() : FluidVariant.blank();
		amount = variant.isBlank() ? 0 : content.amount();
	}
}
