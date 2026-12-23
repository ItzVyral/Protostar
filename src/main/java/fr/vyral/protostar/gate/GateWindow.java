package fr.vyral.protostar.gate;

import fr.vyral.protostar.multiblock.PartBlock;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What one sees in the ball of a gate: a small picture of everything around the other one, in the colours of the maps of
 * the game. It is drawn while somebody is close, and remembered while the other side sleeps: see {@link Panorama}.
 */
final class GateWindow {
	static final int WIDTH = Panorama.WIDTH;
	static final int HEIGHT = Panorama.HEIGHT;
	private static final double DRAWN_FOR = 24;
	private static final double SHOWN_TO = 64;
	private static final int REFRESH = 400;
	private static final int TELLING = 10;
	static final byte STAR = Panorama.STAR;
	static final byte DARK = Panorama.DARK;

	private final GateCoreBlockEntity gate;
	private byte[] picture = new byte[0];
	private int sky;
	private int fog;
	private int star;
	private @Nullable Panorama drawing;
	private int rest;
	private int version;
	/** Which picture each player around has. */
	private final Map<UUID, Integer> told = new HashMap<>();

	GateWindow(GateCoreBlockEntity gate) {
		this.gate = gate;
	}

	/** The gate has closed: whoever comes back is told again. */
	void forget() {
		told.clear();
	}

	void tick(ServerLevel level, ServerLevel there, Vec3 eye) {
		rest--;
		if (drawing == null && rest <= 0 && level.players().stream().anyMatch(player -> player.position().closerThan(gate.middle(), DRAWN_FOR))) {
			drawing = new Panorama(there, eye, GateWindow::ownClaws);
		}
		if (drawing != null && drawing.draw(Panorama.RAYS)) {
			finish(drawing);
		}
		if (level.getGameTime() % TELLING == 0) {
			tell(level);
		}
	}

	/** Its own claws are too close to be looked at: they would hide everything. */
	private static boolean ownClaws(BlockPos pos, BlockState state, Vec3 eye) {
		return Math.abs(pos.getX() + 0.5 - eye.x) < 3 && Math.abs(pos.getZ() + 0.5 - eye.z) < 3 && pos.getY() + 1.5 > eye.y - GateCoreBlockEntity.HEIGHT + 1 && state.getBlock() instanceof PartBlock;
	}

	private void finish(Panorama drawn) {
		int starNow = drawn.star() == 0 ? star : drawn.star();
		if (!Arrays.equals(drawn.picture(), picture) || drawn.sky() != sky || drawn.fog() != fog || starNow != star) {
			picture = drawn.picture();
			sky = drawn.sky();
			fog = drawn.fog();
			star = starNow;
			version++;
			gate.setChanged();
		}
		drawing = null;
		rest = REFRESH;
	}

	private void tell(ServerLevel level) {
		told.keySet().removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer player) || !player.position().closerThan(gate.middle(), SHOWN_TO + 8));
		if (picture.length == 0) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(gate.middle(), SHOWN_TO) && !Integer.valueOf(version).equals(told.get(player.getUUID()))) {
				told.put(player.getUUID(), version);
				ServerPlayNetworking.send(player, new GatePayloads.Window(gate.getBlockPos(), picture, sky, fog, star));
			}
		}
	}

	void save(ValueOutput output) {
		if (picture.length > 0) {
			output.store("window", com.mojang.serialization.Codec.BYTE_BUFFER, ByteBuffer.wrap(picture));
			output.putInt("window_sky", sky);
			output.putInt("window_fog", fog);
			output.putInt("window_star", star);
		}
	}

	void load(ValueInput input) {
		byte[] saved = input.read("window", com.mojang.serialization.Codec.BYTE_BUFFER).map(buffer -> {
			byte[] bytes = new byte[buffer.remaining()];
			buffer.duplicate().get(bytes);
			return bytes;
		}).orElse(new byte[0]);
		picture = saved.length == WIDTH * HEIGHT ? saved : new byte[0];
		sky = input.getIntOr("window_sky", 0);
		fog = input.getIntOr("window_fog", 0);
		star = input.getIntOr("window_star", 0);
	}

	/** For the tests. */
	byte[] picture() {
		return picture;
	}
}
