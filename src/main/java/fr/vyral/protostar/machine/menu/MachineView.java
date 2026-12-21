package fr.vyral.protostar.machine.menu;

import fr.vyral.protostar.machine.FaceLayout;
import fr.vyral.protostar.machine.MachineStatus;
import java.util.Arrays;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** A snapshot of a machine for the player who has its interface open. */
public record MachineView(long energy, long capacity, int rate, float intensity, float secondary, float[] progress, MachineStatus status, int statusValue, FaceLayout faces) {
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
		return new MachineView(energy, capacity, rate, intensity, secondary, progress, MachineStatus.byIndex(buffer.readByte()), buffer.readVarInt(), new FaceLayout(buffer.readInt()));
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof MachineView that && energy == that.energy && capacity == that.capacity && rate == that.rate && intensity == that.intensity
				&& secondary == that.secondary && Arrays.equals(progress, that.progress) && status == that.status && statusValue == that.statusValue
				&& faces.equals(that.faces);
	}

	@Override
	public int hashCode() {
		return Long.hashCode(energy) * 31 + Arrays.hashCode(progress);
	}
}
