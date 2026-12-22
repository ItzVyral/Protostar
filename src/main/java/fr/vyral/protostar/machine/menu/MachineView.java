package fr.vyral.protostar.machine.menu;

import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.MachineStatus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** A snapshot of a machine for the player who has its interface open. */
public record MachineView(long energy, long capacity, int rate, float intensity, float secondary, float[] progress, MachineStatus status, int statusValue, FaceLayout faces, List<TankView> tanks, int[] dials) {
	public record TankView(FluidVariant fluid, long amount, long capacity) {
	}

	/** One of the numbers that only this machine has, or 0. */
	public int dial(int index) {
		return index < dials.length ? dials[index] : 0;
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, MachineView> STREAM_CODEC = StreamCodec.of(MachineView::write, MachineView::read);

	private static void write(RegistryFriendlyByteBuf buffer, MachineView view) {
		buffer.writeVarLong(view.energy);
		buffer.writeVarLong(view.capacity);
		buffer.writeInt(view.rate);
		buffer.writeFloat(view.intensity);
		buffer.writeFloat(view.secondary);
		buffer.writeByte(view.progress.length);
		for (float value : view.progress) {
			buffer.writeFloat(value);
		}
		buffer.writeByte(view.status.ordinal());
		buffer.writeVarInt(view.statusValue);
		buffer.writeInt(view.faces.packed());
		buffer.writeByte(view.tanks.size());
		for (TankView tank : view.tanks) {
			FluidVariant.PACKET_CODEC.encode(buffer, tank.fluid);
			buffer.writeVarLong(tank.amount);
			buffer.writeVarLong(tank.capacity);
		}
		buffer.writeVarIntArray(view.dials);
	}

	private static MachineView read(RegistryFriendlyByteBuf buffer) {
		long energy = buffer.readVarLong();
		long capacity = buffer.readVarLong();
		int rate = buffer.readInt();
		float intensity = buffer.readFloat();
		float secondary = buffer.readFloat();
		float[] progress = new float[buffer.readByte()];
		for (int index = 0; index < progress.length; index++) {
			progress[index] = buffer.readFloat();
		}
		MachineStatus status = MachineStatus.byIndex(buffer.readByte());
		int statusValue = buffer.readVarInt();
		FaceLayout faces = new FaceLayout(buffer.readInt());
		List<TankView> tanks = new ArrayList<>();
		for (int left = buffer.readByte(); left > 0; left--) {
			tanks.add(new TankView(FluidVariant.PACKET_CODEC.decode(buffer), buffer.readVarLong(), buffer.readVarLong()));
		}
		return new MachineView(energy, capacity, rate, intensity, secondary, progress, status, statusValue, faces, tanks, buffer.readVarIntArray(32));
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof MachineView that && energy == that.energy && capacity == that.capacity && rate == that.rate && intensity == that.intensity
				&& secondary == that.secondary && Arrays.equals(progress, that.progress) && status == that.status && statusValue == that.statusValue
				&& faces.equals(that.faces) && tanks.equals(that.tanks) && Arrays.equals(dials, that.dials);
	}

	@Override
	public int hashCode() {
		return Long.hashCode(energy) * 31 + Arrays.hashCode(progress);
	}
}
