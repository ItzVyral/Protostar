package fr.vyral.protostar.gate;

import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * What one sees in the ball of a gate: a small picture of everything around the other one, in the colours of the maps of
 * the game. It is drawn ray by ray while somebody is close, and remembered while the other side sleeps. No chunk is ever
 * woken up for it.
 */
final class GateWindow {
	static final int WIDTH = 128;
	static final int HEIGHT = 64;
	private static final int RAYS = 96;
	private static final int REACH = 64;
	private static final double DRAWN_FOR = 24;
	private static final double SHOWN_TO = 64;
	private static final int REFRESH = 400;
	private static final int TELLING = 10;
	/** Two colours that no map has: the light of a star, and the dark of a hole. */
	static final byte STAR = (byte) (62 << 2);
	static final byte DARK = (byte) (63 << 2);

	private final GateCoreBlockEntity gate;
	private byte[] picture = new byte[0];
	private int sky;
	private int fog;
	private int star;
	private byte @Nullable [] drawing;
	private int next;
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
			drawing = new byte[WIDTH * HEIGHT];
			next = 0;
		}
		if (drawing != null) {
			for (int ray = 0; ray < RAYS && next < drawing.length; ray++, next++) {
				drawing[next] = cast(there, eye, direction(next % WIDTH, next / WIDTH));
			}
			if (next >= drawing.length) {
				finish(there, eye);
			}
		}
		if (level.getGameTime() % TELLING == 0) {
			tell(level);
		}
	}

	/** The direction of a point of the picture: its rows go from the top of the sky to the ground, its columns all around. */
	static Vec3 direction(int column, int row) {
		double high = Math.PI * (row + 0.5) / HEIGHT;
		double around = Math.PI * 2 * (column + 0.5) / WIDTH;
		return new Vec3(Math.sin(high) * Math.cos(around), Math.cos(high), Math.sin(high) * Math.sin(around));
	}

	private void finish(ServerLevel there, Vec3 eye) {
		int skyNow = color(there.environmentAttributes().getValue(EnvironmentAttributes.SKY_COLOR, eye));
		int fogNow = color(there.environmentAttributes().getValue(EnvironmentAttributes.FOG_COLOR, eye));
		int starNow = star;
		for (StarView view : StarIndex.of(there).stars()) {
			if (view.phase().alight()) {
				starNow = StarTint.of(view.tint(), view.heat());
				hang(view, eye);
			}
		}
		if (!Arrays.equals(drawing, picture) || skyNow != sky || fogNow != fog || starNow != star) {
			picture = drawing;
			sky = skyNow;
			fog = fogNow;
			star = starNow;
			version++;
			gate.setChanged();
		}
		drawing = null;
		rest = REFRESH;
	}

	/** A star does not belong to any block: it is painted over the sky, as big as it looks. */
	private void hang(StarView view, Vec3 eye) {
		Vec3 towards = view.centre().subtract(eye);
		double away = towards.length();
		boolean hole = view.stage() == StarStage.BLACK_HOLE;
		double dark = Math.cos(Math.atan(view.radius() / away));
		double bright = Math.cos(Math.atan(view.radius() * (hole ? 2 : 1) / away));
		for (int pixel = 0; pixel < drawing.length; pixel++) {
			double facing = direction(pixel % WIDTH, pixel / WIDTH).dot(towards) / away;
			if (facing > bright && drawing[pixel] == 0) {
				drawing[pixel] = hole && facing > dark ? DARK : STAR;
			}
		}
	}

	private static int color(Vector3fc color) {
		return ARGB.colorFromFloat(1, Math.clamp(color.x(), 0F, 1F), Math.clamp(color.y(), 0F, 1F), Math.clamp(color.z(), 0F, 1F));
	}

	/** Block after block along a line, only in the chunks that are awake. @return 0 for the sky */
	private static byte cast(ServerLevel level, Vec3 eye, Vec3 way) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(eye).mutable();
		int[] step = {way.x > 0 ? 1 : -1, way.y > 0 ? 1 : -1, way.z > 0 ? 1 : -1};
		double[] each = {1 / Math.max(1.0E-9, Math.abs(way.x)), 1 / Math.max(1.0E-9, Math.abs(way.y)), 1 / Math.max(1.0E-9, Math.abs(way.z))};
		double[] until = {edge(eye.x, step[0]) * each[0], edge(eye.y, step[1]) * each[1], edge(eye.z, step[2]) * each[2]};
		LevelChunk chunk = null;
		int chunkX = Integer.MIN_VALUE;
		int chunkZ = 0;
		while (true) {
			int axis = until[0] < until[1] ? until[0] < until[2] ? 0 : 2 : until[1] < until[2] ? 1 : 2;
			if (until[axis] > REACH) {
				return 0;
			}
			int lastX = pos.getX();
			int lastY = pos.getY();
			int lastZ = pos.getZ();
			pos.move(axis == 0 ? step[0] : 0, axis == 1 ? step[1] : 0, axis == 2 ? step[2] : 0);
			until[axis] += each[axis];
			if (level.isOutsideBuildHeight(pos)) {
				return 0;
			}
			int x = SectionPos.blockToSectionCoord(pos.getX());
			int z = SectionPos.blockToSectionCoord(pos.getZ());
			if (x != chunkX || z != chunkZ) {
				chunkX = x;
				chunkZ = z;
				chunk = level.getChunkSource().getChunkNow(x, z);
			}
			if (chunk == null) {
				return 0;
			}
			BlockState state = chunk.getBlockState(pos);
			// Its own claws are too close to be looked at: they would hide everything.
			boolean own = Math.abs(pos.getX() + 0.5 - eye.x) < 3 && Math.abs(pos.getZ() + 0.5 - eye.z) < 3 && pos.getY() + 1.5 > eye.y - GateCoreBlockEntity.HEIGHT + 1 && state.getBlock() instanceof PartBlock;
			MapColor color = own || state.isAir() ? MapColor.NONE : state.getMapColor(level, pos);
			if (color != MapColor.NONE) {
				Direction face = axis == 1 ? step[1] > 0 ? Direction.DOWN : Direction.UP : axis == 0 ? Direction.EAST : Direction.NORTH;
				return color.getPackedId(shade(level, pos.set(lastX, lastY, lastZ), face));
			}
		}
	}

	private static double edge(double at, int step) {
		return step > 0 ? Math.floor(at) + 1 - at : at - Math.floor(at);
	}

	/** Four shades: those of the maps. */
	private static MapColor.Brightness shade(ServerLevel level, BlockPos before, Direction face) {
		int light = Math.max(level.getBrightness(LightLayer.BLOCK, before), level.getBrightness(LightLayer.SKY, before) - level.getSkyDarken());
		if (level.dimensionType().ambientLight() > 0) {
			light = Math.max(light, 8);
		}
		int bright = (light >= 11 ? 2 : light >= 5 ? 1 : 0) + (face == Direction.UP ? 1 : face == Direction.DOWN ? -1 : 0);
		return bright >= 3 ? MapColor.Brightness.HIGH : bright == 2 ? MapColor.Brightness.NORMAL : bright == 1 ? MapColor.Brightness.LOW : MapColor.Brightness.LOWEST;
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
