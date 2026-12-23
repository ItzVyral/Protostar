package fr.vyral.protostar.client.gadget;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.client.render.Shapes3D;
import fr.vyral.protostar.client.render.StarTintSource;
import fr.vyral.protostar.client.render.StellarLight;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.client.star.StarCues;
import fr.vyral.protostar.client.star.StarShake;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gadget.HammerPayloads;
import fr.vyral.protostar.gadget.OrbitalHammer;
import fr.vyral.protostar.gadget.OrbitalHammerItem;
import fr.vyral.protostar.star.StarLink;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What everybody sees of an orbital hammer: the ring that closes on the ground, the light that leaves the star, and the sky that falls. */
public final class HammerClient {
	private static final int SIDES = 48;
	/** How many blocks up or down a ring follows the ground. */
	private static final int HILL = 3;
	private static final int REFUSED_COLOR = 0xFFFF4A36;
	/** How long the column stays, and how long the ground remembers it. */
	private static final int COLUMN = 26;
	private static final int OVER = OrbitalHammer.FALL + 60;
	private static final double SKY = 150;

	private static final Set<Integer> REFUSED = new HashSet<>();
	private static final List<HammerPayloads.Strike> STRIKES = new ArrayList<>();
	private static final List<Aim> AIMS = new ArrayList<>();

	/** @param closed from 0 when the button has just gone down, to 1 */
	private record Aim(Vec3 target, float closed, boolean allowed, int color, OrbitalHammer.Style style, float angle, float time) {
	}

	private HammerClient() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(HammerPayloads.Aim.TYPE, (payload, context) -> {
			if (payload.allowed()) {
				REFUSED.remove(payload.player());
			} else {
				REFUSED.add(payload.player());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(HammerPayloads.Strike.TYPE, (payload, context) -> STRIKES.add(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			REFUSED.clear();
			STRIKES.clear();
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			STRIKES.removeIf(strike -> Math.abs(level.getGameTime() - strike.start()) > OVER);
			REFUSED.removeIf(id -> !(level.getEntity(id) instanceof Player player) || !OrbitalHammerItem.isUsedBy(player));
		});
		LevelRenderEvents.END_EXTRACTION.register(HammerClient::extract);
		LevelRenderEvents.COLLECT_SUBMITS.register(HammerClient::submit);
	}

	private static void extract(LevelExtractionContext context) {
		AIMS.clear();
		float partialTick = context.deltaTracker().getGameTimeDeltaPartialTick(false);
		ClientLevel level = context.level();
		for (Player player : level.players()) {
			if (!OrbitalHammerItem.isUsedBy(player)) {
				continue;
			}
			Vec3 target = OrbitalHammer.target(player, partialTick);
			if (target == null) {
				continue;
			}
			StarLink link = StarLink.of(player.getUseItem());
			ClientStar star = link == null ? null : ClientStars.at(link.anchor().pos());
			float closed = Math.clamp((player.getTicksUsingItem() + partialTick) / OrbitalHammer.CLOSING, 0F, 1F);
			AIMS.add(new Aim(target, closed, !REFUSED.contains(player.getId()) && star != null, StarTintSource.colorOf(link), star == null ? OrbitalHammer.Style.COLUMN : star.view().hammer(),
					player.getViewYRot(partialTick) * Mth.DEG_TO_RAD, level.getGameTime() % 24_000 + partialTick));
		}
		for (HammerPayloads.Strike strike : STRIKES) {
			float age = age(level, strike, partialTick) - OrbitalHammer.FALL;
			double distance = strike.target().distanceTo(context.levelState().cameraRenderState.pos);
			if (age >= 0 && age < 24 && distance < 110) {
				StarShake.jolt((1 - age / 24) * (float) (1 - distance / 110));
			}
		}
	}

	private static float age(ClientLevel level, HammerPayloads.Strike strike, float partialTick) {
		return level.getGameTime() - strike.start() + partialTick;
	}

	private static void submit(LevelSubmitContext context) {
		ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
		if (level == null || AIMS.isEmpty() && STRIKES.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partialTick = context.levelState().worldPartialTicks;
		for (Aim aim : List.copyOf(AIMS)) {
			double reach = aim.style.radius() + 1;
			if (!context.levelState().cameraRenderState.cullFrustum.isVisible(new AABB(aim.target, aim.target).inflate(reach * 4 + OrbitalHammer.Style.ROW_LENGTH / 2))) {
				continue;
			}
			context.submitNodeCollector().submitCustomGeometry(new PoseStack(), Shapes3D.light(), (pose, buffer) -> aim(pose, buffer, level, aim, reach, camera));
		}
		for (HammerPayloads.Strike strike : List.copyOf(STRIKES)) {
			float age = age(level, strike, partialTick);
			context.submitNodeCollector().submitCustomGeometry(new PoseStack(), Shapes3D.light(), (pose, buffer) -> strike(pose, buffer, level, strike, age, camera));
		}
	}

	// ---- The ring

	private static void aim(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, Aim aim, double reach, Vec3 camera) {
		int color = aim.allowed ? aim.color : REFUSED_COLOR;
		// Refused, it never closes.
		float closed = aim.allowed ? aim.closed : Math.min(aim.closed, 0.55F);
		double wide = Mth.lerp(closed * closed * (3 - 2 * closed), reach * 3.2, reach);
		boolean ready = aim.allowed && aim.closed >= 1;
		float beat = ready ? 0.75F + 0.25F * Mth.sin(aim.time * 0.6F) : 0.55F + 0.3F * closed;
		for (int stroke = 0; stroke < aim.style.strokes(); stroke++) {
			circle(pose, buffer, level, aim.target.add(aim.style.stroke(stroke, aim.angle)), wide, color, beat, camera, ready ? 2.2F : 0.5F);
		}
		// Four marks that turn around it, until it is closed.
		for (int mark = 0; mark < 4 && aim.style.strokes() == 1; mark++) {
			double angle = Mth.HALF_PI * mark + aim.time * 0.03;
			Vec3 from = ground(level, aim.target, Math.cos(angle) * wide * 1.03, Math.sin(angle) * wide * 1.03).subtract(camera);
			Vec3 to = ground(level, aim.target, Math.cos(angle) * wide * 1.3, Math.sin(angle) * wide * 1.3).subtract(camera);
			Vec3 side = to.subtract(from).cross(new Vec3(0, 1, 0)).normalize().scale(0.13);
			int bright = ARGB.color(beat, color);
			Shapes3D.lightQuad(pose, buffer, from.subtract(side), bright, from.add(side), bright, to.add(side.scale(0.3)), ARGB.color(0, color), to.subtract(side.scale(0.3)), ARGB.color(0, color));
		}
	}

	/** A bright line on the ground, soft on both sides, with a low curtain of light above it. */
	private static void circle(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, Vec3 middle, double radius, int color, float strength, Vec3 camera, float curtain) {
		Vec3[] line = around(level, middle, radius, camera);
		Vec3[] inside = around(level, middle, Math.max(0, radius - 0.14), camera);
		Vec3[] soft = around(level, middle, Math.max(0, radius - 0.75), camera);
		Vec3[] outside = around(level, middle, radius + 0.4, camera);
		int bright = ARGB.color(Math.clamp(strength, 0F, 1F), ARGB.linearLerp(0.45F, color, 0xFFFFFFFF));
		int dim = ARGB.color(Math.clamp(strength * 0.4F, 0F, 1F), color);
		int gone = ARGB.color(0, color);
		StellarLight.ring(pose, buffer, side -> inside[side], bright, side -> line[side], bright, SIDES);
		StellarLight.ring(pose, buffer, side -> soft[side], gone, side -> inside[side], dim, SIDES);
		StellarLight.ring(pose, buffer, side -> line[side], dim, side -> outside[side], gone, SIDES);
		StellarLight.ring(pose, buffer, side -> line[side], dim, side -> line[side].add(0, curtain, 0), gone, SIDES);
	}

	private static Vec3[] around(ClientLevel level, Vec3 middle, double radius, Vec3 camera) {
		return around(level, middle, radius, HILL, camera);
	}

	private static Vec3[] around(ClientLevel level, Vec3 middle, double radius, int steep, Vec3 camera) {
		Vec3[] points = new Vec3[SIDES];
		for (int side = 0; side < SIDES; side++) {
			double angle = Mth.TWO_PI * side / SIDES;
			points[side] = ground(level, middle, Math.cos(angle) * radius, Math.sin(angle) * radius, steep).subtract(camera);
		}
		return points;
	}

	/** Follows the hills a little, but never jumps on a roof or down a cliff. */
	private static Vec3 ground(ClientLevel level, Vec3 middle, double x, double z) {
		return ground(level, middle, x, z, HILL);
	}

	private static Vec3 ground(ClientLevel level, Vec3 middle, double x, double z, int steep) {
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(middle.x + x), Mth.floor(middle.z + z));
		double y = Math.abs(top - middle.y) <= steep ? top : middle.y;
		return new Vec3(middle.x + x, y + 0.07, middle.z + z);
	}

	// ---- The sky that falls

	private static void strike(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, HammerPayloads.Strike strike, float age, Vec3 camera) {
		int color = strike.color() | 0xFF000000;
		double reach = strike.style().radius() + 1;
		if (age < OrbitalHammer.FALL + 4) {
			call(pose, buffer, level, strike, age, camera);
			float left = Math.clamp(1 - (age - OrbitalHammer.FALL) / 4, 0F, 1F);
			// Six rings on top of each other would turn the screen white.
			float share = (strike.style().strokes() > 1 ? 0.35F : 1) * (StarCues.flashesAllowed() ? 1 : 0.6F);
			for (int stroke = 0; stroke < strike.style().strokes(); stroke++) {
				Vec3 place = strike.target().add(strike.style().stroke(stroke, strike.angle()));
				circle(pose, buffer, level, place, reach, color, 0.95F * share * left, camera, (1 + age * 0.06F) * share);
				// Waves that run to the middle, faster and faster: this is the time to leave.
				float wave = Mth.frac(age * age / 420F);
				circle(pose, buffer, level, place, reach * (2.4 - 1.4 * wave), color, 0.6F * share * wave * left, camera, 0.4F * share);
			}
		}
		for (int stroke = 0; stroke < strike.style().strokes(); stroke++) {
			float since = age - OrbitalHammer.FALL - stroke * OrbitalHammer.Style.STROKE_INTERVAL;
			if (since >= -3 && since < 60) {
				Vec3 place = strike.target().add(strike.style().stroke(stroke, strike.angle()));
				column(pose, buffer, level, place, since, strike.style(), color, camera);
			}
		}
	}

	/** The light leaves the star, rises, and waits above the target. */
	private static void call(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, HammerPayloads.Strike strike, float age, Vec3 camera) {
		ClientStar star = ClientStars.at(strike.anchor());
		if (star == null || age < 6 || age > OrbitalHammer.FALL) {
			return;
		}
		Vec3 from = star.view().centre();
		Vec3 above = strike.target().add(0, SKY, 0);
		Vec3 bend = from.add(0, Math.max(60, above.y - from.y), 0);
		float head = Math.clamp((age - 6) / (OrbitalHammer.FALL - 8), 0F, 1F);
		int color = strike.color() | 0xFF000000;
		StellarLight.tail(pose, buffer, 20, step -> {
			float t = Math.max(0, head - step * 0.022F);
			Vec3 a = from.lerp(bend, t);
			return a.lerp(bend.lerp(above, t), t).subtract(camera);
		}, 1.6, color, 0.9F);
	}

	private static void column(PoseStack.Pose pose, VertexConsumer buffer, ClientLevel level, Vec3 place, float since, OrbitalHammer.Style style, int color, Vec3 camera) {
		boolean calm = !StarCues.flashesAllowed();
		// Six of them stand one behind the other: each one is thinner.
		float share = style == OrbitalHammer.Style.ROW ? 0.45F : 1;
		float strength = share * (calm ? 0.5F : ProtostarConfig.get().flashStrength());
		double reach = style.radius() * (style == OrbitalHammer.Style.ROW ? 0.7 : 1);
		if (since < COLUMN) {
			// Thin and bright as it comes down, wide at once, then it thins out.
			float grown = since < 0 ? 0.12F : since < 2 ? 0.12F + 0.44F * since : 1 - Mth.square(Math.max(0, since - 5) / (COLUMN - 5));
			float light = calm ? Math.min(1, (since + 3) / 10) * Math.min(1, (COLUMN - since) / 10) : Math.min(1, (COLUMN - since) / 9);
			// Down to the bottom of the hole it digs, and a little further, where it melts into the ground.
			double bottom = since < 0 ? SKY * -since / 3 : -(style.depth() + 1);
			Vec3 low = place.add(0, bottom, 0).subtract(camera);
			Vec3 high = place.add(0, SKY, 0).subtract(camera);
			int soft = ARGB.color(0.55F * share * light * (0.4F + 0.6F * strength), color);
			int core = ARGB.color(0.9F * share * light * (0.4F + 0.6F * strength), ARGB.linearLerp(0.6F, color, 0xFFFFFFFF));
			Vec3 under = low.add(0, -1.5, 0);
			beam(pose, buffer, low, soft, high, faded(soft), reach * 1.5 * grown);
			beam(pose, buffer, under, ARGB.color(0, soft), low, soft, reach * 1.5 * grown);
			beam(pose, buffer, low, core, high, faded(core), reach * 0.75 * grown);
			beam(pose, buffer, under, ARGB.color(0, core), low, core, reach * 0.75 * grown);
			StellarLight.glow(pose, buffer, place.add(0, 1, 0).subtract(camera), reach * 3 * grown, color, 0.9F * light * strength);
		}
		if (since >= 0 && since < 22) {
			float t = since / 22;
			circle(pose, buffer, level, place, reach * (1 + 5 * t * (2 - t)), color, 0.9F * (1 - t), camera, 2.5F * (1 - t));
		}
		if (since >= 0) {
			// What is left of the heat, at the bottom of the hole.
			float left = 1 - since / 60;
			int steep = style.depth() + 2;
			Vec3[] rim = around(level, place, reach, steep, camera);
			Vec3 middle = ground(level, place, 0, 0, steep).subtract(camera);
			StellarLight.ring(pose, buffer, side -> middle, ARGB.color(0.55F * left, 0xFFFF8A3A), side -> rim[side], ARGB.color(0, 0xFFC93F33), SIDES);
		}
	}

	/** A pillar that always faces the camera, bright in its middle. */
	private static void beam(PoseStack.Pose pose, VertexConsumer buffer, Vec3 low, int lowColor, Vec3 high, int highColor, double half) {
		Vec3 side = new Vec3(0, 1, 0).cross(low.multiply(1, 0, 1).lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : low).normalize().scale(half);
		int gone = ARGB.color(0, lowColor);
		Shapes3D.lightQuad(pose, buffer, low, lowColor, high, highColor, high.add(side), gone, low.add(side), gone);
		Shapes3D.lightQuad(pose, buffer, low, lowColor, high, highColor, high.subtract(side), gone, low.subtract(side), gone);
	}

	private static int faded(int color) {
		return ARGB.color(ARGB.alphaFloat(color) * 0.25F, color);
	}
}
