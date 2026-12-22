package fr.vyral.protostar.rail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.vyral.protostar.Protostar;
import io.netty.buffer.Unpooled;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * What a client must know about a parcel: where it is and the whole way left to go. The client then moves it alone,
 * so a journey across the factory costs a single packet. An empty stack means that the parcel is gone.
 */
public record ParcelView(int id, ItemStack stack, BlockPos pos, Direction entry, int progress, boolean waiting, byte[] route) implements CustomPacketPayload {
	public static final Type<ParcelView> TYPE = new Type<>(Protostar.id("parcel"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ParcelView> STREAM_CODEC = StreamCodec.of(ParcelView::write, ParcelView::read);
	/** What a box or a book holds cannot be seen from outside, and may weigh megabytes: no packet could carry it. */
	private static final Set<DataComponentType<?>> CONTENTS = Set.of(DataComponents.CONTAINER, DataComponents.BUNDLE_CONTENTS, DataComponents.WRITTEN_BOOK_CONTENT, DataComponents.WRITABLE_BOOK_CONTENT,
			DataComponents.BLOCK_ENTITY_DATA, DataComponents.CUSTOM_DATA);
	/** In bytes. Past it, whatever makes an item so heavy, the players see an ordinary one. */
	private static final int HEAVIEST_IMAGE = 1024;
	/** Longer ways are sent in several parts. */
	static final int MAX_ROUTE = 256;

	private static final Codec<ParcelView> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("id").forGetter(ParcelView::id),
			ItemStack.CODEC.fieldOf("stack").forGetter(ParcelView::stack),
			BlockPos.CODEC.fieldOf("pos").forGetter(ParcelView::pos),
			Direction.CODEC.fieldOf("entry").forGetter(ParcelView::entry),
			Codec.INT.fieldOf("progress").forGetter(ParcelView::progress),
			Codec.BOOL.fieldOf("waiting").forGetter(ParcelView::waiting),
			Codec.BYTE_BUFFER.fieldOf("route").forGetter(view -> ByteBuffer.wrap(view.route))
	).apply(instance, (id, stack, pos, entry, progress, waiting, route) -> {
		byte[] bytes = new byte[route.remaining()];
		route.duplicate().get(bytes);
		return new ParcelView(id, stack, pos, entry, progress, waiting, bytes);
	}));
	static final Codec<List<ParcelView>> LIST_CODEC = CODEC.listOf();

	static ParcelView of(Parcel parcel, BlockPos pos, RegistryAccess registries) {
		byte[] route = new byte[Math.min(MAX_ROUTE, parcel.route.length - parcel.routeIndex)];
		for (int index = 0; index < route.length; index++) {
			route[index] = (byte) parcel.route[parcel.routeIndex + index].get3DDataValue();
		}
		return new ParcelView(parcel.id, parcel.image(registries), pos, parcel.entry, parcel.progress, parcel.isWaiting(), route);
	}

	/** What the players see of these items. The real ones stay whole on the rail. */
	static ItemStack image(ItemStack stack, RegistryAccess registries) {
		if (stack.getComponentsPatch().isEmpty()) {
			return stack.copy();
		}
		ItemStack image = new ItemStack(stack.typeHolder(), stack.getCount(), stack.getComponentsPatch().forget(CONTENTS::contains));
		RegistryFriendlyByteBuf scale = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
		ItemStack.OPTIONAL_STREAM_CODEC.encode(scale, image);
		return scale.readableBytes() <= HEAVIEST_IMAGE ? image : new ItemStack(stack.getItem(), stack.getCount());
	}

	static ParcelView gone(Parcel parcel, BlockPos pos) {
		return new ParcelView(parcel.id, ItemStack.EMPTY, pos, Direction.NORTH, 0, true, new byte[0]);
	}

	private static void write(RegistryFriendlyByteBuf buffer, ParcelView view) {
		buffer.writeVarInt(view.id);
		ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, view.stack);
		buffer.writeBlockPos(view.pos);
		buffer.writeByte(view.entry.get3DDataValue());
		buffer.writeByte(view.progress);
		buffer.writeBoolean(view.waiting);
		ByteBufCodecs.BYTE_ARRAY.encode(buffer, view.route);
	}

	private static ParcelView read(RegistryFriendlyByteBuf buffer) {
		return new ParcelView(buffer.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readBlockPos(), Direction.from3DDataValue(buffer.readByte()),
				buffer.readByte(), buffer.readBoolean(), ByteBufCodecs.BYTE_ARRAY.decode(buffer));
	}

	@Override
	public Type<ParcelView> type() {
		return TYPE;
	}
}
