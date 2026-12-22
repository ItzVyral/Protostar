package fr.vyral.protostar.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.star.Collapse;
import fr.vyral.protostar.star.StarFury;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The ground that a star in alarm will destroy, painted in red block by block: exactly what the server will dig, since
 * both sides follow {@link StarFury}. Whoever stands outside of the line, or has built there, risks nothing.
 */
final class DangerZone {
	private static final int LOOKED_AT = 10;
	private static final int RED = 0xFF2A1C;
	private static final int BRIGHT = 0xFF6A3D;
	private static final float BAR = 0.2F;
	private static final float CURTAIN = 1.5F;
	private static final float ABOVE = 0.05F;

	/** @param sides one bit for each side where the destruction stops */
	private record Cell(int x, int y, int z, float out, int sides) {
	}

	private List<Cell> cells = List.of();
	private long looked = Long.MIN_VALUE;

	static boolean shown(StarView star) {
		return star.danger() > 0 && (star.phase() == StarPhase.ALARM && !star.asleep() || star.phase() == StarPhase.COLLAPSING);
	}

	void draw(ClientLevel level, StarView star, float age, boolean flashes, Vec3 camera, PoseStack pose, SubmitNodeCollector collector) {
		long now = level.getGameTime() / LOOKED_AT;
		if (now != looked) {
			looked = now;
			cells = look(level, star);
		}
		List<Cell> seen = cells;
		float place = age % 40 / 40;
		boolean last = star.phase() == StarPhase.COLLAPSING;
		// It goes out with all the rest, just before the end.
		float lit = last ? 1 - StarShow.smooth(age, Collapse.TICKS - Collapse.HELD - 8, Collapse.TICKS - Collapse.HELD) : 1;
		if (lit <= 0) {
			return;
		}
		collector.submitCustomGeometry(pose, StarPipelines.PAINT, (matrix, buffer) -> {
			for (Cell cell : seen) {
				paint(matrix, buffer, cell, camera, place, last, flashes, lit);
			}
		});
	}

	private static List<Cell> look(ClientLevel level, StarView star) {
		List<Cell> found = new ArrayList<>();
		BlockPos anchor = star.anchor();
		int size = (int) Math.ceil(star.danger());
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				double out = StarFury.outward(star.seed(), star.danger(), x, z);
				if (out >= 1) {
					continue;
				}
				int sides = 0;
				for (Direction side : Direction.Plane.HORIZONTAL) {
					sides |= StarFury.outward(star.seed(), star.danger(), x + side.getStepX(), z + side.getStepZ()) >= 1 ? 1 << side.get2DDataValue() : 0;
				}
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.getX() + x, anchor.getZ() + z);
				found.add(new Cell(anchor.getX() + x, top, anchor.getZ() + z, (float) out, sides));
			}
		}
		return found;
	}

	private static void paint(PoseStack.Pose pose, VertexConsumer buffer, Cell cell, Vec3 camera, float place, boolean last, boolean flashes, float lit) {
		float x = (float) (cell.x - camera.x);
		float y = (float) (cell.y - camera.y) + ABOVE;
		float z = (float) (cell.z - camera.z);
		// A wave leaves the anchor with each call of the siren, over stripes like those of a building site.
		float wave = flashes ? Math.max(0, 1 - Math.abs(cell.out - place) * 5) * 0.3F : 0.05F;
		float stripe = Math.floorMod(cell.x + cell.z, 4) < 2 ? 0.17F : 0.07F;
		int fill = ARGB.color(lit * Math.min(0.75F, stripe + wave + (last ? 0.2F : 0)), RED);
		flat(pose, buffer, x, y, z, x + 1, z + 1, fill);
		if (cell.sides == 0) {
			return;
		}
		int bar = ARGB.color(0.92F * lit, BRIGHT);
		int glow = ARGB.color(0.45F * lit, RED);
		int gone = ARGB.color(0, RED);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if ((cell.sides >> side.get2DDataValue() & 1) == 0) {
				continue;
			}
			float fromX = side == Direction.EAST ? x + 1 - BAR : x;
			float toX = side == Direction.WEST ? x + BAR : x + 1;
			float fromZ = side == Direction.SOUTH ? z + 1 - BAR : z;
			float toZ = side == Direction.NORTH ? z + BAR : z + 1;
			flat(pose, buffer, fromX, y + 0.01F, fromZ, toX, toZ, bar);
			float wallX = side == Direction.EAST ? x + 1 : x;
			float wallZ = side == Direction.SOUTH ? z + 1 : z;
			float endX = side.getAxis() == Direction.Axis.X ? wallX : x + 1;
			float endZ = side.getAxis() == Direction.Axis.Z ? wallZ : z + 1;
			buffer.addVertex(pose, wallX, y, wallZ).setColor(glow);
			buffer.addVertex(pose, endX, y, endZ).setColor(glow);
			buffer.addVertex(pose, endX, y + CURTAIN, endZ).setColor(gone);
			buffer.addVertex(pose, wallX, y + CURTAIN, wallZ).setColor(gone);
		}
	}

	private static void flat(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float endX, float endZ, int color) {
		buffer.addVertex(pose, x, y, z).setColor(color);
		buffer.addVertex(pose, x, y, endZ).setColor(color);
		buffer.addVertex(pose, endX, y, endZ).setColor(color);
		buffer.addVertex(pose, endX, y, z).setColor(color);
	}
}
