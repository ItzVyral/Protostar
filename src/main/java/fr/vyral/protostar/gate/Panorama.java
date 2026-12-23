package fr.vyral.protostar.gate;

import fr.vyral.protostar.star.StarIndex;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

/**
 * A small picture of everything around a place, in the colours of the maps of the game. It is drawn ray by ray, a few
 * each tick, and no chunk is ever woken up for it.
 */
public final class Panorama {
	public static final int WIDTH = 128;
	public static final int HEIGHT = 64;
	/** Enough of them for a tick: the whole picture then takes about four seconds. */
	public static final int RAYS = 96;
	public static final int REACH = 64;
	/** Two colours that no map has: the light of a star, and the dark of a hole. */
	static final byte STAR = (byte) (62 << 2);
	static final byte DARK = (byte) (63 << 2);

	/** Blocks that are looked through. */
	@FunctionalInterface
	public interface Skipped {
		boolean test(BlockPos pos, BlockState state, Vec3 eye);
	}

	private final ServerLevel level;
	private final Vec3 eye;
	private final Skipped skipped;
	private final byte[] picture = new byte[WIDTH * HEIGHT];
	private int next;
	private int sky;
	private int fog;
	private int star;

	public Panorama(ServerLevel level, Vec3 eye, Skipped skipped) {
		this.level = level;
		this.eye = eye;
		this.skipped = skipped;
	}

	/** @return whether the picture is finished */
	public boolean draw(int rays) {
		for (int ray = 0; ray < rays && next < picture.length; ray++, next++) {
			picture[next] = cast(direction(next % WIDTH, next / WIDTH));
		}
		if (next < picture.length) {
			return false;
		}
		sky = color(level.environmentAttributes().getValue(EnvironmentAttributes.SKY_COLOR, eye));
		fog = color(level.environmentAttributes().getValue(EnvironmentAttributes.FOG_COLOR, eye));
		for (StarView view : StarIndex.of(level).stars()) {
			if (view.phase().alight()) {
				star = StarTint.of(view.tint(), view.heat());
				hang(view);
			}
		}
		return true;
	}

	/** 0 for the sky, a colour of the maps, or a part of a star. */
	public byte[] picture() {
		return picture;
	}

	public int sky() {
		return sky;
	}

	public int fog() {
		return fog;
	}

	/** The colour of the star that shines there, or 0. */
	public int star() {
		return star;
	}

	/** The direction of a point of the picture: its rows go from the top of the sky to the ground, its columns all around. */
	static Vec3 direction(int column, int row) {
		double high = Math.PI * (row + 0.5) / HEIGHT;
		double around = Math.PI * 2 * (column + 0.5) / WIDTH;
		return new Vec3(Math.sin(high) * Math.cos(around), Math.cos(high), Math.sin(high) * Math.sin(around));
	}

	/** A star does not belong to any block: it is painted over the sky, as big as it looks. */
	private void hang(StarView view) {
		Vec3 towards = view.centre().subtract(eye);
		double away = towards.length();
		boolean hole = view.stage() == StarStage.BLACK_HOLE;
		double dark = Math.cos(Math.atan(view.radius() / away));
		double bright = Math.cos(Math.atan(view.radius() * (hole ? 2 : 1) / away));
		for (int pixel = 0; pixel < picture.length; pixel++) {
			double facing = direction(pixel % WIDTH, pixel / WIDTH).dot(towards) / away;
			if (facing > bright && picture[pixel] == 0) {
				picture[pixel] = hole && facing > dark ? DARK : STAR;
			}
		}
	}

	private static int color(Vector3fc color) {
		return ARGB.colorFromFloat(1, Math.clamp(color.x(), 0F, 1F), Math.clamp(color.y(), 0F, 1F), Math.clamp(color.z(), 0F, 1F));
	}

	/** Block after block along a line, only in the chunks that are awake. @return 0 for the sky */
	private byte cast(Vec3 way) {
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
			MapColor color = state.isAir() || skipped.test(pos, state, eye) ? MapColor.NONE : state.getMapColor(level, pos);
			if (color != MapColor.NONE) {
				Direction face = axis == 1 ? step[1] > 0 ? Direction.DOWN : Direction.UP : axis == 0 ? Direction.EAST : Direction.NORTH;
				return color.getPackedId(shade(pos.set(lastX, lastY, lastZ), face));
			}
		}
	}

	private static double edge(double at, int step) {
		return step > 0 ? Math.floor(at) + 1 - at : at - Math.floor(at);
	}

	/** Four shades: those of the maps. */
	private MapColor.Brightness shade(BlockPos before, Direction face) {
		int light = Math.max(level.getBrightness(LightLayer.BLOCK, before), level.getBrightness(LightLayer.SKY, before) - level.getSkyDarken());
		if (level.dimensionType().ambientLight() > 0) {
			light = Math.max(light, 8);
		}
		int bright = (light >= 11 ? 2 : light >= 5 ? 1 : 0) + (face == Direction.UP ? 1 : face == Direction.DOWN ? -1 : 0);
		return bright >= 3 ? MapColor.Brightness.HIGH : bright == 2 ? MapColor.Brightness.NORMAL : bright == 1 ? MapColor.Brightness.LOW : MapColor.Brightness.LOWEST;
	}
}
