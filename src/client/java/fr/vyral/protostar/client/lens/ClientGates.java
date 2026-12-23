package fr.vyral.protostar.client.lens;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.gate.GatePayloads;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What this player has seen through the gates around: one small texture for each. */
public final class ClientGates {
	private static final int WIDTH = GatePayloads.WIDTH;
	private static final int HEIGHT = GatePayloads.HEIGHT;

	/** The other side of a gate, painted. */
	public static final class Window implements AutoCloseable {
		private final Identifier name;
		private final TextureResources resources;
		private final int[] colors = new int[WIDTH * HEIGHT];
		private int sky;
		private int fog;

		private Window(BlockPos gate) {
			name = Protostar.id("gate/" + Long.toHexString(gate.asLong()));
			GpuTexture texture = RenderSystem.getDevice().createTexture(() -> "Protostar gate", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, WIDTH, HEIGHT, 1, 1);
			resources = new TextureResources(texture, RenderSystem.getDevice().createTextureView(texture), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			Minecraft.getInstance().getTextureManager().registerProvider(name, new ExternalTextureProvider(resources));
		}

		private void paint(GatePayloads.Window payload) {
			sky = payload.sky();
			fog = payload.fog();
			try (NativeImage image = new NativeImage(WIDTH, HEIGHT, false)) {
				for (int at = 0; at < colors.length; at++) {
					int packed = payload.picture()[at] & 0xFF;
					colors[at] = packed < 4 ? 0 : packed == GatePayloads.STAR ? ARGB.opaque(payload.star()) : packed == GatePayloads.DARK ? 0xFF000000 : grained(ARGB.opaque(MapColor.getColorFromPackedId(packed)), at);
					image.setPixel(at % WIDTH, at / WIDTH, colors[at]);
				}
				image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), resources.texture());
			}
		}

		/** The maps only know one green for a whole field: each point gets its own, a little darker or lighter. */
		private static int grained(int color, int at) {
			int hash = (at * 734_287 ^ at >> 7) * 1_274_126_177;
			return ARGB.scaleRGB(color, 0.9F + 0.14F * ((hash >>> 16 & 0xFF) / 255F));
		}

		public Identifier name() {
			return name;
		}

		GpuTextureView view() {
			return resources.textureView();
		}

		public int sky() {
			return sky;
		}

		public int fog() {
			return fog;
		}

		/** What is seen in one direction, for the simplified look. */
		int at(Vec3 way) {
			int column = Mth.floor(Mth.positiveModulo((float) (Math.atan2(way.z, way.x) / Mth.TWO_PI), 1) * WIDTH);
			int row = Mth.floor(Math.acos(Math.clamp(way.y, -1, 1)) / Math.PI * HEIGHT);
			int color = colors[Math.clamp(row, 0, HEIGHT - 1) * WIDTH + Math.clamp(column, 0, WIDTH - 1)];
			return color != 0 ? color : ARGB.opaque(ARGB.linearLerp((float) Math.clamp(way.y * 2, 0, 1), fog, sky));
		}

		@Override
		public void close() {
			Minecraft.getInstance().getTextureManager().release(name);
			resources.close();
		}
	}

	private static final Map<BlockPos, Window> WINDOWS = new HashMap<>();
	private static @Nullable Level level;

	private ClientGates() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(GatePayloads.Window.TYPE, (payload, context) -> {
			if (payload.picture().length != WIDTH * HEIGHT) {
				return;
			}
			if (level != context.client().level) {
				clear();
				level = context.client().level;
			}
			WINDOWS.computeIfAbsent(payload.gate(), Window::new).paint(payload);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(ClientGates::clear));
	}

	private static void clear() {
		WINDOWS.values().forEach(Window::close);
		WINDOWS.clear();
	}

	public static @Nullable Window of(BlockPos gate) {
		return level == Minecraft.getInstance().level ? WINDOWS.get(gate) : null;
	}
}
