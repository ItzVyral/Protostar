package fr.vyral.protostar.client.water;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.registry.ModFluids;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The film on a spoiled water: the colours of a soap bubble, which wind over the whole lake. They are painted once and for all in the
 * mesh of the game: nothing is computed at each frame, and shader packs see an ordinary water.
 */
public final class SlickLook implements FluidRenderHandler {
	/** Each block of the surface is cut into this many bands, both ways. */
	private static final int CUTS = 4;
	/** As the film gets thicker. Pink and violet above all, with thin streaks of light. */
	private static final int[] BUBBLE = {0xFF7A5BE0, 0xFFA864E8, 0xFFE07AE0, 0xFFFF8FD2, 0xFFFFB4DE, 0xFFFFE0B8, 0xFFB8F4EC, 0xFF86B8FF, 0xFF8C6CF0, 0xFFC26AE6, 0xFFFF84CE, 0xFFE872D4, 0xFF9C62E4};

	private SlickLook() {
	}

	public static void initialize() {
		Material film = new Material(Protostar.id("block/contaminated_water"));
		BlockTintSource depth = new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFFD884E0;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return bubble(pos.getX() + 0.5, pos.getZ() + 0.5);
			}
		};
		FluidRenderingRegistry.register(ModFluids.CONTAMINATED_WATER, new FluidModel.Unbaked(film, film, null, depth), new SlickLook());
		GasBlast.initialize();
	}

	@Override
	public void renderFluid(FluidRenderer renderer, BlockPos pos, BlockAndTintGetter level, FluidRenderer.Output output, BlockState state, FluidState fluid) {
		int x = pos.getX();
		int z = pos.getZ();
		FluidRenderHandler.super.renderFluid(renderer, pos, level, (layer, fx, fy, fz, quad, tint, brightness, light) -> {
			if (quad.direction().getAxis() == Direction.Axis.Y) {
				paint(output, layer, fx, fy, fz, quad, brightness, light, x, z);
			} else {
				output.put(layer, fx, fy, fz, quad, tint, brightness, light);
			}
		}, state, fluid);
	}

	/** The same face in small pieces, each with the colour of its own place. */
	private static void paint(FluidRenderer.Output output, ChunkSectionLayer layer, float fx, float fy, float fz, BakedQuad quad, int brightness, int light, int blockX, int blockZ) {
		for (int row = 0; row < CUTS; row++) {
			for (int column = 0; column < CUTS; column++) {
				float a1 = (float) row / CUTS;
				float a2 = (float) (row + 1) / CUTS;
				float b1 = (float) column / CUTS;
				float b2 = (float) (column + 1) / CUTS;
				Vector3f middle = point(quad, (a1 + a2) / 2, (b1 + b2) / 2);
				BakedQuad piece = new BakedQuad(point(quad, a1, b1), point(quad, a2, b1), point(quad, a2, b2), point(quad, a1, b2),
						uv(quad, a1, b1), uv(quad, a2, b1), uv(quad, a2, b2), uv(quad, a1, b2), quad.direction(), quad.materialInfo());
				output.put(layer, fx, fy, fz, piece, bubble(blockX + middle.x, blockZ + middle.z), brightness, light);
			}
		}
	}

	/** Between the corners of a face: the first number goes from corner 0 to corner 1, the second one from corner 0 to corner 3. */
	private static Vector3f point(BakedQuad quad, float a, float b) {
		return mix(mix(quad.position0(), quad.position1(), a), mix(quad.position3(), quad.position2(), a), b);
	}

	private static Vector3f mix(Vector3fc from, Vector3fc to, float part) {
		return new Vector3f(from).lerp(to, part);
	}

	private static long uv(BakedQuad quad, float a, float b) {
		float u = Mth.lerp(b, Mth.lerp(a, UVPair.unpackU(quad.packedUV0()), UVPair.unpackU(quad.packedUV1())), Mth.lerp(a, UVPair.unpackU(quad.packedUV3()), UVPair.unpackU(quad.packedUV2())));
		float v = Mth.lerp(b, Mth.lerp(a, UVPair.unpackV(quad.packedUV0()), UVPair.unpackV(quad.packedUV1())), Mth.lerp(a, UVPair.unpackV(quad.packedUV3()), UVPair.unpackV(quad.packedUV2())));
		return UVPair.pack(u, v);
	}

	/** The colour of the film at a place of the world. */
	static int bubble(double x, double z) {
		double warpX = x + 3.2 * noise(x * 0.11 + 7, z * 0.11) + 1.1 * noise(x * 0.31, z * 0.31 + 40);
		double warpZ = z + 3.2 * noise(x * 0.11, z * 0.11 + 19) + 1.1 * noise(x * 0.31 + 60, z * 0.31);
		double thickness = 2.4 * noise(warpX * 0.085 + 100, warpZ * 0.085) + 0.028 * (warpX - warpZ);
		double place = (thickness - Math.floor(thickness)) * BUBBLE.length;
		int index = (int) place;
		return ARGB.linearLerp((float) (place - index), BUBBLE[index % BUBBLE.length], BUBBLE[(index + 1) % BUBBLE.length]);
	}

	/** Smooth numbers between -1 and 1. */
	private static double noise(double x, double z) {
		long cellX = Mth.lfloor(x);
		long cellZ = Mth.lfloor(z);
		double partX = Mth.smoothstep((float) (x - cellX));
		double partZ = Mth.smoothstep((float) (z - cellZ));
		return Mth.lerp2(partX, partZ, value(cellX, cellZ), value(cellX + 1, cellZ), value(cellX, cellZ + 1), value(cellX + 1, cellZ + 1));
	}

	private static double value(long x, long z) {
		long mixed = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
		mixed = (mixed ^ mixed >>> 29) * 0xBF58476D1CE4E5B9L;
		return (mixed >>> 40) / (double) (1L << 23) - 1;
	}
}
