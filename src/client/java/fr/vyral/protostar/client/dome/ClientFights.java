package fr.vyral.protostar.client.dome;

import fr.vyral.protostar.client.star.StarShake;
import fr.vyral.protostar.dome.DomeShape;
import fr.vyral.protostar.dome.FightView;
import fr.vyral.protostar.dome.Laboratory;
import fr.vyral.protostar.hole.HoleFight;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What goes on under a dome, as the server tells it four times per second, softened in between. */
public final class ClientFights {
	private static final Map<BlockPos, ClientFight> FIGHTS = new HashMap<>();
	/** Without a word for this long, nothing is going on any more. */
	private static final int FORGOTTEN = 60;
	/** The strips go out for a moment when it strikes. */
	private static final int BLACKOUT = 20;

	/** One of them. */
	public static final class ClientFight {
		private FightView view;
		private int silence;
		private final ClientDome.Glide x = new ClientDome.Glide();
		private final ClientDome.Glide z = new ClientDome.Glide();
		private final ClientDome.Glide grip = new ClientDome.Glide();
		private final ClientDome.Glide swell = new ClientDome.Glide();
		private final ClientDome.Glide tight = new ClientDome.Glide();
		final ClientDome.Glide[] alert = new ClientDome.Glide[DomeShape.SIDES];
		/** Which beams push right now. */
		final ClientDome.Glide[] pushing = new ClientDome.Glide[DomeShape.SIDES];
		private int bulge = -1;
		private int struckAgo = 1_000;

		private ClientFight(FightView view) {
			this.view = view;
			for (int side = 0; side < alert.length; side++) {
				alert[side] = new ClientDome.Glide();
				pushing[side] = new ClientDome.Glide();
			}
			x.set(view.x());
			z.set(view.z());
			grip.set(view.grip());
		}

		private void receive(FightView next) {
			for (FightView.Threat threat : next.threats()) {
				FightView.Threat before = view.threats().stream().filter(other -> other.kind() == threat.kind()).findFirst().orElse(null);
				if (threat.kind() == HoleFight.Kind.DRIFT && threat.age() >= threat.kind().warning() && before != null && before.age() < threat.kind().warning()) {
					struck();
				}
			}
			// A wave leaves at the very moment when it strikes.
			if (view.threats().stream().anyMatch(threat -> threat.kind() == HoleFight.Kind.WAVE && threat.age() > threat.kind().warning() - 12) && next.threats().stream().noneMatch(threat -> threat.kind() == HoleFight.Kind.WAVE)) {
				struck();
			}
			view = next;
			silence = 0;
		}

		private void struck() {
			struckAgo = 0;
			StarShake.jolt(0.85F);
		}

		private void tick() {
			silence++;
			struckAgo++;
			x.to(view.x(), 0.25F);
			z.to(view.z(), 0.25F);
			grip.to(view.grip(), 0.2F);
			if (view.bulge() >= 0 && view.squeezing()) {
				bulge = view.bulge();
			}
			swell.to(view.bulge() >= 0 && view.squeezing() ? 1 : 0, view.bulge() >= 0 ? 0.035F : 0.12F);
			boolean tightens = view.threats().stream().anyMatch(threat -> threat.kind() == HoleFight.Kind.WAVE);
			tight.to(tightens ? 1 : 0, tightens ? 0.06F : 0.3F);
			for (int side = 0; side < alert.length; side++) {
				int own = side;
				// The plates of the crown only glow once the jet touches them.
				boolean threatened = view.bulge() == side && (!view.leaning() || view.clock() > 0) || view.threats().stream().anyMatch(threat -> threat.kind() == HoleFight.Kind.DRIFT && threat.side() == own);
				alert[side].to(threatened ? 1 : 0, 0.12F);
				pushing[side].to((view.pushed() >> side & 1) != 0 ? 1 : 0, 0.3F);
			}
		}

		public FightView view() {
			return view;
		}

		/** From the middle of the dome, in blocks. */
		public Vec3 slid(float partialTick) {
			return new Vec3(x.at(partialTick) * Laboratory.SLIDE, 0, z.at(partialTick) * Laboratory.SLIDE);
		}

		public float grip(float partialTick) {
			return grip.at(partialTick);
		}

		/** Where the giant bulges, and how much, between 0 and 1. */
		public int bulge() {
			return bulge;
		}

		public float swell(float partialTick) {
			return swell.at(partialTick);
		}

		/** How much the hole holds its breath before it strikes. */
		public float tight(float partialTick) {
			return tight.at(partialTick);
		}

		/** 0 while the strips are out, 1 otherwise. */
		float strips() {
			return struckAgo < BLACKOUT ? struckAgo < 14 ? 0.04F : 0.4F : 1;
		}
	}

	private ClientFights() {
	}

	public static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(FightView.TYPE, (payload, context) -> {
			if (payload.isOver()) {
				FIGHTS.remove(payload.anchor());
				return;
			}
			ClientFight known = FIGHTS.get(payload.anchor());
			if (known == null) {
				FIGHTS.put(payload.anchor(), new ClientFight(payload));
			} else {
				known.receive(payload);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(FIGHTS::clear));
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			FIGHTS.values().forEach(ClientFight::tick);
			FIGHTS.values().removeIf(fight -> fight.silence > FORGOTTEN);
		});
	}

	public static @Nullable ClientFight at(BlockPos anchor) {
		return FIGHTS.get(anchor);
	}

	/** The one that somebody at this place takes part in, or null. */
	public static @Nullable ClientFight around(Vec3 place) {
		for (ClientFight fight : FIGHTS.values()) {
			if (DomeShape.middle(fight.view.anchor()).closerThan(place, 130)) {
				return fight;
			}
		}
		return null;
	}

	/** How far the hole of this anchor has slid, in blocks. */
	public static Vec3 slid(BlockPos anchor, float partialTick) {
		ClientFight fight = FIGHTS.get(anchor);
		return fight == null || !fight.view.fighting() ? Vec3.ZERO : fight.slid(partialTick);
	}

	static float smooth(float value) {
		return Mth.smoothstep(Math.clamp(value, 0F, 1F));
	}
}
