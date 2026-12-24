package fr.vyral.protostar.client.star;

import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.registry.ModSounds;
import fr.vyral.protostar.star.Quasar;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** What announces a quasar and what it sounds like: everything loose leaves the ground, then the land trembles, then a roar that never stops. */
public final class QuasarCues {
	private static final double SEEN = 128;
	/** How far around the anchor the dust rises. */
	private static final double WIDE = 52;
	private static final double HEARD = 200;
	private static ClientStar roaring;

	private QuasarCues() {
	}

	public static void initialize() {
		ClientTickEvents.END_LEVEL_TICK.register(QuasarCues::tick);
	}

	private static void tick(ClientLevel level) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		Vec3 eyes = client.player.position();
		for (ClientStar star : ClientStars.all()) {
			Quasar.Stage stage = star.view().quasar().stage();
			double away = star.view().centre().distanceTo(eyes);
			if (stage == Quasar.Stage.OMEN && away < SEEN) {
				rise(level, star);
			}
			if (star.lit() == 1 && away < SEEN + 100) {
				StarShake.jolt(1);
			}
			if (stage == Quasar.Stage.BURNING && away < HEARD && roaring == null) {
				roaring = star;
				client.getSoundManager().play(new Roar(star));
			}
		}
		if (roaring != null && !ClientStars.all().contains(roaring)) {
			roaring = null;
		}
	}

	/** More and more of it, slowly, straight up. */
	private static void rise(ClientLevel level, ClientStar star) {
		if (!ProtostarConfig.get().animations()) {
			return;
		}
		RandomSource random = level.getRandom();
		BlockPos anchor = star.view().anchor();
		int grains = 2 + star.omen() / 14;
		for (int grain = 0; grain < grains; grain++) {
			double angle = random.nextDouble() * Mth.TWO_PI;
			double away = 5 + Math.sqrt(random.nextDouble()) * WIDE;
			int x = Mth.floor(anchor.getX() + Math.cos(angle) * away);
			int z = Mth.floor(anchor.getZ() + Math.sin(angle) * away);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (y > anchor.getY() + 16) {
				// A walkway, or the dome itself: what is loose lies lower.
				y = anchor.getY();
			}
			BlockState ground = level.getBlockState(new BlockPos(x, y - 1, z));
			if (!ground.isAir()) {
				level.addParticle(new BlockParticleOption(ParticleTypes.DUST_PILLAR, ground), true, true, x + random.nextDouble(), y + 0.1, z + random.nextDouble(), 0, 0.12 + 0.25 * random.nextDouble() * star.omen() / Quasar.OMEN, 0);
			}
			if (grain % 6 == 0) {
				level.addParticle(ParticleTypes.END_ROD, true, true, x + random.nextDouble(), y + 0.3 + 3 * random.nextDouble(), z + random.nextDouble(), 0, 0.05 + 0.1 * random.nextDouble(), 0);
			}
		}
	}

	/** Deep, and heard from far away. It climbs as the jet leans. */
	private static final class Roar extends AbstractTickableSoundInstance {
		private final ClientStar star;

		private Roar(ClientStar star) {
			super(ModSounds.QUASAR_ROAR, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.star = star;
			looping = true;
			volume = 0.01F;
			pitch = 0.6F;
			Vec3 middle = star.view().centre();
			x = middle.x;
			y = middle.y;
			z = middle.z;
		}

		@Override
		public void tick() {
			if (roaring != star || star.jets(1) <= 0 && star.view().quasar().stage() != Quasar.Stage.BURNING) {
				roaring = roaring == star ? null : roaring;
				stop();
				return;
			}
			double lean = Math.hypot(star.view().quasar().leanX(), star.view().quasar().leanZ());
			volume += (7 * star.jets(1) * ProtostarConfig.get().machineVolume() - volume) * 0.08F;
			pitch = 0.6F + (float) Math.min(0.5, 0.035 * lean);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
