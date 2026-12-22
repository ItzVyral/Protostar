package fr.vyral.protostar.remote;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.machine.MachineStatus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;

/** What the screen of a tablet shows, one line for each linked machine, in the order of the links. */
public record TabletView(List<Row> rows) {
	/** @param energy between 0 and 1, or below 0 for a machine that holds none */
	public record Row(Block block, BlockPos pos, RemoteAccess.Answer answer, MachineStatus status, int statusValue, float energy, int distance) {
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, TabletView> STREAM_CODEC = StreamCodec.of(TabletView::write, TabletView::read);

	private static void write(RegistryFriendlyByteBuf buffer, TabletView view) {
		buffer.writeByte(view.rows.size());
		for (Row row : view.rows) {
			buffer.writeVarInt(BuiltInRegistries.BLOCK.getId(row.block));
			buffer.writeBlockPos(row.pos);
			buffer.writeByte(row.answer.ordinal());
			buffer.writeByte(row.status.ordinal());
			buffer.writeVarInt(row.statusValue);
			buffer.writeFloat(row.energy);
			buffer.writeVarInt(row.distance);
		}
	}

	private static TabletView read(RegistryFriendlyByteBuf buffer) {
		List<Row> rows = new ArrayList<>();
		for (int left = buffer.readByte(); left > 0; left--) {
			rows.add(new Row(BuiltInRegistries.BLOCK.byId(buffer.readVarInt()), buffer.readBlockPos(), RemoteAccess.Answer.byIndex(buffer.readByte()),
					MachineStatus.byIndex(buffer.readByte()), buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt()));
		}
		return new TabletView(List.copyOf(rows));
	}

	public record Payload(int containerId, TabletView view) implements CustomPacketPayload {
		public static final Type<Payload> TYPE = new Type<>(Protostar.id("tablet_view"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Payload::containerId, TabletView.STREAM_CODEC, Payload::view, Payload::new);

		@Override
		public Type<Payload> type() {
			return TYPE;
		}
	}
}
