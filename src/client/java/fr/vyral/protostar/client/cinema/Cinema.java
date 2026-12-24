package fr.vyral.protostar.client.cinema;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.cinema.CinemaPayloads;
import fr.vyral.protostar.client.star.StarCues;
import fr.vyral.protostar.config.ProtostarConfig;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Plays the {@link Film films}: the camera leaves the player for a while, and always comes back. The player does not move, and the
 * server shelters them meanwhile. Holding the key to sneak for a second ends it. Whatever happens in the middle, a death, another
 * world, a star that goes out, gives the camera back at once.
 */
public final class Cinema {
	/** How long the key must be held, in ticks. */
	private static final int SKIP_TICKS = 20;
	/** The way back is made in the dark. */
	private static final int CLOSING = 10;
	private static final int BARS_TICKS = 14;
	private static final float BARS = 0.115F;
	private static final int HINT_TICKS = 80;
	private static final int FACE_LIGHT = 12;

	private static @Nullable Showing showing;
	private static int openingLeft;

	/** A film, and what must be put back as it was. */
	private static final class Showing {
		private final Film film;
		private final Scene scene;
		private final List<Take> takes;
		private final ClientLevel level;
		private final Eye eye;
		private final CameraType camera;
		private final boolean hidden;
		private final float yaw;
		private final float pitch;
		private int played;
		private int held;
		private float clock;

		private Showing(Minecraft client, LocalPlayer player, ClientLevel level, Film film, Scene scene, List<Take> takes) {
			this.film = film;
			this.scene = scene;
			this.takes = takes;
			this.level = level;
			eye = new Eye(level);
			camera = client.options.getCameraType();
			hidden = client.gui.hud.isHidden();
			yaw = player.getYRot();
			pitch = player.getXRot();
			clock = film.start();
		}
	}

	private Cinema() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(CinemaPayloads.Show.TYPE, (payload, context) -> {
			if (!wanted(payload.first()) || !show(payload)) {
				ClientPlayNetworking.send(new CinemaPayloads.Over(false));
			}
		});
		ClientTickEvents.START_CLIENT_TICK.register(Cinema::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> stop(false)));
		LevelExtractionEvents.END_EXTRACTION.register(Cinema::addPlayer);
		// The only part of the interface that the game still draws when the rest is hidden.
		HudElementRegistry.attachElementAfter(VanillaHudElements.SLEEP, Protostar.id("cinema"), Cinema::draw);
	}

	public static boolean playing() {
		return showing != null;
	}

	private static boolean wanted(boolean first) {
		return switch (ProtostarConfig.get().cinematics()) {
			case "all" -> true;
			case "none" -> false;
			default -> first;
		};
	}

	private static boolean show(CinemaPayloads.Show payload) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		ClientLevel level = client.level;
		if (showing != null || player == null || level == null || !player.isAlive() || player.isSpectator() || client.getCameraEntity() != player) {
			return false;
		}
		Film film = read(payload.film());
		Scene scene = new Scene(payload.film(), payload.anchor(), player.position(), player.getEyeHeight());
		List<Take> takes = film == null ? null : Take.choose(level, player, film, scene);
		if (takes == null) {
			return false;
		}
		// A screen would hide everything, and nobody wants to come back to a half-open chest.
		if (client.gui.screen() != null) {
			client.gui.screen().onClose();
		}
		showing = new Showing(client, player, level, film, scene, takes);
		client.options.setCameraType(CameraType.FIRST_PERSON);
		if (!showing.hidden) {
			client.gui.hud.toggle();
		}
		return true;
	}

	/** @return null when it cannot be read: a broken film never stops a game */
	public static @Nullable Film read(String name) {
		try (BufferedReader reader = Minecraft.getInstance().getResourceManager().openAsReader(Protostar.id("cinema/" + name + ".film"))) {
			return Film.parse(reader.lines().toList());
		} catch (IOException | IllegalArgumentException wrong) {
			Protostar.LOGGER.error("The film {} cannot be shown", name, wrong);
			return null;
		}
	}

	private static void tick(Minecraft client) {
		openingLeft = Math.max(0, openingLeft - 1);
		Showing now = showing;
		if (now == null || client.isPaused()) {
			return;
		}
		LocalPlayer player = client.player;
		if (player == null || !player.isAlive() || player.isSpectator() || client.level != now.level || player.hurtTime > 0) {
			stop(false);
			return;
		}
		float clock = now.scene.clock(now.level.getGameTime(), 0);
		if (clock < 0 || clock >= now.film.end()) {
			stop(clock >= 0);
			return;
		}
		if (clock >= now.film.start() && client.getCameraEntity() == player) {
			client.setCameraEntity(now.eye);
			// The land around the eye is asked for from now on.
			aim(0);
		} else if (now.played > 0 && client.getCameraEntity() != now.eye) {
			// Somebody else took the camera: it is theirs.
			stop(false);
			return;
		}
		if (client.getCameraEntity() == now.eye) {
			now.played++;
		}
		now.held = client.options.keyShift.isDown() ? now.held + 1 : 0;
		if (now.held >= SKIP_TICKS) {
			stop(true);
			return;
		}
		for (KeyMapping key : client.options.keyMappings) {
			// The hands stay still. What was pressed is forgotten, and does not happen all at once afterwards.
			if (key != client.options.keyShift && key != client.options.keyScreenshot && key != client.options.keyFullscreen) {
				while (key.consumeClick()) {
					// Nothing to do.
				}
				key.setDown(false);
			}
		}
		player.setYRot(now.yaw);
		player.setXRot(now.pitch);
	}

	/** Puts the eye where the film wants it, for this very picture. */
	static void aim(float partialTick) {
		Showing now = showing;
		if (now == null) {
			return;
		}
		float clock = now.scene.clock(now.level.getGameTime(), partialTick);
		if (clock >= 0) {
			now.clock = clock;
		}
		int index = now.film.shotAt(now.clock);
		Film.Shot shot = now.film.shots().get(index);
		Take take = now.takes.get(index);
		float along = shot.along(now.clock);
		Vec3 place = take.place(along);
		Vec3 towards = take.seen(now.scene, along, now.clock).subtract(place);
		float shake = shot.shake() * ProtostarConfig.get().shakes() * 0.012F * (float) towards.length();
		if (shake > 0 && ProtostarConfig.get().animations()) {
			towards = towards.add(shake * (Mth.sin(now.clock * 1.7F) + 0.6F * Mth.sin(now.clock * 2.9F + 1)), shake * (Mth.sin(now.clock * 2.1F + 2) + 0.6F * Mth.sin(now.clock * 3.3F)), shake * Mth.sin(now.clock * 1.9F + 4));
		}
		now.eye.put(place, towards, Mth.lerp(along, shot.fov(), shot.fovThen()));
	}

	/** Gives the camera back, exactly as it was. */
	private static void stop(boolean watched) {
		Showing over = showing;
		if (over == null) {
			return;
		}
		showing = null;
		Minecraft client = Minecraft.getInstance();
		client.options.setCameraType(over.camera);
		if (client.gui.hud.isHidden() != over.hidden) {
			client.gui.hud.toggle();
		}
		if (client.player != null && client.getCameraEntity() == over.eye) {
			client.setCameraEntity(client.player);
		}
		if (client.player != null) {
			client.player.setYRot(over.yaw);
			client.player.setXRot(over.pitch);
			client.player.yRotO = over.yaw;
			client.player.xRotO = over.pitch;
		}
		openingLeft = over.played > 0 ? CLOSING : 0;
		if (client.getConnection() != null && ClientPlayNetworking.canSend(CinemaPayloads.Over.TYPE)) {
			ClientPlayNetworking.send(new CinemaPayloads.Over(watched));
		}
	}

	/** The game never draws the player seen by somebody else's eyes. Here it must, and they look at what is happening. */
	private static void addPlayer(LevelExtractionContext context) {
		Showing now = showing;
		LocalPlayer player = Minecraft.getInstance().player;
		if (now == null || player == null || context.camera().entity() != now.eye || player.isInvisible()) {
			return;
		}
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(true);
		EntityRenderState state = context.levelRenderer().entityRenderDispatcher().extractEntity(player, partialTick);
		if (state instanceof LivingEntityRenderState living) {
			Vec3 towards = now.scene.middle().subtract(now.scene.eyes());
			living.bodyRot = (float) (Math.toDegrees(Math.atan2(towards.z, towards.x)) - 90);
			living.yRot = 0;
			living.xRot = (float) Math.clamp(-Math.toDegrees(Math.atan2(towards.y, Math.sqrt(towards.x * towards.x + towards.z * towards.z))), -35, 40);
		}
		// In the dark that comes before a birth, a face still takes the light of what it looks at.
		state.lightCoords = LightCoordsUtil.pack(Math.max(FACE_LIGHT, LightCoordsUtil.block(state.lightCoords)), LightCoordsUtil.sky(state.lightCoords));
		context.levelState().entityRenderStates.add(state);
	}

	// ---- On the screen

	private static void draw(GuiGraphicsExtractor graphics) {
		Showing now = showing;
		float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (now == null) {
			veil(graphics, (openingLeft - partialTick) / CLOSING);
			return;
		}
		if (now.played == 0) {
			// The player still looks through their own eyes: these close.
			float left = now.film.start() - now.scene.clock(now.level.getGameTime(), partialTick);
			veil(graphics, 1 - left / CLOSING);
			return;
		}
		StarCues.drawFlash(graphics);
		int index = now.film.shotAt(now.clock);
		Film.Shot shot = now.film.shots().get(index);
		float since = now.clock - shot.from();
		float opened = index == 0 ? 1 - since / Math.max(CLOSING, shot.dark()) : shot.dark() > 0 ? 1 - since / shot.dark() : 0;
		veil(graphics, Math.max(opened, 1 - (now.film.end() - now.clock) / CLOSING));
		int bar = ProtostarConfig.get().cinematicBars() ? Math.round(graphics.guiHeight() * BARS * Mth.smoothstep(Math.clamp((now.played + partialTick) / BARS_TICKS, 0F, 1F))) : 0;
		graphics.fill(0, 0, graphics.guiWidth(), bar, 0xFF000000);
		graphics.fill(0, graphics.guiHeight() - bar, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
		words(graphics, now, shot, since, bar);
		hint(graphics, now, partialTick, bar);
	}

	private static void veil(GuiGraphicsExtractor graphics, float dark) {
		int alpha = Math.clamp(Math.round(dark * 255), 0, 255);
		if (alpha > 0) {
			graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24);
		}
	}

	private static void words(GuiGraphicsExtractor graphics, Showing now, Film.Shot shot, float since, int bar) {
		Font font = Minecraft.getInstance().font;
		for (Film.Words words : shot.words()) {
			float seen = Math.min(1, Math.min((since - words.from()) / 16, (words.to() - since) / 16));
			if (seen > 0.02F) {
				String name = now.scene.star() == null ? "" : now.scene.star().view().name();
				Component text = name.isBlank() ? Component.translatable(words.key() + ".unnamed") : Component.translatable(words.key(), name);
				int wide = font.width(text);
				graphics.pose().pushMatrix();
				graphics.pose().translate(graphics.guiWidth() / 2F, graphics.guiHeight() - Math.max(bar, 20) - 26);
				graphics.pose().scale(1.5F, 1.5F);
				graphics.text(font, text, -wide / 2, 0, ARGB.color(seen, 0xFFF3E6C8), true);
				graphics.pose().popMatrix();
			}
		}
	}

	private static void hint(GuiGraphicsExtractor graphics, Showing now, float partialTick, int bar) {
		float held = Math.clamp((now.held + (now.held > 0 ? partialTick : 0)) / SKIP_TICKS, 0F, 1F);
		float seen = Math.max(held > 0 ? 1 : 0, Math.clamp((HINT_TICKS - now.played) / 15F, 0F, 1F) * 0.8F);
		if (seen <= 0.02F) {
			return;
		}
		Font font = Minecraft.getInstance().font;
		Component text = Component.translatable("cinema.protostar.skip", Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage());
		int wide = font.width(text);
		int x = graphics.guiWidth() - wide - 10;
		int y = graphics.guiHeight() - Math.max(14, bar / 2 + 5);
		graphics.text(font, text, x, y, ARGB.color(seen, 0xFFC9D3E0), false);
		graphics.fill(x, y + 10, x + Math.round(wide * held), y + 11, 0xFFD8A24A);
	}

	/** For the tests: where the film is, in its own ticks, or below 0. */
	public static float clock() {
		return showing == null ? -1 : showing.clock;
	}

	/** For the tests: what is being shown, or null. */
	public static @Nullable String state() {
		Showing now = showing;
		return now == null ? null : (now.played > 0 ? "shot " + now.film.shotAt(now.clock) : "waiting");
	}

	/** For the tests: every path of a film, once placed around a star, whether it was chosen or not. */
	public static List<String> blocked(String name, Film film, net.minecraft.core.BlockPos anchor) {
		LocalPlayer player = Minecraft.getInstance().player;
		List<String> wrong = new ArrayList<>();
		if (Take.choose(player.level(), player, film, new Scene(name, anchor, player.position(), player.getEyeHeight())) == null) {
			wrong.add("no clear path around " + anchor);
		}
		return wrong;
	}
}
