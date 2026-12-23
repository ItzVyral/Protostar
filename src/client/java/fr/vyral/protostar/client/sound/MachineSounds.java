package fr.vyral.protostar.client.sound;

import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineKind;
import fr.vyral.protostar.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The hum of the machines. Only the closest ones are heard: a big factory must stay pleasant. */
public final class MachineSounds {
	private static final int MAX_PER_KIND = 2;
	private static final double RANGE = 14;
	private static final Map<BlockPos, Hum> PLAYING = new HashMap<>();

	private MachineSounds() {
	}

	public static void tick(MachineBlockEntity machine) {
		if (PLAYING.containsKey(machine.getBlockPos()) || !audible(machine)) {
			return;
		}
		double distance = distance(machine);
		if (distance > RANGE) {
			return;
		}
		Hum farthest = null;
		int same = 0;
		for (Hum hum : PLAYING.values()) {
			if (hum.machine.kind() == machine.kind()) {
				same++;
				if (farthest == null || distance(hum.machine) > distance(farthest.machine)) {
					farthest = hum;
				}
			}
		}
		if (same >= MAX_PER_KIND) {
			// Take the place of a machine that is clearly farther, without swapping back and forth.
			if (distance(farthest.machine) < distance + 2) {
				return;
			}
			farthest.finish();
		}
		Hum hum = new Hum(machine);
		PLAYING.put(machine.getBlockPos(), hum);
		Minecraft.getInstance().getSoundManager().play(hum);
	}

	public static void clear() {
		PLAYING.clear();
	}

	private static boolean audible(MachineBlockEntity machine) {
		return machine.shownIntensity(1) > 0.04F && !machine.visual().silent() && ProtostarConfig.get().machineVolume() > 0;
	}

	private static double distance(MachineBlockEntity machine) {
		var player = Minecraft.getInstance().player;
		return player == null ? Double.MAX_VALUE : Math.sqrt(player.distanceToSqr(Vec3.atCenterOf(machine.getBlockPos())));
	}

	private static SoundEvent soundOf(MachineKind kind) {
		return switch (kind) {
			case FIREBOX_GENERATOR -> ModSounds.FIREBOX;
			case ROLLER_MILL -> ModSounds.MILL;
			case COIL_FURNACE -> ModSounds.COILS;
			case BATTERY, FLUID_TANK, STAR_ANCHOR, STAR_LENS, STAR_FORGE, GATE_CORE, DOME_CORE -> ModSounds.BATTERY;
			case HOSE_PUMP -> ModSounds.PUMP;
			case ELECTROLYZER, OUTFALL -> ModSounds.BUBBLES;
			case CENTRIFUGE -> ModSounds.CENTRIFUGE;
			case PLASMA_CHAMBER -> ModSounds.PLASMA;
		};
	}

	/** Louder and higher as the machine speeds up. */
	private static final class Hum extends AbstractTickableSoundInstance {
		private final MachineBlockEntity machine;

		private Hum(MachineBlockEntity machine) {
			super(soundOf(machine.kind()), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
			this.machine = machine;
			looping = true;
			volume = 0.01F;
			Vec3 center = Vec3.atCenterOf(machine.getBlockPos());
			x = center.x;
			y = center.y;
			z = center.z;
		}

		@Override
		public void tick() {
			boolean over = machine.isRemoved() || distance(machine) > RANGE + 4;
			float intensity = machine.shownIntensity(1);
			float target = over || !audible(machine) ? 0 : (0.35F + 0.65F * intensity) * ProtostarConfig.get().machineVolume() * ClientStars.quiet(machine.getBlockPos());
			volume += (target - volume) * 0.15F;
			pitch = 0.75F + 0.35F * intensity;
			if (machine.isRemoved() || target == 0 && volume < 0.02F) {
				finish();
			}
		}

		private void finish() {
			stop();
			PLAYING.remove(machine.getBlockPos(), this);
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
